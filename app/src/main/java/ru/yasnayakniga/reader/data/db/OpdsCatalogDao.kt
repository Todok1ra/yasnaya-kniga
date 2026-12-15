package ru.yasnayakniga.reader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import ru.yasnayakniga.reader.data.model.OpdsCatalogEntity

@Dao
interface OpdsCatalogDao {
    @Query("SELECT * FROM opds_catalogs ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<OpdsCatalogEntity>>

    @Query("SELECT * FROM opds_catalogs ORDER BY addedAt DESC")
    suspend fun getAll(): List<OpdsCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(catalog: OpdsCatalogEntity): Long

    @Query("DELETE FROM opds_catalogs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
