package ru.yasnayakniga.reader.data.parser

import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.model.ParsedBook
import java.io.File

object BookParserFacade {

    fun parseTextBook(file: File, format: BookFormat, fallbackTitle: String = file.nameWithoutExtension): ParsedBook {
        return when (format) {
            BookFormat.FB2 -> Fb2Parser.parse(file, fallbackTitle)
            BookFormat.EPUB -> EpubParser.parse(file, fallbackTitle)
            BookFormat.TXT -> TxtParser.parse(file, fallbackTitle)
            BookFormat.PDF -> throw IllegalArgumentException("PDF files are rendered via PdfRenderer")
        }
    }
}
