package ru.yasnayakniga.reader.data.online

import org.json.JSONObject
import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.parser.EpubParser
import java.net.URLEncoder

object WikisourceClient {

    private const val API_URL = "https://ru.wikisource.org/w/api.php"

    private val encyclopedicPrefixes = listOf(
        "ЭСБЕ/", "МЭСБЕ/", "Лентапедия/", "БСЭ1/", "ВЭ/", "РБС/",
        "НЭС/", "ТСД/", "БЭАН/", "ПБЭ/", "ЕЭБЕ/", "Словарь ",
        "Указ ", "Постановление ", "Федеральный закон", "Закон ",
        "Приказ ", "Распоряжение ", "Декрет ", "Решение "
    )

    fun search(query: String, limit: Int = 12): List<OnlineBookItem> {
        val trimmed = query.trim().ifBlank { "Чехов" }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        // Fetch extra items so filtering out encyclopedia stubs still leaves plenty of real books
        val fetchLimit = (limit * 2).coerceAtMost(30)
        val url = "$API_URL?action=query&list=search&srsearch=$encoded&srnamespace=0&srlimit=$fetchLimit&format=json"
        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        val searchArr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()

        val results = mutableListOf<OnlineBookItem>()
        for (i in 0 until searchArr.length()) {
            if (results.size >= limit) break
            val obj = searchArr.getJSONObject(i)
            val rawTitle = obj.optString("title").trim()
            val pageId = obj.optLong("pageid", -1L)
            val wordCount = obj.optInt("wordcount", 0)
            if (rawTitle.isBlank() || pageId <= 0L) continue
            if (encyclopedicPrefixes.any { rawTitle.startsWith(it, ignoreCase = true) }) continue
            if (rawTitle.contains("/ДО", ignoreCase = false)) continue // skip pre-reform orthography duplicates

            val (cleanTitle, extractedAuthor) = parseTitleAndAuthor(rawTitle)
            val snippet = stripHtml(obj.optString("snippet"))
            val desc = buildString {
                if (wordCount > 120) append("Объём: ~$wordCount слов. ")
                if (snippet.isNotBlank()) append(snippet)
            }.trim()

            results.add(
                OnlineBookItem(
                    id = "ws_$pageId",
                    title = cleanTitle,
                    author = extractedAuthor,
                    source = OnlineLibrarySource.WIKISOURCE,
                    formatLabel = "FB2",
                    description = desc.ifBlank { "Русская Викитека (ru.wikisource.org)" },
                    downloadUrl = "$API_URL?action=parse&pageid=$pageId&prop=text&format=json",
                    pageId = pageId,
                    rawSourceTitle = rawTitle
                )
            )
        }
        return results
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val pageId = item.pageId ?: throw IllegalArgumentException("Не указан pageId для Викитеки")
        val mainHtml = fetchPageHtmlById(pageId)
        var chapters = parseWikisourceHtml(mainHtml, item.title)

        val totalTextChars = chapters.sumOf { ch -> ch.paragraphs.sumOf { it.length } }
        // If this Wikisource page is a Table-of-Contents hub for a multi-chapter novel
        // (e.g. "Преступление и наказание (Достоевский)"), automatically fetch its chapter subpages!
        if (totalTextChars < 900 && !item.rawSourceTitle.isNullOrBlank()) {
            val subpageChapters = fetchSubpagesAsChapters(item.rawSourceTitle)
            if (subpageChapters.isNotEmpty()) {
                chapters = subpageChapters
            }
        }

        val fb2Xml = Fb2Builder.buildFb2Xml(
            title = item.title,
            author = item.author,
            annotation = "Загружено бесплатно из Русской Викитеки (ru.wikisource.org).",
            chapters = chapters
        )
        return fb2Xml.toByteArray(Charsets.UTF_8)
    }

    private fun fetchSubpagesAsChapters(parentTitle: String): List<BookChapter> {
        val prefix = URLEncoder.encode("$parentTitle/", "UTF-8")
        val url = "$API_URL?action=query&list=allpages&apprefix=$prefix&apnamespace=0&aplimit=30&format=json"
        val json = runCatching { JSONObject(HttpHelper.getString(url, Charsets.UTF_8)) }.getOrNull()
            ?: return emptyList()
        val pagesArr = json.optJSONObject("query")?.optJSONArray("allpages") ?: return emptyList()

        val chapters = mutableListOf<BookChapter>()
        val maxSubpages = minOf(pagesArr.length(), 25)
        for (i in 0 until maxSubpages) {
            val pageObj = pagesArr.getJSONObject(i)
            val subId = pageObj.optLong("pageid", -1L)
            val subFullTitle = pageObj.optString("title")
            if (subId <= 0L || subFullTitle.contains("/ДО")) continue

            val subTitle = subFullTitle.removePrefix("$parentTitle/").replace("/", " — ").trim()
            val html = runCatching { fetchPageHtmlById(subId) }.getOrNull() ?: continue
            val parsedSub = parseWikisourceHtml(html, subTitle)
            val allParagraphs = parsedSub.flatMap { it.paragraphs }.filter { it.length >= 2 }
            if (allParagraphs.size >= 2) {
                chapters.add(
                    BookChapter(
                        index = chapters.size,
                        title = subTitle.ifBlank { "Глава ${chapters.size + 1}" },
                        paragraphs = allParagraphs
                    )
                )
            }
        }
        return chapters
    }

