package ru.yasnayakniga.reader.data.parser

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.model.ParsedBook
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

object Fb2Parser {

    fun parse(file: File, fallbackTitle: String = file.nameWithoutExtension): ParsedBook {
        val rawBytes = readFb2Bytes(file)
        return parseBytes(rawBytes, fallbackTitle)
    }

    fun parseBytes(rawBytes: ByteArray, fallbackTitle: String): ParsedBook {
        val declaredEncoding = EncodingDetector.extractXmlDeclaredEncoding(rawBytes)
        val xmlText = EncodingDetector.decodeBytes(rawBytes, declaredEncoding)
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "")

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
        }
        val builder = factory.newDocumentBuilder()
        val doc = runCatching {
            builder.parse(InputSource(StringReader(xmlText)))
        }.getOrElse {
            // Repair unescaped ampersands often found in older FB2 files
            val repaired = xmlText.replace(Regex("&(?!(amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)"), "&amp;")
            runCatching {
                builder.parse(InputSource(StringReader(repaired)))
            }.getOrNull() ?: return fallbackRegexParse(xmlText, fallbackTitle)
        }
        val root = doc.documentElement

        val titleInfo = findFirstChildElement(
            findFirstChildElement(root, "description"),
            "title-info"
        )

        val title = titleInfo?.let { getDirectChildText(it, "book-title") }
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle

        val author = extractAuthor(titleInfo)
        val annotation = titleInfo?.let { ti ->
            findFirstChildElement(ti, "annotation")?.let { extractParagraphs(it).joinToString("\n") }
        }.orEmpty()

        val coverId = extractCoverImageId(titleInfo)
        val coverBytes = if (coverId != null) extractBinaryById(root, coverId) else null

        val chapters = mutableListOf<BookChapter>()
        val bodies = findDirectChildElements(root, "body")
        val primaryBody = bodies.firstOrNull { !it.getAttribute("name").equals("notes", ignoreCase = true) }
            ?: bodies.firstOrNull()

        if (primaryBody != null) {
            val topSections = findDirectChildElements(primaryBody, "section")
            if (topSections.isEmpty()) {
                val paragraphs = extractParagraphs(primaryBody)
                if (paragraphs.isNotEmpty()) {
                    chapters.add(BookChapter(0, title, paragraphs))
                }
            } else {
                collectSections(topSections, chapters)
            }
        }

        if (chapters.isEmpty()) {
            chapters.add(
                BookChapter(
                    index = 0,
                    title = title,
                    paragraphs = listOf("Не удалось обнаружить текст в файле FB2.")
                )
            )
        }

        val indexedChapters = chapters.mapIndexed { idx, ch ->
            ch.copy(index = idx, title = ch.title.ifBlank { "Глава ${idx + 1}" })
        }

        return ParsedBook(
            title = title.trim(),
            author = author.ifBlank { "Автор не указан" },
            annotation = annotation.trim(),
            coverBytes = coverBytes,
            chapters = indexedChapters
        )
    }

    private fun readFb2Bytes(file: File): ByteArray {
        val bytes = file.readBytes()
        val isZip = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte()
        if (!isZip) return bytes

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.lowercase().endsWith(".fb2")) {
                    return zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }
        return bytes
    }

    private fun collectSections(sections: List<Element>, out: MutableList<BookChapter>) {
        for (section in sections) {
            val sectionTitle = findFirstChildElement(section, "title")
                ?.let { extractParagraphs(it).joinToString(" — ") }
                ?.trim()
                .orEmpty()

            val nestedSections = findDirectChildElements(section, "section")
            val ownParagraphs = extractDirectSectionParagraphs(section)

            if (ownParagraphs.isNotEmpty()) {
                out.add(
                    BookChapter(
                        index = out.size,
                        title = sectionTitle.ifBlank { "Глава ${out.size + 1}" },
                        paragraphs = ownParagraphs
                    )
                )
            } else if (nestedSections.isEmpty() && sectionTitle.isNotBlank()) {
                out.add(
                    BookChapter(
                        index = out.size,
                        title = sectionTitle,
                        paragraphs = listOf(sectionTitle)
                    )
                )
            }

            if (nestedSections.isNotEmpty()) {
                collectSections(nestedSections, out)
            }
        }
    }

    private fun extractDirectSectionParagraphs(section: Element): List<String> {
        val result = mutableListOf<String>()
        val children = section.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.tagName.lowercase()) {
                "title", "section", "image" -> Unit
                "p", "subtitle" -> {
                    val text = normalizeSpaces(el.textContent)
                    if (text.isNotBlank()) result.add(text)
                }
                "epigraph", "cite" -> {
                    result.addAll(extractParagraphs(el))
                }
                "poem" -> {
                    val stanzas = findDirectChildElements(el, "stanza")
                    for (stanza in stanzas) {
                        val lines = findDirectChildElements(stanza, "v")
                            .map { normalizeSpaces(it.textContent) }
                            .filter { it.isNotBlank() }
                        if (lines.isNotEmpty()) {
                            result.add(lines.joinToString("\n"))
                        }
                    }
                }
                "empty-line" -> Unit
                else -> {
                    val text = normalizeSpaces(el.textContent)
                    if (text.isNotBlank()) result.add(text)
                }
            }
        }
        return result
    }

    private fun extractParagraphs(element: Element): List<String> {
        val result = mutableListOf<String>()
        val children = element.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.tagName.lowercase()) {
                "p", "subtitle", "v" -> {
                    val text = normalizeSpaces(el.textContent)
                    if (text.isNotBlank()) result.add(text)
                }
                "stanza", "poem", "epigraph", "cite" -> {
                    result.addAll(extractParagraphs(el))
                }
            }
        }
        if (result.isEmpty()) {
            val fallback = normalizeSpaces(element.textContent)
            if (fallback.isNotBlank()) result.add(fallback)
        }
        return result
    }

    private fun extractAuthor(titleInfo: Element?): String {
        if (titleInfo == null) return ""
        val authors = findDirectChildElements(titleInfo, "author")
        return authors.mapNotNull { authorEl ->
            val first = getDirectChildText(authorEl, "first-name")
            val middle = getDirectChildText(authorEl, "middle-name")
            val last = getDirectChildText(authorEl, "last-name")
            val nickname = getDirectChildText(authorEl, "nickname")
            val full = listOfNotNull(first, middle, last)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" ")
            full.ifBlank { nickname?.trim().orEmpty() }.takeIf { it.isNotBlank() }
        }.joinToString(", ")
    }

    private fun extractCoverImageId(titleInfo: Element?): String? {
        val coverPage = findFirstChildElement(titleInfo, "coverpage") ?: return null
        val image = findFirstChildElement(coverPage, "image") ?: return null
        val attrs = image.attributes
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            if (attr.nodeName.endsWith("href", ignoreCase = true)) {
                return attr.nodeValue.trim().removePrefix("#")
            }
        }
        return null
    }

    private fun extractBinaryById(root: Element, binaryId: String): ByteArray? {
        val binaries = findDirectChildElements(root, "binary")
        val target = binaries.firstOrNull { it.getAttribute("id") == binaryId } ?: return null
        val cleanBase64 = target.textContent.replace(Regex("\\s+"), "")
        return runCatching { Base64.getDecoder().decode(cleanBase64) }.getOrNull()
    }

    private fun findFirstChildElement(parent: Element?, tagName: String): Element? {
        if (parent == null) return null
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE &&
                (node as Element).tagName.equals(tagName, ignoreCase = true)
            ) {
                return node
            }
        }
        return null
    }

    private fun findDirectChildElements(parent: Element, tagName: String): List<Element> {
        val list = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE &&
                (node as Element).tagName.equals(tagName, ignoreCase = true)
            ) {
                list.add(node)
            }
        }
        return list
    }

    private fun getDirectChildText(parent: Element, tagName: String): String? {
        return findFirstChildElement(parent, tagName)?.textContent?.trim()
    }

    private fun normalizeSpaces(text: String): String {
        return text
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { line ->
                line.trim().replace(Regex("[ \\t]+"), " ")
            }
            .trim()
    }

    private fun fallbackRegexParse(xmlText: String, fallbackTitle: String): ParsedBook {
        val title = Regex("<book-title[^>]*>(.*?)</book-title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(xmlText)?.groupValues?.getOrNull(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val body = Regex("<body[^>]*>(.*?)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(xmlText)?.groupValues?.getOrNull(1) ?: xmlText
        val paragraphs = Regex("<p[^>]*>(.*?)</p>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(body)
            .map { EpubParser.decodeHtmlEntities(it.groupValues[1].replace(Regex("<[^>]+>"), "")).trim() }
            .filter { it.isNotBlank() }
            .toList()
        val chapters = if (paragraphs.size <= 45) {
            listOf(BookChapter(0, title, paragraphs.ifEmpty { listOf("Не удалось прочитать текст файла FB2.") }))
        } else {
            paragraphs.chunked(40).mapIndexed { idx, chunk ->
                BookChapter(idx, if (idx == 0) title else "Часть ${idx + 1}", chunk)
            }
        }
        return ParsedBook(title = title, author = "Автор не указан", chapters = chapters)
    }
}
