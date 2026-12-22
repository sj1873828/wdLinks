package com.example.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "indexed_entries",
    indices = [
        Index(value = ["activeFile", "orderIndex"]),
        Index(value = ["activeFile", "parentId"]),
        Index(value = ["activeFile", "url"]),
        Index(value = ["activeFile", "isFolder"]),
        Index(value = ["activeFile", "dateAdded"])
    ]
)
data class IndexedEntryEntity(
    @PrimaryKey val rowKey: String,
    val id: String,
    val activeFile: String,
    val isFolder: Boolean,
    val parentId: String?,
    val title: String,
    val decodedTitle: String,
    val url: String,
    val normalizedUrl: String,
    val rawTags: String,
    val dateAdded: Long,
    val lastModified: Long,
    val icon: String,
    val iconUri: String,
    val articleImage: String,
    val description: String,
    val folderPath: String,
    val depth: Int,
    val orderIndex: Int,
    val globalPos: Int,
    val contentSignature: String,
    val updatedAt: Long
)

@Fts4(contentEntity = IndexedEntryEntity::class)
@Entity(tableName = "indexed_entries_fts")
data class IndexedEntryFtsEntity(
    val decodedTitle: String,
    val url: String,
    val folderPath: String,
    val rawTags: String,
    val description: String
)

data class EntrySignatureTuple(
    val id: String,
    val contentSignature: String,
    val dateAdded: Long,
    val icon: String,
    val iconUri: String,
    val articleImage: String,
    val description: String
)

@Entity(tableName = "url_metadata")
data class UrlMetadataEntity(
    @PrimaryKey val url: String,
    val title: String,
    val favicon: String,
    val articleImage: String,
    val description: String,
    val fetchedAt: Long
)

@Entity(tableName = "read_later")
data class ReadLaterEntity(
    @PrimaryKey val url: String,
    val title: String,
    val addedAtIso: String,
    val addedAtMs: Long,
    val dirty: Boolean = false
)

@Entity(tableName = "sync_file_state")
data class SyncFileStateEntity(
    @PrimaryKey val fileName: String,
    val etag: String,
    val lastModifiedHeader: String,
    val fileSignature: String,
    val lastSyncTime: Long,
    val totalItems: Int
)
