package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "pdf_documents")
data class PdfDocumentEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val totalPages: Int,
    val lastPageIndex: Int = 0,
    val lastSentenceIndex: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val forceOcr: Boolean = false,
    val isScannedDetected: Boolean = false
)

@Entity(tableName = "cached_page_texts")
data class CachedPageTextEntity(
    @PrimaryKey val id: String,
    val uriString: String,
    val pageIndex: Int,
    val text: String,
    val usedOcr: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun makeId(uriString: String, pageIndex: Int): String = "$uriString#$pageIndex"
    }
}

@Dao
interface PdfDocumentDao {
    @Query("SELECT * FROM pdf_documents ORDER BY lastOpenedAt DESC")
    fun observeRecentDocuments(): Flow<List<PdfDocumentEntity>>

    @Query("SELECT * FROM pdf_documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getDocument(uriString: String): PdfDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: PdfDocumentEntity)

    @Query("UPDATE pdf_documents SET lastPageIndex = :pageIndex, lastSentenceIndex = :sentenceIndex, lastOpenedAt = :openedAt WHERE uriString = :uriString")
    suspend fun updateProgress(uriString: String, pageIndex: Int, sentenceIndex: Int, openedAt: Long)

    @Query("UPDATE pdf_documents SET forceOcr = :forceOcr WHERE uriString = :uriString")
    suspend fun updateForceOcr(uriString: String, forceOcr: Boolean)

    @Query("UPDATE pdf_documents SET isScannedDetected = 1 WHERE uriString = :uriString")
    suspend fun markScannedDetected(uriString: String)

    @Query("DELETE FROM pdf_documents WHERE uriString = :uriString")
    suspend fun deleteDocument(uriString: String)

    @Query("SELECT * FROM cached_page_texts WHERE id = :id LIMIT 1")
    suspend fun getCachedPage(id: String): CachedPageTextEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedPage(page: CachedPageTextEntity)

    @Query("DELETE FROM cached_page_texts WHERE uriString = :uriString")
    suspend fun clearCachedPagesForDocument(uriString: String)
}

@Database(
    entities = [PdfDocumentEntity::class, CachedPageTextEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PdfDatabase : RoomDatabase() {
    abstract fun pdfDocumentDao(): PdfDocumentDao

    companion object {
        @Volatile
        private var INSTANCE: PdfDatabase? = null

        fun getInstance(context: Context): PdfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PdfDatabase::class.java,
                    "pdf_reader_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
