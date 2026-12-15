package ru.yasnayakniga.reader.data.online

import org.json.JSONObject
import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.parser.EpubParser
import java.net.URLEncoder

object WikisourceClient {

    private const val API_URL = "https://ru.wikisource.org/w/api.php"

    fun search(query: String, limit: Int = 12): List<OnlineBookItem> {
        val trimmed = query.trim().ifBlank { "Чехов" }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "$API_URL?action=query&list=search&srsearch=$encoded&srnamespace=0&srlimit=$limit&format=json"
        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        val searchArr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()

        val results = mutableListOf<OnlineBookItem>()
        for (i in 0 until searchArr.length()) {
            val obj = searchArr.getJSONObject(i)
            val rawTitle = obj.optString("title").trim()
            val pageId = obj.optLong("pageid", -1L)
            val wordCount = obj.optInt("wordcount", 0)
            if (rawTitle.isBlank() || pageId <= 0L) continue
            // Skip tiny stub/disambiguation pages if better ones exist
            if (wordCount in 1..40) continue

            val (cleanTitle, extractedAuthor) = parseTitleAndAuthor(rawTitle)
            val snippet = stripHtml(obj.optString("snippet"))
            val desc = buildString {
                if (wordCount > 0) append("Объём: ~$wordCount слов. ")
                if (snippet.isNotBlank()) append(snippet)
            }.trim()

            results.add(
                OnlineBookItem(
                    id = "ws_$pageId",
                    title = cleanTitle,
                    author = extractedAuthor,
                    source = OnlineLibrarySource.WIKISOURCE,
                    formatLabel = "FB2",
                    description = desc,
                    downloadUrl = "$API_URL?action=parse&pageid=$pageId&prop=text&format=json",
                    pageId = pageId
                )
            )
        }
        return results
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val pageId = item.pageId ?: throw IllegalArgumentException("Не указан pageId для Викитеки")
        val url = "$API_URL?action=parse&pageid=$pageId&prop=text&format=json"
        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        val html = json.optJSONObject("parse")
            ?.optJSONObject("text")
            ?.optString("*")
            .orEmpty()

        val chapters = parseWikisourceHtml(html, item.title)
        val fb2Xml = Fb2Builder.buildFb2Xml(
            title = item.title,
            author = item.author,
            annotation = "Загружено из Русской Викитеки (ru.wikisource.org).",
            chapters = chapters
        )
        return fb2Xml.toByteArray(Charsets.UTF_8)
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

        // Remove scripts, styles, edit links, navigation headers, tables of metadata
        var cleaned = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<table[^>]*>.*?</table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<sup[^>]*class=\"reference\"[^>]*>.*?</sup>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<span[^>]*class=\"mw-editsection\"[^>]*>.*?</span>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<div[^>]*class=\"[^\"]*(?:ws-header|ws-noexport|noprint|toc|catlinks|navbox)[^\"]*\"[^>]*>.*?</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        // Split by h2/h3 chapter headers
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
                        listOf("Эта страница Викитеки является оглавлением. Попробуйте открыть конкретную часть произведения через поиск.")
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
