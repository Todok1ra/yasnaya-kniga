package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.parser.EpubParser
import java.nio.charset.Charset

object AzLibRuClient {

    private const val BASE_URL = "http://az.lib.ru"
    private val CP1251: Charset = Charset.forName("windows-1251")

    private data class AzAuthor(val path: String, val name: String, val keywords: List<String>)

    private val popularAuthors = listOf(
        AzAuthor("/c/chehow_a_p/", "Чехов Антон Павлович", listOf("чехов", "каштанка", "вишневый", "дама", "палата")),
        AzAuthor("/p/pushkin_a_s/", "Пушкин Александр Сергеевич", listOf("пушкин", "онегин", "капитанская", "дубровский", "сказки")),
        AzAuthor("/t/tolstoj_l_n/", "Толстой Лев Николаевич", listOf("толстой", "война", "каренина", "детство", "казаки")),
        AzAuthor("/d/dostoewskij_f_m/", "Достоевский Фёдор Михайлович", listOf("достоевский", "преступление", "идиот", "карамазовы")),
        AzAuthor("/g/gogolx_n_w/", "Гоголь Николай Васильевич", listOf("гоголь", "мертвые", "ревизор", "тараc", "вечера", "вий")),
        AzAuthor("/t/turgenew_i_s/", "Тургенев Иван Сергеевич", listOf("тургенев", "отцы", "муму", "записки", "ася")),
        AzAuthor("/l/lermontow_m_j/", "Лермонтов Михаил Юрьевич", listOf("лермонтов", "герой", "мцыри", "демон")),
        AzAuthor("/b/bunin_i_a/", "Бунин Иван Алексеевич", listOf("бунин", "темные", "антоновские", "господин")),
        AzAuthor("/k/kuprin_a_i/", "Куприн Александр Иванович", listOf("куприн", "гранатовый", "олеся", "поединок")),
        AzAuthor("/l/leskow_n_s/", "Лесков Николай Семёнович", listOf("лесков", "левша", "очарованный")),
        AzAuthor("/g/goncharow_i_a/", "Гончаров Иван Александрович", listOf("гончаров", "обломов", "обрыв")),
        AzAuthor("/o/ostrowskij_a_n/", "Островский Александр Николаевич", listOf("островский", "гроза", "бесприданница")),
        AzAuthor("/k/krylow_i_a/", "Крылов Иван Андреевич", listOf("крылов", "басни")),
        AzAuthor("/b/bazhow_p_p/", "Бажов Павел Петрович", listOf("бажов", "малахитовая", "хозяйка", "сказы"))
    )

    private val letterSlugMap = mapOf(
        'а' to "a", 'б' to "b", 'в' to "w", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "e", 'ж' to "z", 'з' to "z", 'и' to "i",
        'й' to "j", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "c",
        'ш' to "s", 'щ' to "s", 'э' to "e", 'ю' to "j", 'я' to "j"
    )

