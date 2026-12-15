package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.parser.EpubParser
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap

object ILibraryClient {

    private const val BASE_URL = "https://ilibrary.ru"
    private val CP1251: Charset = Charset.forName("windows-1251")

    private data class AuthorEntry(val slug: String, val displayName: String)

    @Volatile
    private var cachedAuthors: List<AuthorEntry>? = null

    private val worksCache = ConcurrentHashMap<String, List<OnlineBookItem>>()

    private fun loadAuthors(): List<AuthorEntry> {
        cachedAuthors?.let { return it }
        val html = HttpHelper.getString("$BASE_URL/author.html", CP1251)
        val regex = Regex("""<a[^>]+href="/author/([^/"]+)/index\.html"[^>]*>(.*?)</a>""", RegexOption.IGNORE_CASE)
        val authors = regex.findAll(html)
            .map { m ->
                AuthorEntry(
                    slug = m.groupValues[1].trim(),
                    displayName = EpubParser.decodeHtmlEntities(m.groupValues[2].replace(Regex("<[^>]+>"), "")).trim()
                )
            }
            .filter { it.slug != "unknown" && it.displayName.isNotBlank() }
            .distinctBy { it.slug }
            .toList()
        cachedAuthors = authors
        return authors
    }

    fun search(query: String, limit: Int = 14): List<OnlineBookItem> {
        val trimmed = query.trim()
        val q = trimmed.lowercase()

        if (q.isBlank()) {
            val authors = loadAuthors()
            val starters = authors.filter { it.slug in setOf("chekhov", "pushkin", "tolstoy") }.take(2)
            return starters.flatMap { fetchAuthorWorks(it).take(5) }.take(limit)
        }

        val results = mutableListOf<OnlineBookItem>()

        // 1. Live full-site search via ilibrary.ru/search.phtml?q=<CP1251> (covers ALL 86 authors & thousands of works!)
        runCatching {
            val encoded = encodeCp1251Url(trimmed)
            val searchHtml = HttpHelper.getString("$BASE_URL/search.phtml?q=$encoded", CP1251)
            results.addAll(parseSearchPageResults(searchHtml, limit))
        }

        // 2. Also check direct author match if user typed an author name (e.g. "Чехов", "Толстой")
        if (results.size < limit) {
            runCatching {
                val authors = loadAuthors()
                val tokens = q.split(Regex("\\s+")).filter { it.length >= 3 }
                val matchedAuthor = authors.firstOrNull { author ->
                    val lower = author.displayName.lowercase()
                    tokens.any { tok -> lower.contains(tok) }
                }
                if (matchedAuthor != null) {
                    val works = fetchAuthorWorks(matchedAuthor)
                    val titleTokens = tokens.filter { !matchedAuthor.displayName.lowercase().contains(it) }
                    val picked = if (titleTokens.isEmpty()) {
                        works.take(10)
                    } else {
                        works.filter { w -> titleTokens.any { tok -> w.title.lowercase().contains(tok) } }
                            .ifEmpty { works.take(6) }
                    }
                    results.addAll(picked)
                }
            }
        }

        return results.distinctBy { it.id }.take(limit)
    }

    internal fun parseSearchPageResults(html: String, limit: Int): List<OnlineBookItem> {
        val results = mutableListOf<OnlineBookItem>()
        // Extract links to /text/<id>/p.1/index.html (strip #pN anchors so it always downloads from page 1)
        val linkRegex = Regex(
            """<a[^>]+href="(/text/(\d+)/p\.\d+/index\.html)[^"]*"[^>]*>(.*?)</a>""",
            RegexOption.IGNORE_CASE
        )
        for (m in linkRegex.findAll(html)) {
            if (results.size >= limit) break
            val textId = m.groupValues[2]
            val rawTitle = m.groupValues[3].replace(Regex("<[^>]+>"), "")
            val title = EpubParser.decodeHtmlEntities(rawTitle).replace(Regex("\\s+"), " ").trim()
            if (title.length < 2) continue

            // Try to extract nearby author name from surrounding snippet
            val afterStart = m.range.last + 1
            val snippet = html.substring(afterStart, minOf(html.length, afterStart + 260))
            val authorMatch = Regex("""<a[^>]+href="/author/[^"]+"[^>]*>(.*?)</a>""", RegexOption.IGNORE_CASE)
                .find(snippet)
            val author = authorMatch?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), "")
                ?.let { EpubParser.decodeHtmlEntities(it).trim() }
                ?.takeIf { it.isNotBlank() }
                ?: "Русская классика (iLibrary)"

