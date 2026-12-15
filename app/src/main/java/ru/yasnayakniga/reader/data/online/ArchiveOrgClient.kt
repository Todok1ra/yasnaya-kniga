package ru.yasnayakniga.reader.data.online

import org.json.JSONArray
import org.json.JSONObject
import ru.yasnayakniga.reader.data.model.BookFormat
import java.net.URLEncoder

/**
 * Internet Archive (archive.org) client returning ONLY free, unrestricted books
 * downloadable directly as EPUB, FB2, TXT, or PDF without VPN or borrowing.
 */
object ArchiveOrgClient {

    private const val SEARCH_API = "https://archive.org/advancedsearch.php"

    fun search(query: String, limit: Int = 8): List<OnlineBookItem> {
        val trimmed = query.trim().ifBlank { "русские сказки" }
        val safeQuery = trimmed.replace("\"", " ").replace("(", " ").replace(")", " ")
        val hasCyrillic = safeQuery.any { it in '\u0400'..'\u04FF' }

        val langFilter = if (hasCyrillic) {
            "AND (language:rus OR language:Russian)"
        } else {
            ""
        }

        val lucene = """mediatype:texts $langFilter AND -access-restricted-item:true AND (format:EPUB OR format:"Text PDF" OR format:DjVuTXT) AND ($safeQuery)"""
        val encodedQ = URLEncoder.encode(lucene, "UTF-8")
        val url = "$SEARCH_API?q=$encodedQ&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=format&rows=$limit&output=json"

        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()

        val items = mutableListOf<OnlineBookItem>()
        for (i in 0 until docs.length()) {
            val doc = docs.getJSONObject(i)
            val identifier = doc.optString("identifier").trim()
            val title = extractStringOrFirst(doc, "title").trim()
            if (identifier.isBlank() || title.isBlank()) continue

            val author = extractStringOrFirst(doc, "creator").ifBlank { "Интернет-Архив" }
            val formats = extractStringList(doc, "format")
            val formatLabel = when {
                formats.any { it.contains("EPUB", ignoreCase = true) } -> "EPUB"
                formats.any { it.contains("DjVuTXT", ignoreCase = true) || it.equals("Text", ignoreCase = true) } -> "TXT"
                formats.any { it.contains("PDF", ignoreCase = true) } -> "PDF"
                else -> "TXT"
            }

            items.add(
                OnlineBookItem(
                    id = "ia_$identifier",
                    title = title,
                    author = author,
                    source = OnlineLibrarySource.ARCHIVE_ORG,
                    formatLabel = formatLabel,
                    description = "Бесплатная книга из Интернет-Архива (archive.org)",
                    downloadUrl = "https://archive.org/metadata/$identifier/files",
                    coverUrl = "https://archive.org/services/img/$identifier"
                )
            )
        }
        return items
    }

    fun downloadBook(item: OnlineBookItem): Pair<ByteArray, BookFormat> {
        val identifier = item.id.removePrefix("ia_")
        val filesJson = JSONObject(HttpHelper.getString("https://archive.org/metadata/$identifier/files", Charsets.UTF_8))
        val filesArr = filesJson.optJSONArray("result")
            ?: throw IllegalStateException("Список файлов книги недоступен.")

        val candidates = mutableListOf<Triple<Int, String, BookFormat>>()
        for (i in 0 until filesArr.length()) {
            val f = filesArr.getJSONObject(i)
            val name = f.optString("name").trim()
            if (name.isBlank()) continue
            val lower = name.lowercase()
            val size = f.optString("size").toLongOrNull() ?: 0L
            // Avoid downloading giant >40MB scanned PDFs on mobile if smaller text/epub exists
            if (size > 45L * 1024L * 1024L) continue

            when {
                lower.endsWith(".fb2") || lower.endsWith(".fb2.zip") ->
                    candidates.add(Triple(1, name, BookFormat.FB2))
                lower.endsWith(".epub") ->
                    candidates.add(Triple(2, name, BookFormat.EPUB))
                lower.endsWith("_djvu.txt") || lower.endsWith(".txt") ->
                    candidates.add(Triple(3, name, BookFormat.TXT))
                lower.endsWith(".pdf") ->
                    candidates.add(Triple(4, name, BookFormat.PDF))
            }
        }

        val chosen = candidates.minByOrNull { it.first }
            ?: throw IllegalStateException("У этой книги нет открытого файла FB2, EPUB, TXT или PDF.")

        val encodedFileName = URLEncoder.encode(chosen.second, "UTF-8").replace("+", "%20")
        val downloadUrl = "https://archive.org/download/$identifier/$encodedFileName"
        val bytes = HttpHelper.getBytes(downloadUrl)
        return bytes to chosen.third
    }

    private fun extractStringOrFirst(obj: JSONObject, key: String): String {
        val value = obj.opt(key) ?: return ""
        return when (value) {
            is String -> value
            is JSONArray -> if (value.length() > 0) value.optString(0) else ""
            else -> value.toString()
        }
    }

    private fun extractStringList(obj: JSONObject, key: String): List<String> {
        val value = obj.opt(key) ?: return emptyList()
        return when (value) {
            is String -> listOf(value)
            is JSONArray -> (0 until value.length()).map { value.optString(it) }
            else -> emptyList()
        }
    }
}
