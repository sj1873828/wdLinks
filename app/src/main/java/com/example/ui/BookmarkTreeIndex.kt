package com.example.ui

import androidx.compose.runtime.Immutable
import com.example.data.BookmarkRepository
import com.example.data.SqliteIndexManager
import com.example.model.BookmarkItem
import com.example.parser.NetscapeBookmarkParser
import java.net.URI
import java.text.Collator
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object SafeDateFormatter {
    private val esLocale = Locale.forLanguageTag("es")
    private val threadLocalFormat = ThreadLocal.withInitial {
        SimpleDateFormat("d MMM, yyyy", esLocale)
    }
    private val dateCache = object : LinkedHashMap<Long, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean = size > 600
    }

    fun format(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        synchronized(dateCache) {
            dateCache[timestamp]?.let { return it }
        }
        val ms = if (timestamp < 10000000000L) timestamp * 1000L else timestamp
        val str = try {
            threadLocalFormat.get()?.format(Date(ms)) ?: ""
        } catch (_: Exception) {
            ""
        }
        synchronized(dateCache) {
            dateCache[timestamp] = str
        }
        return str
    }
}

internal object TitleCollator {
    private val collator = ThreadLocal.withInitial {
        Collator.getInstance(Locale.forLanguageTag("es")).apply {
            strength = Collator.PRIMARY
        }
    }

    fun compare(a: String, b: String): Int {
        return collator.get()?.compare(a, b) ?: a.compareTo(b, ignoreCase = true)
    }
}

internal object TextNormalizer {
    private val combiningRegex = "\\p{InCombiningDiacriticalMarks}+".toRegex()
    private val wordSplitRegex = "[^a-z0-9]+".toRegex()

    fun fold(input: String): String {
        if (input.isEmpty()) return ""
        val nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
        return combiningRegex.replace(nfd, "").lowercase(Locale.ROOT)
    }

