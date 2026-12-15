package ru.yasnayakniga.reader.data.online

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.model.OpdsCatalogEntity
import java.io.StringReader
import java.net.URL
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory

object OpdsClient {

    fun searchCatalog(catalog: OpdsCatalogEntity, query: String, limit: Int = 14): List<OnlineBookItem> {
        val rootUrl = normalizeCatalogUrl(catalog.url)
        val rootXml = HttpHelper.getString(rootUrl)
        val rootDoc = parseXml(rootXml)

        val feedXmlToParse: String
        val feedBaseUrl: String

        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            val searchUrl = resolveSearchUrl(rootDoc.documentElement, rootUrl, trimmed)
            if (searchUrl != null) {
                feedXmlToParse = HttpHelper.getString(searchUrl)
                feedBaseUrl = searchUrl
            } else {
                // Fallback: filter entries in root feed if catalog doesn't advertise OpenSearch
                feedXmlToParse = rootXml
                feedBaseUrl = rootUrl
            }
        } else {
            feedXmlToParse = rootXml
            feedBaseUrl = rootUrl
        }

        val items = parseEntries(
            xml = feedXmlToParse,
            baseUrl = feedBaseUrl,
            catalogName = catalog.name,
            catalogId = catalog.id
        )

        val filtered = if (trimmed.isNotBlank() && feedBaseUrl == rootUrl) {
            val q = trimmed.lowercase()
            items.filter { it.title.lowercase().contains(q) || it.author.lowercase().contains(q) }
        } else {
            items
        }

