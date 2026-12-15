package ru.yasnayakniga.reader.data.online

import ru.yasnayakniga.reader.data.model.BookChapter

object Fb2Builder {

    fun buildFb2Xml(
        title: String,
        author: String,
        annotation: String = "",
        chapters: List<BookChapter>
    ): String {
        val safeTitle = escapeXml(title.ifBlank { "Без названия" })
        val nameParts = author.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val firstName = escapeXml(nameParts.dropLast(1).joinToString(" "))
        val lastName = escapeXml(nameParts.lastOrNull() ?: "Автор не указан")

        val sb = StringBuilder(4096)
        sb.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        sb.appendLine("""<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">""")
        sb.appendLine("  <description>")
        sb.appendLine("    <title-info>")
        sb.appendLine("      <author>")
        if (firstName.isNotBlank()) {
            sb.appendLine("        <first-name>$firstName</first-name>")
        }
        sb.appendLine("        <last-name>$lastName</last-name>")
        sb.appendLine("      </author>")
        sb.appendLine("      <book-title>$safeTitle</book-title>")
        if (annotation.isNotBlank()) {
            sb.appendLine("      <annotation>")
            sb.appendLine("        <p>${escapeXml(annotation.trim())}</p>")
            sb.appendLine("      </annotation>")
        }
        sb.appendLine("      <lang>ru</lang>")
        sb.appendLine("    </title-info>")
        sb.appendLine("  </description>")
        sb.appendLine("  <body>")

        val safeChapters = chapters.ifEmpty {
            listOf(BookChapter(0, title, listOf("Текст книги недоступен.")))
        }

        for (chapter in safeChapters) {
            sb.appendLine("    <section>")
            if (chapter.title.isNotBlank()) {
                sb.appendLine("      <title><p>${escapeXml(chapter.title.trim())}</p></title>")
            }
            for (paragraph in chapter.paragraphs) {
                val trimmed = paragraph.trim()
                if (trimmed.isNotBlank()) {
                    sb.appendLine("      <p>${escapeXml(trimmed)}</p>")
                }
            }
            sb.appendLine("    </section>")
        }

        sb.appendLine("  </body>")
        sb.appendLine("</FictionBook>")
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    if (ch == '\n' || ch == '\r' || ch == '\t' || ch.code >= 0x20) {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }
}
