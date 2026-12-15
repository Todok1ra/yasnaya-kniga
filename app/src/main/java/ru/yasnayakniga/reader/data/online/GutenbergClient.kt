package ru.yasnayakniga.reader.data.online

import org.json.JSONObject
import ru.yasnayakniga.reader.data.model.BookFormat
import java.net.URLEncoder

object GutenbergClient {

    private const val API_URL = "https://gutendex.com/books/"

    fun search(query: String, limit: Int = 10): List<OnlineBookItem> {
        val trimmed = query.trim()
        val url = if (trimmed.isBlank()) {
            "$API_URL?languages=ru"
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            "$API_URL?search=$encoded"
        }

        val json = JSONObject(HttpHelper.getString(url, Charsets.UTF_8))
        val resultsArr = json.optJSONArray("results") ?: return emptyList()

        val items = mutableListOf<OnlineBookItem>()
        for (i in 0 until resultsArr.length()) {
            if (items.size >= limit) break
            val bookObj = resultsArr.getJSONObject(i)
            val id = bookObj.optLong("id", -1L)
            val title = bookObj.optString("title").trim()
            if (id <= 0L || title.isBlank()) continue

            val authorsArr = bookObj.optJSONArray("authors")
            val authorNames = mutableListOf<String>()
            if (authorsArr != null) {
                for (a in 0 until authorsArr.length()) {
                    val name = authorsArr.getJSONObject(a).optString("name").trim()
                    if (name.isNotBlank()) authorNames.add(name)
                }
            }
            val author = authorNames.joinToString(", ").ifBlank { "Автор не указан" }

            val formatsObj = bookObj.optJSONObject("formats") ?: continue
            val epubUrl = formatsObj.optString("application/epub+zip").takeIf { it.isNotBlank() }
            val txtUrl = formatsObj.optString("text/plain; charset=utf-8").takeIf { it.isNotBlank() }
                ?: formatsObj.optString("text/plain; charset=us-ascii").takeIf { it.isNotBlank() }
                ?: formatsObj.optString("text/plain").takeIf { it.isNotBlank() }

            val downloadUrl = epubUrl ?: txtUrl ?: continue
            val formatLabel = if (epubUrl != null) "EPUB" else "TXT"
            val coverUrl = formatsObj.optString("image/jpeg").takeIf { it.isNotBlank() }

            val langsArr = bookObj.optJSONArray("languages")
            val langs = buildList {
                if (langsArr != null) {
                    for (l in 0 until langsArr.length()) add(langsArr.optString(l))
                }
            }.joinToString(", ")

            items.add(
                OnlineBookItem(
                    id = "gutenberg_$id",
                    title = title,
                    author = author,
                    source = OnlineLibrarySource.GUTENBERG,
                    formatLabel = formatLabel,
                    description = if (langs.isNotBlank()) "Язык: $langs • Проект «Гутенберг»" else "Проект «Гутенберг»",
                    downloadUrl = downloadUrl,
                    coverUrl = coverUrl
                )
            )
        }
        return items
    }

    fun downloadBytes(item: OnlineBookItem): Pair<ByteArray, BookFormat> {
        val bytes = HttpHelper.getBytes(item.downloadUrl)
        val format = if (item.formatLabel.equals("EPUB", ignoreCase = true)) {
            BookFormat.EPUB
        } else {
            BookFormat.TXT
        }
        return bytes to format
    }
}