            results.add(
                OnlineBookItem(
                    id = "ilib_$textId",
                    title = title,
                    author = author,
                    source = OnlineLibrarySource.ILIBRARY,
                    formatLabel = "FB2",
                    description = "Бесплатная книга из библиотеки ilibrary.ru",
                    downloadUrl = "$BASE_URL/text/$textId/p.1/index.html"
                )
            )
        }
        return results.distinctBy { it.id }
    }

    internal fun encodeCp1251Url(text: String): String {
        val bytes = text.toByteArray(CP1251)
        return buildString(bytes.size * 3) {
            for (b in bytes) {
                val u = b.toInt() and 0xFF
                when {
                    u in 'a'.code..'z'.code || u in 'A'.code..'Z'.code || u in '0'.code..'9'.code -> append(u.toChar())
                    u == ' '.code -> append('+')
                    else -> append(String.format("%%%02X", u))
                }
            }
        }
    }

    private fun fetchAuthorWorks(author: AuthorEntry): List<OnlineBookItem> {
        worksCache[author.slug]?.let { return it }
        val html = HttpHelper.getString("$BASE_URL/author/${author.slug}/l.all/index.html", CP1251)
        val regex = Regex("""<a[^>]+href="(/text/(\d+)/p\.1/index\.html)"[^>]*>(.*?)</a>""", RegexOption.IGNORE_CASE)
        val parsed = regex.findAll(html).map { m ->
            val path = m.groupValues[1]
            val textId = m.groupValues[2]
            val title = EpubParser.decodeHtmlEntities(m.groupValues[3].replace(Regex("<[^>]+>"), "")).trim()
            OnlineBookItem(
                id = "ilib_$textId",
                title = title,
                author = author.displayName,
                source = OnlineLibrarySource.ILIBRARY,
                formatLabel = "FB2",
                description = "Классическое произведение из библиотеки ilibrary.ru",
                downloadUrl = "$BASE_URL$path"
            )
        }.filter { it.title.isNotBlank() }.distinctBy { it.id }.toList()
        worksCache[author.slug] = parsed
        return parsed
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val chapters = mutableListOf<BookChapter>()
        val textIdMatch = Regex("""/text/(\d+)/""").find(item.downloadUrl)
        val textId = textIdMatch?.groupValues?.getOrNull(1)

        var currentUrl: String? = item.downloadUrl
        var pageNum = 1
        val maxPages = 40

        while (currentUrl != null && pageNum <= maxPages) {
            val html = HttpHelper.getString(
                currentUrl,
                CP1251,
                HttpHelper.DOWNLOAD_CONNECT_TIMEOUT_MS,
                HttpHelper.DOWNLOAD_READ_TIMEOUT_MS
            )
            val chapter = extractPageChapter(html, item.title, pageNum)
            if (chapter.paragraphs.isNotEmpty()) {
                chapters.add(chapter.copy(index = chapters.size))
            }

            val nextPath = if (textId != null) "/text/$textId/p.${pageNum + 1}/index.html" else null
            currentUrl = if (nextPath != null && html.contains(nextPath)) {
                "$BASE_URL$nextPath"
            } else {
                null
            }
            pageNum++
        }

        val fb2Xml = Fb2Builder.buildFb2Xml(
            title = item.title,
            author = item.author,
            annotation = "Загружено бесплатно из Интернет-библиотеки Алексея Комарова (ilibrary.ru).",
            chapters = chapters
        )
        return fb2Xml.toByteArray(Charsets.UTF_8)
    }

    internal fun extractPageChapter(html: String, bookTitle: String, pageNumber: Int): BookChapter {
        val textStart = html.indexOf("<div id=\"text\"")
        val sliced = if (textStart >= 0) html.substring(textStart) else html
        val endMarkers = listOf("<div id=\"bn\"", "<div class=\"bn\"", "<div id=\"bnav\"", "<div class=\"hdr\"")
        val endIdx = endMarkers.map { sliced.indexOf(it) }.filter { it > 100 }.minOrNull() ?: sliced.length
        val body = sliced.substring(0, endIdx)

        val withoutHdr = body
            .replace(Regex("<div id=\"thdr\"[^>]*>.*?</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<div class=\"author\"[^>]*>.*?</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val headingMatch = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(withoutHdr)
        val chapterTitle = headingMatch?.groupValues?.getOrNull(1)
            ?.replace(Regex("<[^>]+>"), "")
            ?.let { EpubParser.decodeHtmlEntities(it).trim() }
            ?.takeIf { it.isNotBlank() && it.length <= 100 }
            ?: if (pageNumber == 1) bookTitle else "Часть $pageNumber"

        val withoutHeading = withoutHdr
            .replace(Regex("<div class=\"title\"[^>]*>.*?</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val paragraphs = mutableListOf<String>()
        val zRegex = Regex("<z[^>]*>(.*?)</z>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val zMatches = zRegex.findAll(withoutHeading).toList()
        if (zMatches.isNotEmpty()) {
            for (m in zMatches) {
                val raw = m.groupValues[1]
                    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("<[^>]+>"), "")
                val clean = EpubParser.decodeHtmlEntities(raw).trim()
                if (clean.isNotBlank()) paragraphs.add(clean)
            }
        } else {
            val fallback = withoutHeading
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("</(p|div|span)>", RegexOption.IGNORE_CASE), "\n\n")
                .replace(Regex("<[^>]+>"), "")
            EpubParser.decodeHtmlEntities(fallback)
                .split(Regex("\\n\\s*\\n+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .forEach { paragraphs.add(it) }
        }

        return BookChapter(
            index = pageNumber - 1,
            title = chapterTitle,
            paragraphs = paragraphs
        )
    }
}
