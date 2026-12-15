package ru.yasnayakniga.reader.data.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.parser.Fb2Parser

class OnlineClientsTest {

    @Test
    fun `builds valid FB2 XML that Fb2Parser reads back cleanly`() {
        val fb2 = Fb2Builder.buildFb2Xml(
            title = "Каштанка & Друзья",
            author = "Антон Чехов",
            annotation = "Тёплая история <классика>",
            chapters = listOf(
                BookChapter(0, "Глава 1", listOf("Молодая рыжая собака...", "Второй абзац.")),
                BookChapter(1, "Глава 2", listOf("Незнакомец позвал её."))
            )
        )

        val parsed = Fb2Parser.parseBytes(fb2.toByteArray(Charsets.UTF_8), "fallback")
        assertEquals("Каштанка & Друзья", parsed.title)
        assertEquals("Антон Чехов", parsed.author)
        assertEquals(2, parsed.chapters.size)
        assertEquals("Глава 1", parsed.chapters[0].title)
        assertEquals(2, parsed.chapters[0].paragraphs.size)
    }

    @Test
    fun `parses Wikisource title and author format`() {
        val (title, author) = WikisourceClient.parseTitleAndAuthor("Каштанка (Чехов)")
        assertEquals("Каштанка", title)
        assertEquals("Чехов", author)
    }

    @Test
    fun `parses Wikisource HTML into chapters and strips navigation`() {
        val html = """
            <div class="ws-header">Служебная шапка</div>
            <h2>Глава 1<span class="mw-editsection">[править]</span></h2>
            <p>Первый абзац текста<sup class="reference">[1]</sup>.</p>
            <p>Второй абзац текста.</p>
            <h2>Примечания</h2>
            <p>Техническое примечание.</p>
        """.trimIndent()

        val chapters = WikisourceClient.parseWikisourceHtml(html, "Fallback")
        assertEquals(1, chapters.size)
        assertEquals("Глава 1", chapters[0].title)
        assertEquals(2, chapters[0].paragraphs.size)
        assertEquals("Первый абзац текста.", chapters[0].paragraphs[0])
    }

    @Test
    fun `parses iLibrary page HTML with z-tags`() {
        val html = """
            <div id="text" class="t hya">
              <div id="thdr" class="thdr">А. Чехов. Скрипка Ротшильда</div>
              <div class="author"><z><o></o>Антон Чехов</z></div>
              <div class="title"><h1>Скрипка Ротшильда</h1></div>
              <z><o></o>Городок был маленький, хуже деревни.</z>
              <z><o></o>Жили в нём почти одни только старики.</z>
            </div>
            <div id="bn">Навигация</div>
        """.trimIndent()

        val chapter = ILibraryClient.extractPageChapter(html, "Скрипка Ротшильда", 1)
        assertEquals("Скрипка Ротшильда", chapter.title)
        assertEquals(2, chapter.paragraphs.size)
        assertTrue(chapter.paragraphs[0].startsWith("Городок был маленький"))
    }

    @Test
    fun `parses AzLibRu HTML starting from main content marker`() {
        val html = """
            <html><body>Шапка сайта
            <!----------- Собственно произведение --------------->
            <dd>&nbsp;&nbsp;Первый абзац из библиотеки Мошкова.
            <dd>&nbsp;&nbsp;Второй абзац рассказа &laquo;Толстый и тонкий&raquo;.
            <!--------------------------------------------------->
            Подвал сайта</body></html>
        """.trimIndent()

        val chapters = AzLibRuClient.parseAzLibHtml(html, "Толстый и тонкий")
        assertEquals(1, chapters.size)
        assertEquals(2, chapters[0].paragraphs.size)
        assertTrue(chapters[0].paragraphs[1].contains("«Толстый и тонкий»"))
    }

    @Test
    fun `parses OPDS 1_2 feed entries and prefers FB2 or EPUB download link`() {
        val opdsXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Домашняя библиотека</title>
              <entry>
                <id>urn:book:42</id>
                <title>Мастер и Маргарита</title>
                <author><name>Михаил Булгаков</name></author>
                <summary>Знаменитый роман.</summary>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/books/42.epub"/>
                <link rel="http://opds-spec.org/acquisition" type="application/fb2+zip" href="/books/42.fb2.zip"/>
              </entry>
            </feed>
        """.trimIndent()

        val items = OpdsClient.parseEntries(
            xml = opdsXml,
            baseUrl = "http://192.168.1.10:8080/opds",
            catalogName = "Домашняя",
            catalogId = 1L
        )
        assertEquals(1, items.size)
        assertEquals("Мастер и Маргарита", items[0].title)
        assertEquals("Михаил Булгаков", items[0].author)
        assertEquals("FB2", items[0].formatLabel)
        assertEquals("http://192.168.1.10:8080/books/42.fb2.zip", items[0].downloadUrl)
        assertEquals("Домашняя", items[0].sourceBadge)
    }

    @Test
    fun `detects book formats from magic bytes when URL has no extension`() {
        val pdfBytes = "%PDF-1.7\n...".toByteArray()
        assertEquals(BookFormat.PDF, OpdsClient.detectFormatFromLinkOrBytes("https://example.org/get?id=5", pdfBytes))

        val fb2Bytes = "<?xml version=\"1.0\"?><FictionBook>".toByteArray()
        assertEquals(BookFormat.FB2, OpdsClient.detectFormatFromLinkOrBytes("https://example.org/get?id=6", fb2Bytes))
    }

    @Test
    fun `normalizes LibRu relative paths and encodes KOI8-R search queries`() {
        assertEquals("/SHUKSHIN/", LibRuMainClient.normalizeLibPath("/PROZA/../SHUKSHIN/"))
        assertEquals("/PROZA/ABRAMOW/dom.txt", LibRuMainClient.normalizeLibPath("/PROZA/ABRAMOW/dom.txt"))

        val encoded = LibRuMainClient.encodeKoi8Url("Шукшин")
        assertTrue(encoded.startsWith("%"))
        assertTrue(encoded.length >= 18)
    }

    @Test
    fun `parses direct txt results from LibRu GrepSearch HTML`() {
        val sampleHtml = """
            <ul>
              <li><a href=/PROZA/ABRAMOW/abramov_dom.txt>Федор Абрамов. Дом</a>
              <li><a href=/PROZA/SHUKSHIN/kalina.txt>Калина красная</a>
            </ul>
        """.trimIndent()
        val items = LibRuMainClient.parseGrepSearchAndResolve(sampleHtml, "Абрамов", 5)
        assertEquals(2, items.size)
        assertEquals("http://lib.ru/PROZA/ABRAMOW/abramov_dom.txt", items[0].downloadUrl)
        assertEquals("Lib.ru", items[0].sourceBadge)
    }

    @Test
    fun `parses iLibrary live search results and normalizes page link`() {
        val searchHtml = """
            <div>
              <a href="/text/11/p.1/index.html"><b>Война</b> <b>и</b> <b>мир</b></a>
              <a href="/author/tolstoy/index.html">Л. Н. Толстой</a>
            </div>
            <div>
              <a href="/text/1146/p.2/index.html#p3"><b>Каштанка</b></a>
            </div>
        """.trimIndent()
        val items = ILibraryClient.parseSearchPageResults(searchHtml, 10)
        assertEquals(2, items.size)
        assertEquals("Война и мир", items[0].title)
        assertEquals("Л. Н. Толстой", items[0].author)
        assertEquals("https://ilibrary.ru/text/11/p.1/index.html", items[0].downloadUrl)
        assertEquals("https://ilibrary.ru/text/1146/p.1/index.html", items[1].downloadUrl)
    }
}
