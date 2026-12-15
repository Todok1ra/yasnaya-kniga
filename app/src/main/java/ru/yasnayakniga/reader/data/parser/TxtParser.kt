package ru.yasnayakniga.reader.data.parser

import ru.yasnayakniga.reader.data.model.BookChapter
import ru.yasnayakniga.reader.data.model.ParsedBook
import java.io.File

object TxtParser {

    private val CHAPTER_HEADING_REGEX = Regex(
        """^(Глава|Часть|Раздел|Книга|Пролог|Эпилог|Chapter|Part)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(file: File, fallbackTitle: String = file.nameWithoutExtension): ParsedBook {
        val text = EncodingDetector.decodeBytes(file.readBytes())
        return parseText(text, fallbackTitle)
    }

    fun parseText(rawText: String, fallbackTitle: String): ParsedBook {
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isBlank()) {
            return ParsedBook(
                title = fallbackTitle,
                author = "Автор не указан",
                chapters = listOf(BookChapter(0, fallbackTitle, listOf("Файл пуст.")))
            )
        }

        val blocks = normalized
            .split(Regex("\\n\\s*\\n+"))
            .map { block ->
                block.lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            }
            .filter { it.isNotBlank() }

        var title = fallbackTitle
        var author = "Автор не указан"
        var startIndex = 0

        // Detect optional header block with author + title
        if (blocks.isNotEmpty() && !isChapterHeading(blocks[0])) {
            val firstLines = blocks[0].lines()
            if (firstLines.size == 2 && firstLines[0].length <= 60 && firstLines[1].length <= 80) {
                author = firstLines[0]
                title = firstLines[1]
                startIndex = 1
            }
        }

        val contentBlocks = blocks.drop(startIndex)
        val hasExplicitChapters = contentBlocks.any { isChapterHeading(it) }

        val chapters = if (hasExplicitChapters) {
            splitByHeadings(contentBlocks, title)
        } else {
            splitIntoComfortableParts(contentBlocks, title)
        }

        return ParsedBook(
            title = title.trim(),
            author = author.trim(),
            chapters = chapters
        )
    }

    private fun isChapterHeading(block: String): Boolean {
        val firstLine = block.lines().firstOrNull()?.trim().orEmpty()
        return firstLine.length <= 90 &&
            block.lines().size <= 2 &&
            CHAPTER_HEADING_REGEX.matches(firstLine)
    }

    private fun splitByHeadings(blocks: List<String>, fallbackTitle: String): List<BookChapter> {
        val chapters = mutableListOf<BookChapter>()
        var currentTitle = "Вступление"
        var currentParagraphs = mutableListOf<String>()

        for (block in blocks) {
            if (isChapterHeading(block)) {
                if (currentParagraphs.isNotEmpty()) {
                    chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs))
                    currentParagraphs = mutableListOf()
                }
                currentTitle = block.replace("\n", " — ").trim()
            } else {
                currentParagraphs.add(block)
            }
        }

        if (currentParagraphs.isNotEmpty()) {
            chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs))
        }

        if (chapters.isEmpty()) {
            chapters.add(BookChapter(0, fallbackTitle, blocks))
        }
        return chapters
    }

    private fun splitIntoComfortableParts(blocks: List<String>, fallbackTitle: String): List<BookChapter> {
        val chunkSize = 35
        if (blocks.size <= chunkSize) {
            return listOf(BookChapter(0, fallbackTitle, blocks))
        }
        return blocks.chunked(chunkSize).mapIndexed { index, part ->
            BookChapter(
                index = index,
                title = "Часть ${index + 1}",
                paragraphs = part
            )
        }
    }
}
