package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.parser.EpubParser
import java.nio.charset.Charset

object ILibraryClient {

    private const val BASE_URL = "https://ilibrary.ru"
    private val CP1251: Charset = Charset.forName("windows-1251")

    private data class AuthorEntry(val slug: String, val displayName: String)

    @Volatile
    private var cachedAuthors: List<AuthorEntry>? = null

    private val worksCache = java.util.concurrent.ConcurrentHashMap<String, List<OnlineBookItem>>()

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

    fun search(query: String, limit: Int = 12): List<OnlineBookItem> {
        val q = query.trim().lowercase()
        val authors = loadAuthors()

        // Match authors directly by name
        val matchedAuthors = if (q.isBlank()) {
            authors.filter {
                it.slug in setOf("chekhov", "pushkin")
            }.take(2)
        } else {
            val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
            authors.filter { author ->
                val lowerName = author.displayName.lowercase()
                tokens.any { tok -> lowerName.contains(tok) }
            }.take(2)
        }

        val results = mutableListOf<OnlineBookItem>()

        if (matchedAuthors.isNotEmpty()) {
            for (author in matchedAuthors) {
                val works = fetchAuthorWorks(author)
                val filtered = if (q.isBlank()) {
                    works.take(6)
                } else {
                    val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
                    val authorNameLower = author.displayName.lowercase()
                    val titleTokens = tokens.filter { !authorNameLower.contains(it) }
                    if (titleTokens.isEmpty()) {
                        works.take(10)
                    } else {
                        works.filter { work ->
                            val tLower = work.title.lowercase()
                            titleTokens.all { tok -> tLower.contains(tok) }
                        }.ifEmpty { works.take(6) }
                    }
                }
                results.addAll(filtered)
                if (results.size >= limit) break
            }
        } else {
            // Fast lookup across cached lists + top 3 classic authors only (never blocks on 11 sequential calls)
            for (cachedList in worksCache.values) {
                results.addAll(cachedList.filter { it.title.lowercase().contains(q) })
            }
            if (results.size < limit) {
                val quickSlugs = listOf("chekhov", "pushkin", "tolstoy")
                val targetAuthors = quickSlugs.mapNotNull { slug ->
                    authors.firstOrNull { it.slug == slug && !worksCache.containsKey(slug) }
                }.take(3)
                for (author in targetAuthors) {
                    val works = runCatching { fetchAuthorWorks(author) }.getOrDefault(emptyList())
                    results.addAll(works.filter { it.title.lowercase().contains(q) })
                    if (results.size >= limit) break
                }
            }
        }

        return results.distinctBy { it.id }.take(limit)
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
            val html = HttpHelper.getString(currentUrl, CP1251)
            val chapter = extractPageChapter(html, item.title, pageNum)
            if (chapter.paragraphs.isNotEmpty()) {
                chapters.add(chapter.copy(index = chapters.size))
            }

            // Check if next page exists (p.(pageNum+1)/index.html)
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
            annotation = "Загружено из Интернет-библиотеки Алексея Комарова (ilibrary.ru).",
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

        // Remove top breadcrumb header inside #text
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

        // ilibrary wraps prose paragraphs in <z><o></o>...</z> and poetry lines in <span class="vl">...</span>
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
