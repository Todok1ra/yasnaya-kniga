package ru.yasnayakniga.reader.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "opds_catalogs")
data class OpdsCatalogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis()
)