    private fun fetchPageHtmlById(pageId: Long): String {
        val url = "$API_URL?action=parse&pageid=$pageId&prop=text&format=json"
        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        return json.optJSONObject("parse")
            ?.optJSONObject("text")
            ?.optString("*")
            .orEmpty()
    }

    internal fun parseTitleAndAuthor(rawTitle: String): Pair<String, String> {
        val match = Regex("""^(.+?)\s*\(([^()]+)\)$""").find(rawTitle.trim())
        return if (match != null) {
            val title = match.groupValues[1].trim()
            val author = match.groupValues[2].trim()
            title to author
        } else {
            rawTitle.trim() to "Русская Викитека"
        }
    }

    internal fun parseWikisourceHtml(html: String, fallbackTitle: String): List<BookChapter> {
        if (html.isBlank()) {
            return listOf(BookChapter(0, fallbackTitle, listOf("Текст не найден.")))
        }

        val cleaned = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<table[^>]*>.*?</table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<sup[^>]*class=\"reference\"[^>]*>.*?</sup>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<span[^>]*class=\"mw-editsection\"[^>]*>.*?</span>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<div[^>]*class=\"[^\"]*(?:ws-header|ws-noexport|noprint|toc|catlinks|navbox)[^\"]*\"[^>]*>.*?</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val headingRegex = Regex("<h[23][^>]*>(.*?)</h[23]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val matches = headingRegex.findAll(cleaned).toList()

        val chapters = mutableListOf<BookChapter>()
        if (matches.isEmpty()) {
            val paragraphs = extractParagraphsFromHtml(cleaned)
            if (paragraphs.isNotEmpty()) {
                chapters.add(BookChapter(0, fallbackTitle, paragraphs))
            }
        } else {
            val introHtml = cleaned.substring(0, matches.first().range.first)
            val introParagraphs = extractParagraphsFromHtml(introHtml)
            if (introParagraphs.isNotEmpty()) {
                chapters.add(BookChapter(chapters.size, fallbackTitle, introParagraphs))
            }

            for (i in matches.indices) {
                val headingText = stripHtml(matches[i].groupValues[1])
                    .replace("[править]", "")
                    .trim()
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
                val sectionHtml = cleaned.substring(start, end)
                if (headingText.equals("Примечания", ignoreCase = true) ||
                    headingText.equals("См. также", ignoreCase = true)
                ) {
                    continue
                }
                val paragraphs = extractParagraphsFromHtml(sectionHtml)
                if (paragraphs.isNotEmpty()) {
                    chapters.add(
                        BookChapter(
                            index = chapters.size,
                            title = headingText.ifBlank { "Глава ${chapters.size + 1}" },
                            paragraphs = paragraphs
                        )
                    )
                }
            }
        }

        if (chapters.isEmpty()) {
            val fallbackText = stripHtml(cleaned)
                .split(Regex("\\n\\s*\\n+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
            chapters.add(
                BookChapter(
                    index = 0,
                    title = fallbackTitle,
                    paragraphs = fallbackText.ifEmpty {
                        listOf("Не удалось извлечь текст с этой страницы Викитеки.")
                    }
                )
            )
        }

        return chapters
    }

    private fun extractParagraphsFromHtml(html: String): List<String> {
        val prepared = html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|li|blockquote|dd)>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<(p|div|li|blockquote|dd)[^>]*>", RegexOption.IGNORE_CASE), "\n\n")

        return stripHtml(prepared)
            .split(Regex("\\n\\s*\\n+"))
            .map { block ->
                block.lines()
                    .map { it.trim().replace(Regex("[ \\t]+"), " ") }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            }
            .filter { it.length >= 2 }
    }

    private fun stripHtml(input: String): String {
        val withoutTags = input.replace(Regex("<[^>]+>"), "")
        return EpubParser.decodeHtmlEntities(withoutTags).trim()
    }
}
