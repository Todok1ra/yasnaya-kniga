package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.parser.EpubParser
import ru.yasnayakniga.reader.data.parser.TxtParser
import java.nio.charset.Charset

enum class FreeBookGenre(
    val title: String,
    val libRuPaths: List<String>
) {
    DETECTIVES("Детективы", listOf("/DETEKTIWY/CHRISTIE/", "/DETEKTIWY/SIMENON/", "/DETEKTIWY/CHANDLER/", "/RUSS_DETEKTIW/")),
    PROSE_20("Проза XX века", listOf("/BULGAKOW/", "/SHUKSHIN/", "/PROZA/PAUSTOWSKIJ/", "/PROZA/")),
    FOREIGN("Зарубежные", listOf("/INPROZ/HEMINGUEJ/", "/INPROZ/MOEM/", "/INPROZ/MARKTWAIN/", "/INPROZ/REMARK/")),
    SCIFI("Фантастика", listOf("/INOFANT/VERN/", "/RUFANT/", "/INOFANT/")),
    MEMOIRS("Мемуары и история", listOf("/MEMUARY/", "/HISTORY/")),
    TALES("Сказки", listOf("/TALES/"))
}

/**
 * Full Lib.ru (Maxim Moshkov's Library) client with clean search result parsing
 * (skipping header navigation links), multi-word keyword fallback, genre browsing,
 * and reliable text download (_Ascii.txt with HTML fallback).
 */
object LibRuMainClient {

    private const val BASE_URL = "http://lib.ru"
    private val KOI8_R: Charset = Charset.forName("KOI8-R")
    private val dirBooksCache = java.util.concurrent.ConcurrentHashMap<String, List<OnlineBookItem>>()

    private val skippedTopDirs = setOf(
        "/", "/PROZA/", "/INPROZ/", "/POEZIQ/", "/RUFANT/", "/INOFANT/",
        "/RUSS_DETEKTIW/", "/DETEKTIWY/", "/TALES/", "/MEMUARY/", "/HISTORY/",
        "/HITPARAD/", "/FORUM/", "/NEWPROZA/", "/ANEKDOTY/", "/PSIHO/",
        "/PXESY/", "/PRIVATE/", "/CULTURE/", "/KSP/", "/TURIZM/", "/POLITOLOG/",
        "/URIKOVA/", "/LATIN/", "/SECURITY/", "/UNIXHELP/"
    )

