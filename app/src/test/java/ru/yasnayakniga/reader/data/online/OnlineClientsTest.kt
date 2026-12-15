package ru.yasnayakniga.reader.data.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.yasnayakniga.reader.data.model.BookChapter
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
}