        return filtered.take(limit)
    }

    internal fun parseEntries(
        xml: String,
        baseUrl: String,
        catalogName: String,
        catalogId: Long
    ): List<OnlineBookItem> {
        val doc = parseXml(xml)
        val root = doc.documentElement
        val entries = findDirectChildrenByLocalName(root, "entry")
        val results = mutableListOf<OnlineBookItem>()

        for ((idx, entry) in entries.withIndex()) {
            val title = firstChildText(entry, "title")?.trim().orEmpty()
            if (title.isBlank()) continue

            val authorEl = findDirectChildrenByLocalName(entry, "author").firstOrNull()
            val author = authorEl?.let { firstChildText(it, "name")?.trim() }
                ?.takeIf { it.isNotBlank() }
                ?: catalogName

            val summary = (firstChildText(entry, "summary") ?: firstChildText(entry, "content"))
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                .orEmpty()

            val links = findDirectChildrenByLocalName(entry, "link")
            val acquisition = pickBestDownloadLink(links, baseUrl) ?: continue

            val coverUrl = links.firstOrNull { link ->
                val rel = link.getAttribute("rel").lowercase()
                rel.contains("opds-spec.org/image") || rel.contains("thumbnail")
            }?.getAttribute("href")?.takeIf { it.isNotBlank() }?.let { resolveRelative(baseUrl, it) }

            val entryId = firstChildText(entry, "id")?.ifBlank { null } ?: "entry_$idx"

            results.add(
                OnlineBookItem(
                    id = "opds_${catalogId}_${entryId.hashCode()}_$idx",
                    title = title,
                    author = author,
                    source = OnlineLibrarySource.OPDS_CUSTOM,
                    formatLabel = acquisition.second.displayName,
                    description = summary.ifBlank { "Каталог: $catalogName" },
                    downloadUrl = acquisition.first,
                    coverUrl = coverUrl,
                    customSourceName = catalogName
                )
            )
        }
        return results
    }

    fun detectFormatFromLinkOrBytes(url: String, bytes: ByteArray): BookFormat {
        BookFormat.fromFileName(url.substringBefore('?'))?.let { return it }
        if (bytes.size >= 4) {
            // %PDF
            if (bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()
            ) {
                return BookFormat.PDF
            }
            // PK.. (zip -> fb2.zip or epub)
            if (bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                val preview = String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1).lowercase()
                return if (preview.contains(".fb2")) BookFormat.FB2 else BookFormat.EPUB
            }
        }
        val textStart = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8).lowercase()
        return if (textStart.contains("<fictionbook")) BookFormat.FB2 else BookFormat.TXT
    }

    internal fun resolveSearchUrl(root: Element, baseUrl: String, query: String): String? {
        val links = findDirectChildrenByLocalName(root, "link")
        val encoded = URLEncoder.encode(query, "UTF-8")

        // 1. Direct template in Atom link (some OPDS servers put {searchTerms} directly in href)
        val directTemplateLink = links.firstOrNull {
            it.getAttribute("rel").equals("search", ignoreCase = true) &&
                it.getAttribute("href").contains("{searchTerms}", ignoreCase = true)
        }
        if (directTemplateLink != null) {
            val href = directTemplateLink.getAttribute("href")
                .replace("{searchTerms}", encoded, ignoreCase = true)
            return resolveRelative(baseUrl, href)
        }

        // 2. OpenSearchDescription XML document
        val openSearchLink = links.firstOrNull {
            it.getAttribute("rel").equals("search", ignoreCase = true) &&
                it.getAttribute("href").isNotBlank()
        } ?: return null

        val descUrl = resolveRelative(baseUrl, openSearchLink.getAttribute("href"))
        val descXml = runCatching { HttpHelper.getString(descUrl) }.getOrNull() ?: return null
        val descDoc = runCatching { parseXml(descXml) }.getOrNull() ?: return null

        val urlNodes = descDoc.documentElement.getElementsByTagName("*")
        var fallbackTemplate: String? = null
        for (i in 0 until urlNodes.length) {
            val el = urlNodes.item(i) as? Element ?: continue
            if (!el.tagName.substringAfter(':').equals("Url", ignoreCase = true)) continue
            val template = el.getAttribute("template")
            if (template.isBlank()) continue
            val type = el.getAttribute("type").lowercase()
            if (type.contains("atom+xml") || type.contains("opds")) {
                return resolveRelative(descUrl, template.replace("{searchTerms}", encoded, ignoreCase = true))
            }
            if (fallbackTemplate == null) {
                fallbackTemplate = template
            }
        }
        return fallbackTemplate?.let {
            resolveRelative(descUrl, it.replace("{searchTerms}", encoded, ignoreCase = true))
        }
    }

    private fun pickBestDownloadLink(links: List<Element>, baseUrl: String): Pair<String, BookFormat>? {
        val candidates = mutableListOf<Triple<Int, String, BookFormat>>()
        for (link in links) {
            val rel = link.getAttribute("rel").lowercase()
            val type = link.getAttribute("type").lowercase()
            val href = link.getAttribute("href").trim()
            if (href.isBlank()) continue
            if (!rel.contains("acquisition") && !isDownloadMime(type)) continue

            val format = when {
                type.contains("fb2") || href.lowercase().contains(".fb2") -> BookFormat.FB2
                type.contains("epub") || href.lowercase().contains(".epub") -> BookFormat.EPUB
                type.contains("pdf") || href.lowercase().contains(".pdf") -> BookFormat.PDF
                type.contains("text/plain") || href.lowercase().contains(".txt") -> BookFormat.TXT
                else -> null
            } ?: continue

            val priority = when (format) {
                BookFormat.FB2 -> 1
                BookFormat.EPUB -> 2
                BookFormat.TXT -> 3
                BookFormat.PDF -> 4
            }
            candidates.add(Triple(priority, resolveRelative(baseUrl, href), format))
        }
        val best = candidates.minByOrNull { it.first } ?: return null
        return best.second to best.third
    }

    private fun isDownloadMime(type: String): Boolean {
        return type.contains("fb2") || type.contains("epub") ||
            type.contains("application/pdf") || type.contains("text/plain")
    }

    private fun normalizeCatalogUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun resolveRelative(baseUrl: String, href: String): String {
        return runCatching { URL(URL(baseUrl), href).toString() }.getOrDefault(href)
    }

    private fun parseXml(xml: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
    }.newDocumentBuilder().parse(InputSource(StringReader(xml.trimStart('\uFEFF'))))

    private fun findDirectChildrenByLocalName(parent: Element, localName: String): List<Element> {
        val list = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                if (el.tagName.substringAfter(':').equals(localName, ignoreCase = true)) {
                    list.add(el)
                }
            }
        }
        return list
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        return findDirectChildrenByLocalName(parent, localName).firstOrNull()?.textContent
    }
}
