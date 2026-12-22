package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class BookmarkItem(
    val id: String,
    var title: String,
    var url: String = "",
    var rawTags: String = "",
    var dateAdded: Long = System.currentTimeMillis(),
    var icon: String = "",
    var iconUri: String = "",
    var articleImage: String = "",
    val isFolder: Boolean = false,
    var parentId: String? = null,
    val children: MutableList<BookmarkItem> = mutableListOf(),
    var description: String = "",
    var lastModified: Long = 0L,
    var signature: String = ""
) {
    fun deepCopy(): BookmarkItem {
        val copy = BookmarkItem(
            id = id,
            title = title,
            url = url,
            rawTags = rawTags,
            dateAdded = dateAdded,
            icon = icon,
            iconUri = iconUri,
            articleImage = articleImage,
            isFolder = isFolder,
            parentId = parentId,
            description = description,
            lastModified = lastModified,
            signature = signature
        )
        children.forEach { copy.children.add(it.deepCopy()) }
        return copy
    }
}

@Immutable
data class BookmarkGroup(
    val id: String,
    val title: String,
    val items: List<BookmarkItem>
)

@Immutable
data class RecentFolder(
    val id: String,
    val title: String,
    val timestamp: Long
)

@Immutable
data class ClicksData(
    val clicks: MutableMap<String, Int> = mutableMapOf(),
    val pinned: MutableSet<String> = mutableSetOf(),
    val ratings: MutableMap<String, Int> = mutableMapOf(),
    val dates: MutableMap<String, Long> = mutableMapOf(),
    val clickLog: MutableMap<String, MutableList<Long>> = mutableMapOf(),
    val favorites: MutableSet<String> = mutableSetOf()
) {
    fun deepCopy(): ClicksData = ClicksData(
        clicks = clicks.toMutableMap(),
        pinned = pinned.toMutableSet(),
        ratings = ratings.toMutableMap(),
        dates = dates.toMutableMap(),
        clickLog = clickLog.mapValues { it.value.toMutableList() }.toMutableMap(),
        favorites = favorites.toMutableSet()
    )
}

data class WebDavConfig(
    val baseUrl: String = "http://192.168.1.116/dav/floccus/",
    val username: String = "",
    val password: String = "",
    val activeFile: String = "bookmarks.html",
    val autoUpload: Boolean = true,
    val proxyType: String = "local", // "local", "allorigins", "direct", "custom"
    val proxyUrl: String = "http://192.168.1.116:94/raw?url=",
    val useProxy: Boolean = true,
    val openWithNewPipe: Boolean = false,
    val clipboardMonitorEnabled: Boolean = false,
    val sortMode: String = "file",
    val sortDirection: Int = 1, // 1 = normal, -1 = inverted
    val viewMode: String = "list", // "list", "articles", "moodboard"
    val openInPrivateMode: Boolean = false,
    val pinnedFiles: List<String> = listOf("bookmarks.html"),
    val isDarkMode: Boolean? = null, // null: automatic, true: dark, false: light
    val fontSizePx: Int = 15,
    val iconSizeDp: Int = 22,
    val themeColor: String = "blue", // "blue", "teal", "green", "purple", "orange", "red", "graphite"
    val amoledDark: Boolean = false,
    val calendarMode: String = "added" // "added", "clicks"
)

enum class SyncStateStatus {
    IDLE, SYNCING, SUCCESS, ERROR, OFFLINE
}

data class SyncStatus(
    val status: SyncStateStatus = SyncStateStatus.IDLE,
    val message: String = "",
    val lastSyncTime: Long = 0L,
    val localHasChanges: Boolean = false,
    val remoteHasChanges: Boolean = false,
    val processedItems: Int = 0,
    val totalItems: Int = 0,
    val skippedItems: Int = 0,
    val updatedItems: Int = 0,
    val phase: String = ""
)

data class DomainGroup(
    val origin: String,
    val count: Int,
    val clicks: Int,
    val items: List<BookmarkItem>
)

data class FolderSuggestion(
    val folderId: String?,
    var folderTitle: String,
    val isNewFolder: Boolean,
    val items: List<BookmarkItem>,
    val score: Double
)

@Immutable
data class ReadLaterItem(
    val url: String,
    val title: String,
    val addedIso: String,
    val addedMs: Long
)

@Immutable
data class BrokenLinkEntry(
    val item: BookmarkItem,
    val reason: String,
    val statusCode: Int = 0
)

@Immutable
data class BrokenLinksCheckState(
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val wasCancelled: Boolean = false,
    val checkedCount: Int = 0,
    val totalCount: Int = 0,
    val brokenItems: List<BrokenLinkEntry> = emptyList()
)

@Immutable
data class ReviewBookmarkEntry(
    val item: BookmarkItem,
    val folderPath: String,
    val detail: String
)

@Immutable
data class ReviewEmptyFolderEntry(
    val folder: BookmarkItem,
    val fullPath: String
)

@Immutable
data class ReviewCollectionData(
    val duplicateGroups: List<List<ReviewBookmarkEntry>> = emptyList(),
    val duplicateTotalCount: Int = 0,
    val unusedBookmarks: List<ReviewBookmarkEntry> = emptyList(),
    val emptyFolders: List<ReviewEmptyFolderEntry> = emptyList(),
    val staleFavorites: List<ReviewBookmarkEntry> = emptyList(),
    val staleReadLater: List<ReadLaterItem> = emptyList()
)

@Immutable
data class SearchSuggestion(
    val section: String,
    val label: String,
    val detail: String = "",
    val insertText: String,
    val isRecent: Boolean = false
)

@Immutable
data class UndoBarState(
    val label: String,
    val pendingCount: Int
)

@Immutable
data class GroupSuggestion(
    val label: String,
    val value: String,
    val kind: String, // "query", "folder", "group", "word"
    val folderId: String? = null,
    val folderTitle: String? = null
)

@Immutable
data class GroupLinkCandidate(
    val item: BookmarkItem,
    val decodedTitle: String,
    val folderPath: String,
    val groupName: String?
)

@Immutable
data class SuggestCandidate(
    val item: BookmarkItem,
    val decodedTitle: String,
    val folderPath: String,
    val groupName: String?,
    val reason: String,
    val score: Double,
    val preChecked: Boolean
)

@Immutable
data class TreeFolderNode(
    val folder: BookmarkItem,
    val decodedTitle: String,
    val linksCount: Int,
    val depth: Int
)

@Immutable
data class GroupSummary(
    val name: String,
    val count: Int,
    val itemIds: List<String>
)