    fun extractWords(foldedText: String, limit: Int = 40): List<String> {
        if (foldedText.isEmpty()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (part in wordSplitRegex.split(foldedText)) {
            if (part.length >= 3) {
                seen.add(part)
                if (seen.size >= limit) break
            }
        }
        return seen.toList()
    }

    data class NormMap(val norm: String, val map: IntArray)

    fun normWithMap(raw: String): NormMap {
        if (raw.isEmpty()) return NormMap("", IntArray(0))
        val sb = StringBuilder(raw.length)
        val mapList = ArrayList<Int>(raw.length)
        for (i in raw.indices) {
            val chStr = raw[i].toString()
            val nfd = Normalizer.normalize(chStr, Normalizer.Form.NFD)
            val folded = combiningRegex.replace(nfd, "").lowercase(Locale.ROOT)
            for (j in folded.indices) {
                sb.append(folded[j])
                mapList.add(i)
            }
        }
        val arr = IntArray(mapList.size)
        for (i in mapList.indices) arr[i] = mapList[i]
        return NormMap(sb.toString(), arr)
    }
}

@Immutable
data class IndexedBookmark(
    val item: BookmarkItem,
    val globalPos: Int,
    val decodedTitle: String,
    val effectiveDate: Long,
    val dateFormatted: String,
    val searchBlob: String,
    val normTitle: String = TextNormalizer.fold(decodedTitle),
    val normUrl: String = item.url.lowercase(Locale.ROOT),
    val normUrlCompare: String = SqliteIndexManager.normalizeUrlForCompare(item.url),
    val normDomain: String = extractNormDomain(item.url),
    val normTagsList: List<String> = emptyList(),
    val folderPath: String = "",
    val normFolderPath: String = "",
    val normDesc: String = TextNormalizer.fold(item.description),
    val words: List<String> = emptyList(),
    val isDuplicate: Boolean = false
) {
    companion object {
        fun extractNormDomain(url: String): String {
            if (url.isBlank()) return ""
            return try {
                (URI(url).host ?: "").removePrefix("www.").lowercase(Locale.ROOT)
            } catch (_: Exception) {
                ""
            }
        }
    }
}

@Immutable
data class IndexedFolder(
    val folder: BookmarkItem,
    val depth: Int,
    val parentId: String?,
    val decodedTitle: String,
    val parentPath: String,
    val fullPath: String,
    val linksCount: Int,
    val totalItems: Int,
    val directSubfolders: List<BookmarkItem>,
    val searchBlob: String,
    val bookmarkStartIdx: Int,
    val bookmarkEndIdx: Int,
    val folderStartIdx: Int,
    val folderEndIdx: Int,
    val normTitle: String = TextNormalizer.fold(decodedTitle),
    val normFullPath: String = TextNormalizer.fold(fullPath),
    val lastIconAdded: Long = 0L
)

/**
 * Single-pass pre-indexed view of the bookmark tree modeled after the SPA's rebuildBookmarksMap().
 * Preserves each bookmark's true addition timestamp (`dateAdded`) without being overwritten by clicks,
 * and propagates `lastIconAdded` bottom-up so folder/subfolder chips stay ordered by newest link added.
 */
@Immutable
data class BookmarkTreeIndex(
    val allBookmarks: List<IndexedBookmark> = emptyList(),
    val bookmarkById: Map<String, IndexedBookmark> = emptyMap(),
    val allFolders: List<IndexedFolder> = emptyList(),
    val folderById: Map<String, IndexedFolder> = emptyMap(),
    val allFoldersFlat: List<Pair<BookmarkItem, Int>> = emptyList(),
    val allFoldersWithPath: List<BookmarkRepository.FolderWithPath> = emptyList(),
    val allUniqueTags: List<String> = emptyList(),
    val groupsCount: Int = 0,
    val rootSubfolders: List<BookmarkItem> = emptyList(),
    val rootDirectBookmarks: List<IndexedBookmark> = emptyList()
) {
    fun getParentId(folderId: String?): String? {
        if (folderId.isNullOrBlank()) return null
        return folderById[folderId]?.parentId ?: folderById[folderId]?.folder?.parentId
    }

    fun getFolderLinksCount(folderId: String): Int = folderById[folderId]?.linksCount ?: 0

    fun getDirectSubfolders(folderId: String?): List<BookmarkItem> {
        return if (folderId == null) rootSubfolders
        else folderById[folderId]?.directSubfolders ?: emptyList()
    }

    fun getBookmarksInBranch(folderId: String?): List<IndexedBookmark> {
        if (folderId == null) return allBookmarks
        val f = folderById[folderId] ?: return emptyList()
        return allBookmarks.subList(f.bookmarkStartIdx, f.bookmarkEndIdx)
    }

    fun getSubfoldersInBranch(folderId: String?): List<IndexedFolder> {
        if (folderId == null) return allFolders
        val f = folderById[folderId] ?: return emptyList()
        return allFolders.subList(f.folderStartIdx, f.folderEndIdx)
    }

    fun countPinned(pinnedSet: Set<String>): Int {
        if (pinnedSet.isEmpty()) return 0
        return allBookmarks.count { pinnedSet.contains(it.item.url) }
    }

    /** Returns clickable breadcrumb chain from root down to [folderId]: list of (folderId, decodedTitle). */
    fun getBreadcrumbChain(folderId: String?): List<Pair<String, String>> {
        if (folderId.isNullOrBlank()) return emptyList()
        val chain = mutableListOf<Pair<String, String>>()
        var cur: String? = folderId
        var guard = 0
        while (!cur.isNullOrBlank() && guard < 32) {
            val f = folderById[cur] ?: break
            chain.add(f.folder.id to f.decodedTitle)
            cur = f.parentId
            guard++
        }
        return chain.reversed()
    }

    private data class TraversalStats(val links: Int, val items: Int, val latestAddedMs: Long)

    companion object {
        val EMPTY = BookmarkTreeIndex()
        private val tagRegex = "(#[\\p{L}\\p{N}_-]+)".toRegex()

        private fun normalizeMs(ts: Long): Long {
            if (ts <= 0L) return 0L
            return if (ts < 10_000_000_000L) ts * 1000L else ts
        }

        private fun sortFoldersByLatest(
            folders: List<BookmarkItem>,
            folderMap: Map<String, IndexedFolder>
        ): List<BookmarkItem> {
            if (folders.size <= 1) return folders
            return folders
                .withIndex()
                .sortedWith(
                    compareByDescending<IndexedValue<BookmarkItem>> { folderMap[it.value.id]?.lastIconAdded ?: 0L }
                        .thenBy { it.index }
                )
                .map { it.value }
        }

        fun build(
            tree: List<BookmarkItem>,
            datesMap: Map<String, Long> = emptyMap()
        ): BookmarkTreeIndex {
            if (tree.isEmpty()) return EMPTY

            val bookmarks = ArrayList<IndexedBookmark>(256)
            val bookmarkMap = HashMap<String, IndexedBookmark>(256)
            val folders = ArrayList<IndexedFolder>(64)
            val folderMap = HashMap<String, IndexedFolder>(64)
            val foldersFlat = ArrayList<Pair<BookmarkItem, Int>>(64)
            val foldersWithPath = ArrayList<BookmarkRepository.FolderWithPath>(64)
            val tags = LinkedHashSet<String>()
            val groupNames = HashSet<String>()
            val rootSubsRaw = ArrayList<BookmarkItem>()
            val rootDirectB = ArrayList<IndexedBookmark>()
            val urlCounts = HashMap<String, Int>(256)
            var pos = 0

            fun traverse(
                nodes: List<BookmarkItem>,
                depth: Int,
                parentId: String?,
                pathParts: List<String>
            ): TraversalStats {
                var linksHere = 0
                var itemsHere = 0
                var latestHere = 0L

                for (n in nodes) {
                    if (n.isFolder) {
                        val decodedTitle = NetscapeBookmarkParser.unescapeHtml(n.title)
                        val parentPath = if (pathParts.isEmpty()) "" else pathParts.joinToString(" / ")
                        val fullPath = if (parentPath.isEmpty()) decodedTitle else "$parentPath / $decodedTitle"

                        if (depth == 0) rootSubsRaw.add(n)
                        val subDirectFoldersRaw = n.children.filter { it.isFolder }

                        val selfFolderIndex = folders.size
                        val placeholder = IndexedFolder(
                            folder = n,
                            depth = depth,
                            parentId = parentId,
                            decodedTitle = decodedTitle,
                            parentPath = parentPath,
                            fullPath = fullPath,
                            linksCount = 0,
                            totalItems = 0,
                            directSubfolders = subDirectFoldersRaw,
                            searchBlob = TextNormalizer.fold("$decodedTitle\n${n.title}\n$fullPath"),
                            bookmarkStartIdx = bookmarks.size,
                            bookmarkEndIdx = bookmarks.size,
                            folderStartIdx = selfFolderIndex + 1,
                            folderEndIdx = selfFolderIndex + 1,
                            lastIconAdded = 0L
                        )
                        folders.add(placeholder)
                        foldersFlat.add(n to depth)
                        foldersWithPath.add(BookmarkRepository.FolderWithPath(n, depth, fullPath))

                        val bmStart = bookmarks.size
                        val fStart = folders.size
                        val subStats = if (n.children.isNotEmpty()) {
                            traverse(n.children, depth + 1, n.id, pathParts + decodedTitle)
                        } else {
                            TraversalStats(0, 0, 0L)
                        }
                        val bmEnd = bookmarks.size
                        val fEnd = folders.size

                        val sortedDirect = sortFoldersByLatest(subDirectFoldersRaw, folderMap)
                        val completed = placeholder.copy(
                            linksCount = subStats.links,
                            totalItems = subStats.items,
                            directSubfolders = sortedDirect,
                            bookmarkStartIdx = bmStart,
                            bookmarkEndIdx = bmEnd,
                            folderStartIdx = fStart,
                            folderEndIdx = fEnd,
                            lastIconAdded = subStats.latestAddedMs
                        )
                        folders[selfFolderIndex] = completed
                        folderMap[n.id] = completed

                        linksHere += subStats.links
                        itemsHere += subStats.items + 1
                        if (subStats.latestAddedMs > latestHere) latestHere = subStats.latestAddedMs
                    } else {
                        pos++
                        val decodedTitle = NetscapeBookmarkParser.unescapeHtml(n.title)
                        val effectiveTs = if (n.dateAdded > 0L) n.dateAdded else (datesMap[n.url] ?: 0L)
                        val effectiveMs = normalizeMs(effectiveTs)
                        val dateStr = SafeDateFormatter.format(effectiveTs)
                        val folderPath = pathParts.joinToString(" / ")

                        val itemNormTags = mutableListOf<String>()
                        tagRegex.findAll(decodedTitle).forEach { m ->
                            val rawTag = m.value
                            tags.add(rawTag)
                            itemNormTags.add(TextNormalizer.fold(rawTag.removePrefix("#")))
                        }
                        if (n.rawTags.isNotBlank()) {
                            n.rawTags.split(",").forEach { raw ->
                                val clean = raw.trim()
                                if (clean.isNotBlank()) {
                                    val withHash = if (clean.startsWith("#")) clean else "#$clean"
                                    tags.add(withHash)
                                    itemNormTags.add(TextNormalizer.fold(clean.removePrefix("#")))
                                }
                            }
                        }

                        val normCompare = SqliteIndexManager.normalizeUrlForCompare(n.url)
                        if (normCompare.isNotEmpty()) {
                            urlCounts[normCompare] = (urlCounts[normCompare] ?: 0) + 1
                        }

                        val normTitle = TextNormalizer.fold(decodedTitle)
                        val normUrl = n.url.lowercase(Locale.ROOT)
                        val normFolderPath = TextNormalizer.fold(folderPath)
                        val normDesc = TextNormalizer.fold(n.description)
                        val normDomain = IndexedBookmark.extractNormDomain(n.url)

                        val searchBlob = TextNormalizer.fold(
                            buildString {
                                append(decodedTitle)
                                if (decodedTitle != n.title) {
                                    append('\n')
                                    append(n.title)
                                }
                                append('\n')
                                append(n.url)
                                if (n.rawTags.isNotBlank()) {
                                    append('\n')
                                    append(n.rawTags)
                                }
                                if (folderPath.isNotBlank()) {
                                    append('\n')
                                    append(folderPath)
                                }
                                if (n.description.isNotBlank()) {
                                    append('\n')
                                    append(n.description)
                                }
                                if (dateStr.isNotEmpty()) {
                                    append('\n')
                                    append(dateStr)
                                }
                            }
                        )

                        val wordsSource = buildString {
                            append(normTitle)
                            if (itemNormTags.isNotEmpty()) {
                                append(' ')
                                append(itemNormTags.joinToString(" "))
                            }
                            if (normDomain.isNotEmpty()) {
                                append(' ')
                                append(normDomain)
                            }
                            if (normFolderPath.isNotEmpty()) {
                                append(' ')
                                append(normFolderPath)
                            }
                        }

                        val indexed = IndexedBookmark(
                            item = n,
                            globalPos = pos,
                            decodedTitle = decodedTitle,
                            effectiveDate = effectiveTs,
                            dateFormatted = dateStr,
                            searchBlob = searchBlob,
                            normTitle = normTitle,
                            normUrl = normUrl,
                            normUrlCompare = normCompare,
                            normDomain = normDomain,
                            normTagsList = itemNormTags,
                            folderPath = folderPath,
                            normFolderPath = normFolderPath,
                            normDesc = normDesc,
                            words = TextNormalizer.extractWords(wordsSource, 40)
                        )
                        bookmarks.add(indexed)
                        bookmarkMap[n.id] = indexed
                        if (depth == 0) rootDirectB.add(indexed)

                        if (n.title.contains("::")) {
                            groupNames.add(decodedTitle.substringBefore("::").trim())
                        }

                        linksHere++
                        itemsHere++
                        if (effectiveMs > latestHere) latestHere = effectiveMs
                    }
                }
                return TraversalStats(linksHere, itemsHere, latestHere)
            }

            traverse(tree, 0, null, emptyList())

            // Second quick pass only marks duplicates when any URL appears > 1 time
            if (urlCounts.any { it.value > 1 }) {
                for (idx in bookmarks.indices) {
                    val b = bookmarks[idx]
                    if (b.normUrlCompare.isNotEmpty() && (urlCounts[b.normUrlCompare] ?: 0) > 1) {
                        val updated = b.copy(isDuplicate = true)
                        bookmarks[idx] = updated
                        bookmarkMap[updated.item.id] = updated
                    }
                }
                for (idx in rootDirectB.indices) {
                    val b = rootDirectB[idx]
                    bookmarkMap[b.item.id]?.let { rootDirectB[idx] = it }
                }
            }

            val rootSubsSorted = sortFoldersByLatest(rootSubsRaw, folderMap)
            foldersWithPath.sortWith { a, b -> TitleCollator.compare(a.fullPath, b.fullPath) }
            val sortedTags = tags.sortedWith { a, b -> TitleCollator.compare(a, b) }

            return BookmarkTreeIndex(
                allBookmarks = bookmarks,
                bookmarkById = bookmarkMap,
                allFolders = folders,
                folderById = folderMap,
                allFoldersFlat = foldersFlat,
                allFoldersWithPath = foldersWithPath,
                allUniqueTags = sortedTags,
                groupsCount = groupNames.size,
                rootSubfolders = rootSubsSorted,
                rootDirectBookmarks = rootDirectB
            )
        }
    }
}
