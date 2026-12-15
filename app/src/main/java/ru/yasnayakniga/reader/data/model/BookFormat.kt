package ru.yasnayakniga.reader.data.model

enum class BookFormat(val extension: String, val displayName: String) {
    FB2("fb2", "FB2"),
    EPUB("epub", "EPUB"),
    TXT("txt", "TXT"),
    PDF("pdf", "PDF");

    companion object {
        fun fromFileName(fileName: String): BookFormat? {
            val lower = fileName.lowercase()
            return when {
                lower.endsWith(".fb2") || lower.endsWith(".fb2.zip") -> FB2
                lower.endsWith(".epub") -> EPUB
                lower.endsWith(".txt") -> TXT
                lower.endsWith(".pdf") -> PDF
                else -> null
            }
        }

        fun fromStorageValue(value: String): BookFormat {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: TXT
        }
    }
}
