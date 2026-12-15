package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.parser.EpubParser
import ru.yasnayakniga.reader.data.parser.TxtParser
import java.nio.charset.Charset

/**
 * Full Lib.ru (Maxim Moshkov's Library) client covering modern/20th-century prose,
 * detectives, sci-fi, foreign literature, memoirs, tales, and history.
 * Works in Russia without VPN and delivers 100% free full texts via _Ascii.txt.
 */
object LibRuMainClient {

    private const val BASE_URL = "http://lib.ru"
    private val KOI8_R: Charset = Charset.forName("KOI8-R")

    fun search(query: String, limit: Int = 10): List<OnlineBookItem> {
        val trimmed = query.trim().ifBlank { "Шукшин" }
        val encodedQuery = encodeKoi8Url(trimmed)
        val searchUrl = "$BASE_URL/GrepSearch?Search=$encodedQuery"
        val html = HttpHelper.getString(searchUrl, KOI8_R)

        return parseGrepSearchAndResolve(html, trimmed, limit)
    }

    internal fun parseGrepSearchAndResolve(html: String, query: String, limit: Int): List<OnlineBookItem> {
        val results = mutableListOf<OnlineBookItem>()

        // 1. Direct .txt book links found in GrepSearch
        val directBookRegex = Regex(
            """<a[^>]+href=(/[^>\s"']+\.txt)[^>]*>(.*?)</a>""",
            RegexOption.IGNORE_CASE
        )
        for (m in directBookRegex.findAll(html)) {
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

        // 2. Author / topic directories returned by GrepSearch
        val dirRegex = Regex(
            """<a[^>]+href=(/[A-Z0-9_/\.\-]+/)[^>]*>(?:<font[^>]*>)?(?:\[dir\]\s*)?(?:<b>)?(.*?)(?:</b>)?(?:</font>)?</a>""",
            RegexOption.IGNORE_CASE
        )
        val skippedRoots = setOf(
            "/", "/PROZA/", "/INPROZ/", "/POEZIQ/", "/RUFANT/", "/INOFANT/",
            "/RUSS_DETEKTIW/", "/TALES/", "/MEMUARY/", "/HISTORY/", "/HITPARAD/",
            "/NEWPROZA/", "/ANEKDOTY/", "/PSIHO/", "/PXESY/", "/PRIVATE/"
        )

        val candidateDirs = dirRegex.findAll(html)
            .map { m ->
                val path = normalizeLibPath(m.groupValues[1])
                val label = cleanHtmlLabel(m.groupValues[2]).replace("[dir]", "").trim()
                path to label
            }
            .filter { (path, label) ->
                path.endsWith("/") &&
                    path !in skippedRoots &&
                    !path.contains("GrepSearch", ignoreCase = true) &&
                    label.length >= 2
            }
            .distinctBy { it.first }
            .take(3)
            .toList()

        val queryTokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }

        for ((dirPath, dirLabel) in candidateDirs) {
            val works = runCatching { fetchBooksInDirectory(dirPath, dirLabel) }.getOrDefault(emptyList())
            val prioritized = if (queryTokens.isEmpty()) {
                works
            } else {
                val matched = works.filter { w ->
                    queryTokens.any { tok -> w.title.lowercase().contains(tok) }
                }
                if (matched.isNotEmpty()) matched + works else works
            }
            for (book in prioritized) {
                if (results.size >= limit) break
                results.add(book)
            }
            if (results.size >= limit) break
        }

        return results.distinctBy { it.downloadUrl }.take(limit)
    }

    private fun fetchBooksInDirectory(dirPath: String, authorName: String): List<OnlineBookItem> {
        val dirUrl = "$BASE_URL$dirPath"
        val html = HttpHelper.getString(dirUrl, KOI8_R)
        val bookRegex = Regex(
            """<a[^>]+href=([^>\s"']+\.txt)[^>]*><b>(.*?)</b></a>""",
            RegexOption.IGNORE_CASE
        )
        return bookRegex.findAll(html)
            .mapNotNull { m ->
                val href = m.groupValues[1].trim()
                val title = cleanHtmlLabel(m.groupValues[2])
                if (title.length < 2 || title.equals("огл", ignoreCase = true) ||
                    title.equals("содержание", ignoreCase = true)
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
                    author = authorName,
                    source = OnlineLibrarySource.LIB_RU_MAIN,
                    formatLabel = "FB2",
                    description = "Бесплатная книга с Lib.ru",
                    downloadUrl = "$BASE_URL$fullPath"
                )
            }
            .distinctBy { it.downloadUrl }
            .take(8)
            .toList()
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val asciiUrl = if (item.downloadUrl.endsWith("_Ascii.txt", ignoreCase = true)) {
            item.downloadUrl
        } else {
            "${item.downloadUrl}_Ascii.txt"
        }

        val plainText = runCatching {
            HttpHelper.getString(asciiUrl, KOI8_R)
        }.getOrElse {
            val html = HttpHelper.getString(item.downloadUrl, KOI8_R)
            cleanHtmlLabel(
                html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("</(p|div|dd)>", RegexOption.IGNORE_CASE), "\n\n")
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
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
