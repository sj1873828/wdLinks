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
    val children: MutableList<BookmarkItem> = mutableListOf()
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
            parentId = parentId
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
    val clickLog: MutableMap<String, MutableList<Long>> = mutableMapOf()
)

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
    val remoteHasChanges: Boolean = false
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
