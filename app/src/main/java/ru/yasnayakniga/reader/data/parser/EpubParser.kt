package ru.yasnayakniga.reader.data.parser

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.model.ParsedBook
import java.io.File
import java.io.StringReader
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

object EpubParser {

    fun parse(file: File, fallbackTitle: String = file.nameWithoutExtension): ParsedBook {
        ZipFile(file).use { zip ->
            val opfPath = findOpfPath(zip)
            val opfEntry = opfPath?.let { zip.getEntry(it) }
                ?: zip.entries().asSequence().firstOrNull { it.name.lowercase().endsWith(".opf") }

            if (opfEntry == null) {
                return parseWithoutOpf(zip, fallbackTitle)
            }

            val opfDir = opfEntry.name.substringBeforeLast('/', "")
            val opfXml = EncodingDetector.decodeBytes(zip.getInputStream(opfEntry).readBytes())
            val doc = parseXml(opfXml)
            val root = doc.documentElement

            val title = findFirstByLocalName(root, "title")?.textContent?.trim()
                ?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val author = findFirstByLocalName(root, "creator")?.textContent?.trim()
                ?.takeIf { it.isNotBlank() } ?: "Автор не указан"
            val annotation = findFirstByLocalName(root, "description")?.textContent?.trim().orEmpty()

            val manifestItems = mutableMapOf<String, ManifestItem>()
            var coverItemId: String? = null

            val metaNodes = root.getElementsByTagName("*")
            for (i in 0 until metaNodes.length) {
                val el = metaNodes.item(i) as? Element ?: continue
                val local = el.tagName.substringAfter(':').lowercase()
                when (local) {
                    "meta" -> {
                        if (el.getAttribute("name").equals("cover", ignoreCase = true)) {
                            coverItemId = el.getAttribute("content").takeIf { it.isNotBlank() }
                        }
                    }
                    "item" -> {
                        val id = el.getAttribute("id")
                        val href = el.getAttribute("href")
                        val mediaType = el.getAttribute("media-type")
                        val props = el.getAttribute("properties")
                        if (id.isNotBlank() && href.isNotBlank()) {
                            manifestItems[id] = ManifestItem(id, href, mediaType, props)
                            if (props.contains("cover-image", ignoreCase = true)) {
                                coverItemId = id
                            }
                        }
                    }
                }
            }

            val coverBytes = coverItemId?.let { id ->
                manifestItems[id]?.let { item ->
                    val resolved = resolvePath(opfDir, item.href)
                    zip.getEntry(resolved)?.let { zip.getInputStream(it).readBytes() }
                }
            }

            val spineHrefs = mutableListOf<String>()
            for (i in 0 until metaNodes.length) {
                val el = metaNodes.item(i) as? Element ?: continue
                if (el.tagName.substringAfter(':').equals("itemref", ignoreCase = true)) {
                    val idref = el.getAttribute("idref")
                    manifestItems[idref]?.let { item ->
                        spineHrefs.add(resolvePath(opfDir, item.href))
                    }
                }
            }

            val chapters = mutableListOf<BookChapter>()
            for (href in spineHrefs) {
                val entry = zip.getEntry(href) ?: continue
                val html = EncodingDetector.decodeBytes(zip.getInputStream(entry).readBytes())
                val extracted = extractHtmlChapter(html, chapters.size + 1)
                if (extracted.paragraphs.isNotEmpty()) {
                    chapters.add(extracted.copy(index = chapters.size))
                }
            }

            if (chapters.isEmpty()) {
                return parseWithoutOpf(zip, title, author, annotation, coverBytes)
            }

            return ParsedBook(
                title = title,
                author = author,
                annotation = annotation,
                coverBytes = coverBytes,
                chapters = chapters
            )
        }
    }

    private fun parseWithoutOpf(
        zip: ZipFile,
        title: String,
        author: String = "Автор не указан",
        annotation: String = "",
        coverBytes: ByteArray? = null
    ): ParsedBook {
        val htmlEntries = zip.entries().asSequence()
            .filter { !it.isDirectory }
            .filter {
                val n = it.name.lowercase()
                n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")
            }
            .sortedBy { it.name }
            .toList()

        val chapters = mutableListOf<BookChapter>()
        for (entry in htmlEntries) {
            val html = EncodingDetector.decodeBytes(zip.getInputStream(entry).readBytes())
            val chapter = extractHtmlChapter(html, chapters.size + 1)
            if (chapter.paragraphs.isNotEmpty()) {
                chapters.add(chapter.copy(index = chapters.size))
            }
        }

        if (chapters.isEmpty()) {
            chapters.add(BookChapter(0, title, listOf("Не удалось прочитать содержимое EPUB.")))
        }

        return ParsedBook(
            title = title,
            author = author,
            annotation = annotation,
            coverBytes = coverBytes,
            chapters = chapters
        )
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val containerEntry = zip.getEntry("META-INF/container.xml") ?: return null
        val xml = EncodingDetector.decodeBytes(zip.getInputStream(containerEntry).readBytes())
        val doc = runCatching { parseXml(xml) }.getOrNull() ?: return null
        val rootfile = findFirstByLocalName(doc.documentElement, "rootfile")
        return rootfile?.getAttribute("full-path")?.takeIf { it.isNotBlank() }
    }

    private fun extractHtmlChapter(html: String, chapterNumber: Int): BookChapter {
        val bodyContent = Regex("<body[^>]*>(.*?)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1) ?: html

        val cleaned = bodyContent
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val headingMatch = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(cleaned)
        val extractedTitle = headingMatch?.groupValues?.getOrNull(1)
            ?.let { stripTagsAndDecode(it) }
            ?.takeIf { it.isNotBlank() && it.length <= 120 }
            ?: "Глава $chapterNumber"

        val withBreaks = cleaned
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|h[1-6]|li|blockquote|tr)>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<(p|div|h[1-6]|li|blockquote)[^>]*>", RegexOption.IGNORE_CASE), "\n\n")

        val plainText = stripTagsAndDecode(withBreaks)
        val paragraphs = plainText
            .split(Regex("\\n\\s*\\n+"))
            .map { block ->
                block.lines()
                    .map { it.trim().replace(Regex("[ \\t]+"), " ") }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            }
            .filter { it.isNotBlank() }

        return BookChapter(
            index = chapterNumber - 1,
            title = extractedTitle,
            paragraphs = paragraphs
        )
    }

    private fun stripTagsAndDecode(input: String): String {
        val noTags = input.replace(Regex("<[^>]+>"), "")
        return decodeHtmlEntities(noTags).trim()
    }

    internal fun decodeHtmlEntities(text: String): String {
        var result = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")

        result = Regex("&#(\\d+);").replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else match.value
        }
        result = Regex("&#x([0-9a-fA-F]+);").replace(result) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else match.value
        }
        return result
    }

    private fun resolvePath(dir: String, href: String): String {
        val cleanHref = href.substringBefore('#').trimStart('/')
        return if (dir.isBlank()) cleanHref else "$dir/$cleanHref"
    }

    private fun parseXml(xml: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
    }.newDocumentBuilder().parse(InputSource(StringReader(xml)))

    private fun findFirstByLocalName(root: Element, localName: String): Element? {
        val nodes = root.getElementsByTagName("*")
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                if (el.tagName.substringAfter(':').equals(localName, ignoreCase = true)) {
                    return el
                }
            }
        }
        return null
    }

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String
    )
}