    fun search(query: String, limit: Int = 14): List<OnlineBookItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return browseGenre(FreeBookGenre.PROSE_20, limit)
        }

        val results = mutableListOf<OnlineBookItem>()
        results.addAll(runSingleGrepQuery(trimmed, trimmed, limit))

        // Only retry with surname/longest keyword if full query returned almost nothing (max 1 extra call)
        val words = trimmed.split(Regex("\\s+")).filter { it.length >= 4 }
        if (results.size < 3 && words.size > 1) {
            val bestKeyword = words.last()
            val extra = runCatching { runSingleGrepQuery(bestKeyword, trimmed, limit - results.size) }
                .getOrDefault(emptyList())
            results.addAll(extra)
        }

        return results.distinctBy { it.downloadUrl }.take(limit)
    }

    fun browseGenre(genre: FreeBookGenre, limit: Int = 20): List<OnlineBookItem> {
        val results = mutableListOf<OnlineBookItem>()
        for (path in genre.libRuPaths.take(2)) {
            if (results.size >= limit) break
            val books = runCatching { fetchBooksInDirectory(path, null) }.getOrDefault(emptyList())
            if (books.isNotEmpty()) {
                results.addAll(books.take(10))
            } else {
                val subAuthors = runCatching { fetchSubdirectories(path).take(2) }.getOrDefault(emptyList())
                for ((subPath, subName) in subAuthors) {
                    if (results.size >= limit) break
                    val subBooks = runCatching { fetchBooksInDirectory(subPath, subName) }.getOrDefault(emptyList())
                    results.addAll(subBooks.take(6))
                }
            }
        }
        return results.distinctBy { it.downloadUrl }.take(limit)
    }

    private fun runSingleGrepQuery(searchTerm: String, originalQuery: String, limit: Int): List<OnlineBookItem> {
        val encodedQuery = encodeKoi8Url(searchTerm)
        val html = HttpHelper.getStringAutoCharset("$BASE_URL/GrepSearch?Search=$encodedQuery", KOI8_R)
        return parseGrepSearchAndResolve(html, originalQuery, limit)
    }

    internal fun parseGrepSearchAndResolve(html: String, query: String, limit: Int): List<OnlineBookItem> {
        val results = mutableListOf<OnlineBookItem>()

        val bodyStart = html.indexOf("<b>1.", ignoreCase = true)
            .takeIf { it >= 0 }
            ?: listOf("<ol>", "<ul>", "<li>")
                .map { html.indexOf(it, ignoreCase = true) }
                .filter { it >= 0 }
                .minOrNull()
            ?: 0
        val searchBody = html.substring(bodyStart)

        // 1. Direct .txt book links found in GrepSearch
        val directBookRegex = Regex(
            """<a[^>]+href=(/[^>\s"'<>]+\.txt)[^>]*>(.*?)</a>""",
            RegexOption.IGNORE_CASE
        )
        for (m in directBookRegex.findAll(searchBody)) {
            if (results.size >= limit) break
            val path = normalizeLibPath(m.groupValues[1])
            if (path.contains("index", ignoreCase = true)) continue
            val title = cleanHtmlLabel(m.groupValues[2])
            if (title.length < 2 || title.equals("огл", ignoreCase = true)) continue
            val authorGuess = path.split('/').filter { it.isNotBlank() }.dropLast(1).lastOrNull()
                ?.replace('_', ' ') ?: "Библиотека Мошкова"

            results.add(
                OnlineBookItem(
                    id = "libru_${path.hashCode()}",
                    title = title,
                    author = authorGuess,
                    source = OnlineLibrarySource.LIB_RU_MAIN,
                    formatLabel = "FB2",
                    description = "Бесплатная книга с Lib.ru",
                    downloadUrl = "$BASE_URL$path"
                )
            )
        }

        if (results.size >= limit) {
            return results.distinctBy { it.downloadUrl }.take(limit)
        }

        // 2. Author directories found in search results
        val dirRegex = Regex(
            """<a[^>]+href=(/[^>\s"'<>]+/)[^>]*>(.*?)</a>""",
            RegexOption.IGNORE_CASE
        )
        val candidateDirs = dirRegex.findAll(searchBody)
            .map { m ->
                val path = normalizeLibPath(m.groupValues[1])
                val label = cleanHtmlLabel(m.groupValues[2])
                    .replace("[dir]", "", ignoreCase = true)
                    .trim()
                path to label
            }
            .filter { (path, label) ->
                path.endsWith("/") &&
                    path.uppercase() !in skippedTopDirs &&
                    !path.contains("GrepSearch", ignoreCase = true) &&
                    !path.contains("http:", ignoreCase = true) &&
                    label.length >= 2
            }
            .distinctBy { it.first }
            .take(2)
            .toList()

        val queryTokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }

        for ((dirPath, dirLabel) in candidateDirs) {
            val works = runCatching { fetchBooksInDirectory(dirPath, dirLabel) }.getOrDefault(emptyList())
            val prioritized = if (queryTokens.isEmpty()) {
                works.take(10)
            } else {
                // Score EVERY book in the author's full directory (never truncate before matching!)
                val scored = works.sortedByDescending { w ->
                    val t = w.title.lowercase()
                    var score = 0
                    if (t.contains(query.lowercase())) score += 100
                    score += queryTokens.count { tok -> t.contains(tok) } * 20
                    score
                }
                scored.take(10)
            }
            for (book in prioritized) {
                if (results.size >= limit) break
                results.add(book)
            }
            if (results.size >= limit) break
        }

        return results.distinctBy { it.downloadUrl }.take(limit)
    }

    private fun fetchSubdirectories(categoryPath: String): List<Pair<String, String>> {
        val html = HttpHelper.getStringAutoCharset("$BASE_URL$categoryPath", KOI8_R)
        val regex = Regex("""<a[^>]+href=([A-Za-z0-9_]+/)[^>]*><b>([^<]+)</b></a>""", RegexOption.IGNORE_CASE)
        return regex.findAll(html).map { m ->
            val sub = normalizeLibPath("$categoryPath${m.groupValues[1]}")
            val label = cleanHtmlLabel(m.groupValues[2])
            sub to label
        }.filter { it.second.length >= 2 }.distinctBy { it.first }.toList()
    }

    private fun fetchBooksInDirectory(dirPath: String, authorNameOverride: String?): List<OnlineBookItem> {
        dirBooksCache[dirPath]?.let { return it }
        val dirUrl = "$BASE_URL$dirPath"
        val html = HttpHelper.getStringAutoCharset(dirUrl, KOI8_R)

        val pageAuthor = authorNameOverride?.takeIf { it.isNotBlank() }
            ?: Regex("<title>Lib\\.Ru:\\s*(.*?)</title>", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.let { cleanHtmlLabel(it) }
                ?.takeIf { it.isNotBlank() }
            ?: dirPath.trim('/').substringAfterLast('/').replace('_', ' ')

        val bookRegex = Regex(
            """<a[^>]+href=([^>\s"'<>]+\.txt)[^>]*><b>(.*?)</b></a>""",
            RegexOption.IGNORE_CASE
        )
        val allBooks = bookRegex.findAll(html)
            .mapNotNull { m ->
                val href = m.groupValues[1].trim()
                val title = cleanHtmlLabel(m.groupValues[2])
                if (title.length < 2 ||
                    title.equals("огл", ignoreCase = true) ||
                    title.equals("содержание", ignoreCase = true) ||
                    title.equals("комментарии", ignoreCase = true)
                ) {
                    return@mapNotNull null
                }
                val fullPath = if (href.startsWith("/")) {
                    normalizeLibPath(href)
                } else {
                    normalizeLibPath("$dirPath$href")
                }
                OnlineBookItem(
                    id = "libru_${fullPath.hashCode()}",
                    title = title,
                    author = pageAuthor,
                    source = OnlineLibrarySource.LIB_RU_MAIN,
                    formatLabel = "FB2",
                    description = "Бесплатная книга с Lib.ru",
                    downloadUrl = "$BASE_URL$fullPath"
                )
            }
            .distinctBy { it.downloadUrl }
            .toList()
        if (allBooks.isNotEmpty()) {
            dirBooksCache[dirPath] = allBooks
        }
        return allBooks
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val asciiUrl = if (item.downloadUrl.endsWith("_Ascii.txt", ignoreCase = true)) {
            item.downloadUrl
        } else {
            "${item.downloadUrl}_Ascii.txt"
        }

        val plainText = runCatching {
            val txt = HttpHelper.getStringAutoCharset(
                asciiUrl,
                KOI8_R,
                HttpHelper.DOWNLOAD_CONNECT_TIMEOUT_MS,
                HttpHelper.DOWNLOAD_READ_TIMEOUT_MS
            )
            if (txt.length < 80) throw IllegalStateException("Empty ascii")
            txt
        }.getOrElse {
            val html = HttpHelper.getStringAutoCharset(
                item.downloadUrl,
                KOI8_R,
                HttpHelper.DOWNLOAD_CONNECT_TIMEOUT_MS,
                HttpHelper.DOWNLOAD_READ_TIMEOUT_MS
            )
            val withoutHeader = html.indexOf("<pre>", ignoreCase = true).let { idx ->
                if (idx >= 0) html.substring(idx) else html
            }
            cleanHtmlLabel(
                withoutHeader
                    .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("</(p|div|dd|h[1-6])>", RegexOption.IGNORE_CASE), "\n\n")
            )
        }

        val parsed = TxtParser.parseText(plainText, item.title)
        val fb2Xml = Fb2Builder.buildFb2Xml(
            title = item.title,
            author = item.author,
            annotation = "Загружено бесплатно из Библиотеки Максима Мошкова (lib.ru).",
            chapters = parsed.chapters
        )
        return fb2Xml.toByteArray(Charsets.UTF_8)
    }

    internal fun encodeKoi8Url(text: String): String {
        val bytes = text.toByteArray(KOI8_R)
        return buildString(bytes.size * 3) {
            for (b in bytes) {
                val unsigned = b.toInt() and 0xFF
                if (unsigned in 'a'.code..'z'.code ||
                    unsigned in 'A'.code..'Z'.code ||
                    unsigned in '0'.code..'9'.code
                ) {
                    append(unsigned.toChar())
                } else if (unsigned == ' '.code) {
                    append('+')
                } else {
                    append(String.format("%%%02X", unsigned))
                }
            }
        }
    }

    internal fun normalizeLibPath(rawPath: String): String {
        val parts = rawPath.split('/')
        val resolved = ArrayDeque<String>()
        for (p in parts) {
            when {
                p.isBlank() || p == "." -> Unit
                p == ".." -> if (resolved.isNotEmpty()) resolved.removeLast()
                else -> resolved.addLast(p)
            }
        }
        val suffix = if (rawPath.endsWith("/")) "/" else ""
        return "/" + resolved.joinToString("/") + suffix
    }

    private fun cleanHtmlLabel(raw: String): String {
        val stripped = raw.replace(Regex("<[^>]+>"), " ")
        return EpubParser.decodeHtmlEntities(stripped)
            .replace(Regex("[ \\t]+"), " ")
            .trim()
    }
}
