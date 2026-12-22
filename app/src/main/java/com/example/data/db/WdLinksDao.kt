package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WdLinksDao {

    @Query("SELECT * FROM indexed_entries WHERE activeFile = :activeFile ORDER BY orderIndex ASC")
    suspend fun getEntriesByFile(activeFile: String): List<IndexedEntryEntity>

    @Query(
        "SELECT id, contentSignature, dateAdded, icon, iconUri, articleImage, description " +
            "FROM indexed_entries WHERE activeFile = :activeFile"
    )
    suspend fun getSignatureSnapshots(activeFile: String): List<EntrySignatureTuple>

    @Query("SELECT COUNT(*) FROM indexed_entries WHERE activeFile = :activeFile")
    suspend fun countEntriesForFile(activeFile: String): Int

    @Query(
        "SELECT e.id FROM indexed_entries e " +
            "JOIN indexed_entries_fts f ON e.rowid = f.rowid " +
            "WHERE e.activeFile = :activeFile AND indexed_entries_fts MATCH :ftsQuery"
    )
    suspend fun searchEntryIdsFts(activeFile: String, ftsQuery: String): List<String>

    @Query(
        "SELECT id FROM indexed_entries " +
            "WHERE activeFile = :activeFile AND (" +
            "LOWER(decodedTitle) LIKE '%' || :lowerPattern || '%' OR " +
            "LOWER(url) LIKE '%' || :lowerPattern || '%' OR " +
            "LOWER(rawTags) LIKE '%' || :lowerPattern || '%' OR " +
            "LOWER(folderPath) LIKE '%' || :lowerPattern || '%' OR " +
            "LOWER(description) LIKE '%' || :lowerPattern || '%')"
    )
    suspend fun searchEntryIdsLike(activeFile: String, lowerPattern: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<IndexedEntryEntity>)

    @Query("DELETE FROM indexed_entries WHERE activeFile = :activeFile AND id IN (:ids)")
    suspend fun deleteEntriesByIdsChunk(activeFile: String, ids: List<String>)

    @Query("DELETE FROM indexed_entries WHERE activeFile = :activeFile")
    suspend fun deleteEntriesForFile(activeFile: String)

    @Transaction
    suspend fun applyIncrementalBatch(
        activeFile: String,
        toUpsert: List<IndexedEntryEntity>,
        idsToDelete: List<String>
    ) {
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(200).forEach { chunk ->
                upsertEntries(chunk)
            }
        }
        if (idsToDelete.isNotEmpty()) {
            idsToDelete.chunked(400).forEach { chunk ->
                deleteEntriesByIdsChunk(activeFile, chunk)
            }
        }
    }

    @Query("SELECT * FROM sync_file_state WHERE fileName = :fileName LIMIT 1")
    suspend fun getFileState(fileName: String): SyncFileStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFileState(state: SyncFileStateEntity)

    @Query("SELECT * FROM url_metadata WHERE url = :url LIMIT 1")
    suspend fun getMetadata(url: String): UrlMetadataEntity?

    @Query("SELECT * FROM url_metadata")
    suspend fun getAllMetadata(): List<UrlMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(meta: UrlMetadataEntity)

    @Query("SELECT * FROM read_later ORDER BY addedAtMs DESC")
    fun observeReadLater(): Flow<List<ReadLaterEntity>>

    @Query("SELECT * FROM read_later ORDER BY addedAtMs DESC")
    suspend fun getAllReadLater(): List<ReadLaterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadLater(item: ReadLaterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllReadLater(items: List<ReadLaterEntity>)

    @Query("DELETE FROM read_later WHERE url = :url")
    suspend fun deleteReadLater(url: String)

    @Query("DELETE FROM read_later")
    suspend fun clearReadLater()

    @Transaction
    suspend fun replaceAllReadLater(items: List<ReadLaterEntity>) {
        clearReadLater()
        if (items.isNotEmpty()) {
            upsertAllReadLater(items)
        }
    }
}
