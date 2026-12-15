package ru.yasnayakniga.reader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.yasnayakniga.reader.data.model.BookFormat
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookParsersTest {

    @Test
    fun `detects supported formats from filenames`() {
        assertEquals(BookFormat.FB2, BookFormat.fromFileName("pushkin.fb2"))
        assertEquals(BookFormat.FB2, BookFormat.fromFileName("chekhov.fb2.zip"))
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("tolstoy.epub"))
        assertEquals(BookFormat.TXT, BookFormat.fromFileName("notes.TXT"))
        assertEquals(BookFormat.PDF, BookFormat.fromFileName("document.pdf"))
        assertEquals(null, BookFormat.fromFileName("photo.jpg"))
    }

    @Test
    fun `decodes windows-1251 Russian text automatically`() {
        val sample = "Глава 1. Добрый день, читатель!"
        val cp1251Bytes = sample.toByteArray(Charset.forName("windows-1251"))
        val decoded = EncodingDetector.decodeBytes(cp1251Bytes)
        assertEquals(sample, decoded)
    }

    @Test
    fun `parses FB2 metadata and chapters`() {
        val fb2Xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook>
              <description>
                <title-info>
                  <author>
                    <first-name>Антон</first-name>
                    <last-name>Чехов</last-name>
                  </author>
                  <book-title>Рассказы</book-title>
                  <annotation><p>Избранные рассказы.</p></annotation>
                </title-info>
              </description>
              <body>
                <section>
                  <title><p>Глава 1</p></title>
                  <p>Первый абзац рассказа.</p>
                  <p>Второй абзац рассказа.</p>
                </section>
                <section>
                  <title><p>Глава 2</p></title>
                  <p>Продолжение истории.</p>
                </section>
              </body>
            </FictionBook>
        """.trimIndent()

        val parsed = Fb2Parser.parseBytes(fb2Xml.toByteArray(Charsets.UTF_8), "fallback")
        assertEquals("Рассказы", parsed.title)
        assertEquals("Антон Чехов", parsed.author)
        assertEquals("Избранные рассказы.", parsed.annotation)
        assertEquals(2, parsed.chapters.size)
        assertEquals("Глава 1", parsed.chapters[0].title)
        assertEquals(2, parsed.chapters[0].paragraphs.size)
        assertEquals("Продолжение истории.", parsed.chapters[1].paragraphs.first())
    }

    @Test
    fun `parses TXT with chapter headings`() {
        val txt = """
            Иван Крылов
            Избранные басни

            Глава 1. Ворона и Лисица

            Уж сколько раз твердили миру.

            Глава 2. Квартет

            Проказница-Мартышка, Осёл, Козёл да косолапый Мишка.
        """.trimIndent()

        val parsed = TxtParser.parseText(txt, "fallback")
        assertEquals("Избранные басни", parsed.title)
        assertEquals("Иван Крылов", parsed.author)
        assertEquals(2, parsed.chapters.size)
        assertEquals("Глава 1. Ворона и Лисица", parsed.chapters[0].title)
        assertTrue(parsed.chapters[1].paragraphs.first().contains("Мартышка"))
    }

    @Test
    fun `parses minimal EPUB archive`() {
        val tempEpub = File.createTempFile("sample_test_", ".epub")
        try {
            ZipOutputStream(tempEpub.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <?xml version="1.0"?>
                    <container version="1.0">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package>
                      <metadata>
                        <dc:title>Тихий вечер</dc:title>
                        <dc:creator>Тестовый Автор</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine>
                        <itemref idref="ch1"/>
                      </spine>
                    </package>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
                zos.write(
                    """
                    <html><body>
                      <h1>Начало пути</h1>
                      <p>Привет, &laquo;Ясная Книга&raquo;!</p>
                      <p>Второй абзац &mdash; для проверки.</p>
                    </body></html>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()
            }

            val parsed = EpubParser.parse(tempEpub, "fallback")
            assertEquals("Тихий вечер", parsed.title)
            assertEquals("Тестовый Автор", parsed.author)
            assertEquals(1, parsed.chapters.size)
            assertEquals("Начало пути", parsed.chapters[0].title)
            assertTrue(parsed.chapters[0].paragraphs.any { it.contains("«Ясная Книга»") })
            assertTrue(parsed.chapters[0].paragraphs.any { it.contains("—") })
        } finally {
            tempEpub.delete()
        }
    }
}