    fun search(query: String, limit: Int = 10): List<OnlineBookItem> {
        val q = query.trim().lowercase()
        val targetAuthors = mutableListOf<AzAuthor>()

        if (q.isBlank()) {
            targetAuthors.addAll(popularAuthors.take(2))
        } else {
            val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
            val matchedPopular = popularAuthors.filter { author ->
                val lowerName = author.name.lowercase()
                tokens.any { tok -> lowerName.contains(tok) || author.keywords.any { it.contains(tok) } }
            }
            targetAuthors.addAll(matchedPopular.take(2))

            // Also search live alphabetical author index if needed
            if (targetAuthors.isEmpty() && q.isNotEmpty()) {
                val firstChar = q.first()
                val letterSlug = letterSlugMap[firstChar]
                if (letterSlug != null) {
                    runCatching {
                        val indexHtml = HttpHelper.getString("$BASE_URL/$letterSlug/", CP1251)
                        val authorRegex = Regex("""<a[^>]+href=(/[a-z]/[a-z0-9_]+/)[^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE)
                        authorRegex.findAll(indexHtml)
                            .map { m ->
                                AzAuthor(
                                    path = m.groupValues[1],
                                    name = EpubParser.decodeHtmlEntities(m.groupValues[2]).trim(),
                                    keywords = emptyList()
                                )
                            }
                            .filter { a -> tokens.any { tok -> a.name.lowercase().contains(tok) } }
                            .take(2)
                            .forEach { targetAuthors.add(it) }
                    }
                }
            }
        }

        val results = mutableListOf<OnlineBookItem>()
        for (author in targetAuthors.distinctBy { it.path }) {
            val works = runCatching { fetchAuthorWorks(author) }.getOrDefault(emptyList())
            val filtered = if (q.isBlank()) {
                works.take(4)
            } else {
                val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
                val authorLower = author.name.lowercase()
                val titleTokens = tokens.filter { !authorLower.contains(it) }
                if (titleTokens.isEmpty()) {
                    works.take(6)
                } else {
                    works.filter { work ->
                        val tLower = work.title.lowercase()
                        titleTokens.any { tok -> tLower.contains(tok) }
                    }.ifEmpty { works.take(4) }
                }
            }
            results.addAll(filtered)
            if (results.size >= limit) break
        }
        return results.distinctBy { it.id }.take(limit)
    }

    private fun fetchAuthorWorks(author: AzAuthor): List<OnlineBookItem> {
        val html = HttpHelper.getString("$BASE_URL${author.path}", CP1251)
        val regex = Regex("""<a[^>]+href=(text_\d+\.shtml)[^>]*><b>(.*?)</b></a>""", RegexOption.IGNORE_CASE)
        return regex.findAll(html).map { m ->
            val file = m.groupValues[1]
            val title = EpubParser.decodeHtmlEntities(m.groupValues[2].replace(Regex("<[^>]+>"), "")).trim()
            val fullUrl = "$BASE_URL${author.path}$file"
            OnlineBookItem(
                id = "az_${author.path.hashCode()}_$file",
                title = title,
                author = author.name,
                source = OnlineLibrarySource.AZ_LIB_RU,
                formatLabel = "FB2",
                description = "Библиотека Максима Мошкова — Классика (az.lib.ru)",
                downloadUrl = fullUrl
            )
        }.filter { it.title.isNotBlank() }.toList()
    }

    fun downloadAsFb2(item: OnlineBookItem): ByteArray {
        val html = HttpHelper.getString(item.downloadUrl, CP1251)
        val chapters = parseAzLibHtml(html, item.title)
        val fb2Xml = Fb2Builder.buildFb2Xml(
            title = item.title,
            author = item.author,
            annotation = "Загружено из Библиотеки Максима Мошкова (az.lib.ru).",
            chapters = chapters
        )
        return fb2Xml.toByteArray(Charsets.UTF_8)
    }

    internal fun parseAzLibHtml(html: String, fallbackTitle: String): List<BookChapter> {
        val startMarker = "Собственно произведение"
        val startIdx = html.indexOf(startMarker).let { if (it >= 0) html.indexOf("-->", it) + 3 else 0 }
            .coerceIn(0, html.length)
        val sliced = html.substring(startIdx)
        val endIdx = sliced.indexOf("<!--------------------------------------------------->")
            .takeIf { it > 100 } ?: sliced.length

        val body = sliced.substring(0, endIdx)
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val prepared = body
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<dd[^>]*>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("</(p|div|h[1-6]|li)>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<(p|div|h[1-6]|li)[^>]*>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<[^>]+>"), "")

        val paragraphs = EpubParser.decodeHtmlEntities(prepared)
            .split(Regex("\\n\\s*\\n+"))
            .map { block ->
                block.lines()
                    .map { it.trim().replace(Regex("[ \\t]+"), " ") }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            }
            .filter { it.length >= 2 }

        if (paragraphs.isEmpty()) {
            return listOf(BookChapter(0, fallbackTitle, listOf("Текст произведения не найден.")))
        }

        // Split long texts into comfortable ~40-paragraph chapters for easy reading & navigation
        return if (paragraphs.size <= 45) {
            listOf(BookChapter(0, fallbackTitle, paragraphs))
        } else {
            paragraphs.chunked(40).mapIndexed { idx, chunk ->
                BookChapter(
                    index = idx,
                    title = if (idx == 0) fallbackTitle else "Часть ${idx + 1}",
                    paragraphs = chunk
                )
            }
        }
    }
}
