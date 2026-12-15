package ru.yasnayakniga.reader.data.model

data class BookChapter(
    val index: Int,
    val title: String,
    val paragraphs: List<String>
)

data class ParsedBook(
    val title: String,
    val author: String,
    val annotation: String = "",
    val coverBytes: ByteArray? = null,
    val chapters: List<BookChapter>
)
