package ru.yasnayakniga.reader.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val author: String,
    val format: String,
    val filePath: String,
    val coverPath: String? = null,
    val annotation: String = "",
    val currentChapterIndex: Int = 0,
    val currentParagraphIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val totalChapters: Int = 1,
    val totalPages: Int = 1,
    val progressPercent: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastReadAt: Long = 0L,
    val isSample: Boolean = false
) {
    val bookFormat: BookFormat
        get() = BookFormat.fromStorageValue(format)
}
