package com.example.data

import com.example.data.db.IndexedEntryEntity
import com.example.data.db.ReadLaterEntity
import com.example.data.db.SyncFileStateEntity
import com.example.data.db.UrlMetadataEntity
import com.example.data.db.WdLinksDao
import com.example.model.BookmarkItem
import com.example.model.ReadLaterItem
import com.example.network.MetadataFetcher
import com.example.network.UrlMetadata
import com.example.parser.NetscapeBookmarkParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SqliteIndexManager(private val dao: WdLinksDao) {

    data class IncrementalSyncResult(
        val totalItems: Int,
        val updatedItems: Int,
        val skippedItems: Int,
        val deletedItems: Int
    )

    companion object {
        private const val CHUNK_SIZE = 120
        private val TRACKING_PARAM_REGEX = Regex(
            "^(utm_[a-z_]*|fbclid|gclid|gclsrc|msclkid|_ga|_gl|mc_cid|mc_eid|igshid|yclid|dclid|wbraid|gbraid|vero_id|vero_conv|si)$",
            RegexOption.IGNORE_CASE
        )

        fun normalizeUrlForCompare(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return try {
                val uri = java.net.URI(trimmed)
                val host = (uri.host ?: "").lowercase(Locale.ROOT).removePrefix("www.")
                if (host.isEmpty()) {
                    return trimmed.lowercase(Locale.ROOT)
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .removePrefix("www.")
                        .substringBefore('#')
                        .trimEnd('/')
                }
                var path = uri.rawPath ?: ""
                if (path.length > 1 && path.endsWith("/")) {
                    path = path.substring(0, path.length - 1)
                } else if (path == "/") {
                    path = ""
                }
                val rawQuery = uri.rawQuery
                val sortedQuery = if (!rawQuery.isNullOrBlank()) {
                    rawQuery.split('&')
                        .mapNotNull { pair ->
                            if (pair.isEmpty()) return@mapNotNull null
                            val eq = pair.indexOf('=')
                            val k = if (eq >= 0) pair.substring(0, eq) else pair
                            val v = if (eq >= 0) pair.substring(eq + 1) else ""
                            val decodedKey = try {
                                java.net.URLDecoder.decode(k, "UTF-8")
                            } catch (_: Exception) { k }
                            if (TRACKING_PARAM_REGEX.matches(decodedKey)) null
                            else decodedKey.lowercase(Locale.ROOT) to "$decodedKey=$v"
                        }
                        .sortedBy { it.first }
                        .joinToString("&") { it.second }
                } else {
                    ""
                }
                buildString {
                    append(host)
                    append(path)
                    if (sortedQuery.isNotEmpty()) {
                        append('?')
                        append(sortedQuery)
                    }
                }
            } catch (_: Exception) {
                var stripped = trimmed.lowercase(Locale.ROOT)
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .substringBefore('#')
                val qIdx = stripped.indexOf('?')
                if (qIdx >= 0) {
                    val base = stripped.substring(0, qIdx).trimEnd('/')
                    val query = stripped.substring(qIdx + 1)
                    val kept = query.split('&')
                        .filter { it.isNotEmpty() }
                        .mapNotNull { pair ->
                            val k = pair.substringBefore('=')
                            if (TRACKING_PARAM_REGEX.matches(k)) null else pair
                        }
                        .sortedBy { it.substringBefore('=') }
                    stripped = if (kept.isNotEmpty()) "$base?${kept.joinToString("&")}" else base
                } else {
                    stripped = stripped.trimEnd('/')
                }
                stripped
            }
        }

        fun toIsoUtc(ms: Long): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return fmt.format(Date(ms))
        }

        fun parseIsoToMs(iso: String?): Long {
            if (iso.isNullOrBlank()) return System.currentTimeMillis()
            val trimmed = iso.trim()
            trimmed.toLongOrNull()?.let { num ->
                return if (num < 10000000000L) num * 1000L else num
            }
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
            )
            for (p in patterns) {
                try {
                    val fmt = SimpleDateFormat(p, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    fmt.parse(trimmed)?.time?.let { return it }
                } catch (_: Exception) {}
            }
            return System.currentTimeMillis()
        }
    }

    suspend fun loadTreeFromSqlite(activeFile: String): List<BookmarkItem> = withContext(Dispatchers.IO) {
        val rows = dao.getEntriesByFile(activeFile)
        if (rows.isEmpty()) return@withContext emptyList()

        val itemMap = LinkedHashMap<String, BookmarkItem>(rows.size)
        val roots = mutableListOf<BookmarkItem>()

        for (r in rows) {
            itemMap[r.id] = BookmarkItem(
                id = r.id,
                title = r.title,
                url = r.url,
                rawTags = r.rawTags,
                dateAdded = r.dateAdded,
                icon = r.icon,
                iconUri = r.iconUri,
                articleImage = r.articleImage,
                isFolder = r.isFolder,
                parentId = r.parentId,
                description = r.description,
                lastModified = r.lastModified,
                signature = r.contentSignature
            )
        }

        for (r in rows) {
            val item = itemMap[r.id] ?: continue
            val parent = r.parentId?.let { itemMap[it] }
            if (parent != null && parent.isFolder && parent.id != item.id) {
                parent.children.add(item)
            } else {
                roots.add(item)
            }
        }
        roots
    }

    suspend fun preloadMetadataInto(fetcher: MetadataFetcher) = withContext(Dispatchers.IO) {
        val all = dao.getAllMetadata()
        if (all.isNotEmpty()) {
            fetcher.preloadCache(
                all.associate {
                    it.url to UrlMetadata(
                        title = it.title,
                        favicon = it.favicon,
                        articleImage = it.articleImage,
                        description = it.description
                    )
                }
            )
        }
    }

    suspend fun saveUrlMetadata(url: String, meta: UrlMetadata) = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext
        dao.upsertMetadata(
            UrlMetadataEntity(
                url = url,
                title = meta.title,
                favicon = meta.favicon,
                articleImage = meta.articleImage,
                description = meta.description,
                fetchedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun syncTreeIncremental(
        activeFile: String,
        tree: List<BookmarkItem>,
        fallbackDatesMap: Map<String, Long> = emptyMap(),
        fileSignature: String = "",
        etag: String = "",
        lastModifiedHeader: String = "",
        emitProgressiveTree: Boolean = false,
        onProgress: suspend (processed: Int, total: Int, skipped: Int, updated: Int, partialTree: List<BookmarkItem>?) -> Unit = { _, _, _, _, _ -> }
    ): IncrementalSyncResult = withContext(Dispatchers.IO) {
        val existingSnapshots = dao.getSignatureSnapshots(activeFile).associateBy { it.id }
        val metaByUrl = dao.getAllMetadata().associateBy { it.url }
        val now = System.currentTimeMillis()

        val entities = ArrayList<IndexedEntryEntity>(512)
        val presentIds = HashSet<String>(512)
        var orderIdx = 0
        var globalPos = 0

        fun walk(nodes: List<BookmarkItem>, depth: Int, folderPathParts: List<String>, parentId: String?) {
            for (item in nodes) {
                item.parentId = parentId
                val folderPath = folderPathParts.joinToString(" / ")

                if (!item.isFolder) {
                    globalPos++
                    val snap = existingSnapshots[item.id]
                    val cachedMeta = if (item.url.isNotBlank()) metaByUrl[item.url] else null

                    // Preserve true addition date:
                    // 1) Explicit ADD_DATE parsed (> 0)
                    // 2) Previously preserved SQLite dateAdded (> 0)
                    // 3) Historical date cache if first import without ADD_DATE
                    // 4) Assign `now` once for genuinely new links missing ADD_DATE
                    if (item.dateAdded <= 0L) {
                        item.dateAdded = when {
                            snap != null && snap.dateAdded > 0L -> snap.dateAdded
                            (fallbackDatesMap[item.url] ?: 0L) > 0L -> fallbackDatesMap[item.url]!!
                            else -> now
                        }
                    }

                    // Enrich blank visual metadata from SQLite cache
                    if (item.icon.isBlank() && cachedMeta?.favicon?.isNotBlank() == true) {
                        item.icon = cachedMeta.favicon
                    } else if (item.icon.isBlank() && snap?.icon?.isNotBlank() == true) {
                        item.icon = snap.icon
                    }
                    if (item.iconUri.isBlank() && snap?.iconUri?.isNotBlank() == true) {
                        item.iconUri = snap.iconUri
                    }
                    if (item.articleImage.isBlank() && cachedMeta?.articleImage?.isNotBlank() == true) {
                        item.articleImage = cachedMeta.articleImage
                    } else if (item.articleImage.isBlank() && snap?.articleImage?.isNotBlank() == true) {
                        item.articleImage = snap.articleImage
                    }
                    if (item.description.isBlank() && cachedMeta?.description?.isNotBlank() == true) {
                        item.description = cachedMeta.description
                    } else if (item.description.isBlank() && snap?.description?.isNotBlank() == true) {
                        item.description = snap.description
                    }
                }

                val sig = NetscapeBookmarkParser.computeItemSignature(item, folderPath, orderIdx)
                item.signature = sig
                val decodedTitle = NetscapeBookmarkParser.unescapeHtml(item.title)

                entities.add(
                    IndexedEntryEntity(
                        rowKey = "$activeFile::${item.id}",
                        id = item.id,
                        activeFile = activeFile,
                        isFolder = item.isFolder,
                        parentId = parentId,
                        title = item.title,
                        decodedTitle = decodedTitle,
                        url = item.url,
                        normalizedUrl = if (item.isFolder) "" else normalizeUrlForCompare(item.url),
                        rawTags = item.rawTags,
                        dateAdded = item.dateAdded,
                        lastModified = item.lastModified,
                        icon = item.icon,
                        iconUri = item.iconUri,
                        articleImage = item.articleImage,
                        description = item.description,
                        folderPath = folderPath,
                        depth = depth,
                        orderIndex = orderIdx,
                        globalPos = if (item.isFolder) 0 else globalPos,
                        contentSignature = sig,
                        updatedAt = now
                    )
                )
                presentIds.add(item.id)
                orderIdx++

                if (item.isFolder && item.children.isNotEmpty()) {
                    walk(item.children, depth + 1, folderPathParts + decodedTitle, item.id)
                }
            }
        }

        walk(tree, 0, emptyList(), null)

        val toUpsert = ArrayList<IndexedEntryEntity>(entities.size)
        var skipped = 0
        for (entity in entities) {
            val prev = existingSnapshots[entity.id]
            if (prev != null && prev.contentSignature == entity.contentSignature) {
                skipped++
            } else {
                toUpsert.add(entity)
            }
        }

        val idsToDelete = existingSnapshots.keys.filter { !presentIds.contains(it) }
        val total = entities.size

        if (toUpsert.isEmpty() && idsToDelete.isEmpty()) {
            onProgress(total, total, skipped, 0, null)
        } else {
            // Apply deletions first, then chunked upserts with real-time progress updates
            var processed = skipped
            var updated = 0
            val totalBatches = ((toUpsert.size + CHUNK_SIZE - 1) / CHUNK_SIZE).coerceAtLeast(1)

            if (toUpsert.isEmpty()) {
                dao.applyIncrementalBatch(activeFile, emptyList(), idsToDelete)
                onProgress(total, total, skipped, 0, if (emitProgressiveTree) loadTreeFromSqlite(activeFile) else null)
            } else {
                toUpsert.chunked(CHUNK_SIZE).forEachIndexed { batchIdx, chunk ->
                    val dels = if (batchIdx == 0) idsToDelete else emptyList()
                    dao.applyIncrementalBatch(activeFile, chunk, dels)
                    updated += chunk.size
                    processed = (skipped + updated).coerceAtMost(total)

                    val emitPartial = emitProgressiveTree &&
                        batchIdx < totalBatches - 1 &&
                        (batchIdx % 2 == 0 || updated == chunk.size)
                    val partialTree = if (emitPartial) loadTreeFromSqlite(activeFile) else null
                    onProgress(processed, total, skipped, updated, partialTree)
                }
            }
        }

        val prevState = dao.getFileState(activeFile)
        dao.upsertFileState(
            SyncFileStateEntity(
                fileName = activeFile,
                etag = etag.ifBlank { prevState?.etag.orEmpty() },
                lastModifiedHeader = lastModifiedHeader.ifBlank { prevState?.lastModifiedHeader.orEmpty() },
                fileSignature = fileSignature.ifBlank { prevState?.fileSignature.orEmpty() },
                lastSyncTime = now,
                totalItems = total
            )
        )

        IncrementalSyncResult(
            totalItems = total,
            updatedItems = toUpsert.size,
            skippedItems = skipped,
            deletedItems = idsToDelete.size
        )
    }

    suspend fun getFileState(activeFile: String): SyncFileStateEntity? = withContext(Dispatchers.IO) {
        dao.getFileState(activeFile)
    }

    suspend fun updateFileStateTimestamps(
        activeFile: String,
        etag: String? = null,
        lastModifiedHeader: String? = null,
        fileSignature: String? = null,
        totalItems: Int? = null
    ) = withContext(Dispatchers.IO) {
        val prev = dao.getFileState(activeFile)
        dao.upsertFileState(
            SyncFileStateEntity(
                fileName = activeFile,
                etag = etag ?: prev?.etag.orEmpty(),
                lastModifiedHeader = lastModifiedHeader ?: prev?.lastModifiedHeader.orEmpty(),
                fileSignature = fileSignature ?: prev?.fileSignature.orEmpty(),
                lastSyncTime = System.currentTimeMillis(),
                totalItems = totalItems ?: prev?.totalItems ?: dao.countEntriesForFile(activeFile)
            )
        )
    }

    /**
     * Queries the persistent SQLite FTS4 + LIKE index to narrow down matching entry IDs quickly.
     */
    suspend fun searchEntryIds(activeFile: String, rawQuery: String): Set<String> = withContext(Dispatchers.IO) {
        val cleanTerms = rawQuery.trim()
            .split(Regex("\\s+"))
            .map { it.trim().removePrefix("-") }
            .filter {
                it.isNotEmpty() &&
                    !it.equals("OR", ignoreCase = true) &&
                    !it.contains(':') &&
                    !it.startsWith("\"")
            }
        if (cleanTerms.isEmpty()) return@withContext emptySet()

        val resultIds = HashSet<String>()
        val alphaNumTerms = cleanTerms.map { term ->
            term.replace(Regex("[^\\p{L}\\p{N}_]"), "")
        }.filter { it.length >= 2 }

        if (alphaNumTerms.isNotEmpty()) {
            try {
                val ftsQuery = alphaNumTerms.joinToString(" ") { "$it*" }
                resultIds.addAll(dao.searchEntryIdsFts(activeFile, ftsQuery))
            } catch (_: Exception) {
                // FTS syntax fallback handled by LIKE below
            }
        }

        // Also match exact substrings (e.g. domains, symbols, single-char prefixes)
        val longestTerm = cleanTerms.maxByOrNull { it.length }?.lowercase().orEmpty()
        if (longestTerm.isNotBlank()) {
            try {
                resultIds.addAll(dao.searchEntryIdsLike(activeFile, longestTerm))
            } catch (_: Exception) {}
        }
        resultIds
    }

    fun observeReadLater(): Flow<List<ReadLaterItem>> {
        return dao.observeReadLater().map { entities ->
            entities.map {
                ReadLaterItem(
                    url = it.url,
                    title = it.title,
                    addedIso = it.addedAtIso,
                    addedMs = it.addedAtMs
                )
            }
        }
    }

    suspend fun getAllReadLater(): List<ReadLaterItem> = withContext(Dispatchers.IO) {
        dao.getAllReadLater().map {
            ReadLaterItem(
                url = it.url,
                title = it.title,
                addedIso = it.addedAtIso,
                addedMs = it.addedAtMs
            )
        }
    }

    suspend fun toggleReadLater(url: String, title: String?): Boolean = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return@withContext false
        val existing = dao.getAllReadLater().any { it.url == cleanUrl }
        if (existing) {
            dao.deleteReadLater(cleanUrl)
            false
        } else {
            val now = System.currentTimeMillis()
            dao.upsertReadLater(
                ReadLaterEntity(
                    url = cleanUrl,
                    title = title?.trim()?.takeIf { it.isNotBlank() } ?: cleanUrl,
                    addedAtIso = toIsoUtc(now),
                    addedAtMs = now,
                    dirty = true
                )
            )
            true
        }
    }

    suspend fun removeReadLater(url: String) = withContext(Dispatchers.IO) {
        dao.deleteReadLater(url.trim())
    }

    suspend fun parseAndMergeRemoteReadLater(rawJson: String) = withContext(Dispatchers.IO) {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return@withContext
        try {
            val arr = JSONArray(trimmed)
            val parsed = ArrayList<ReadLaterEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url", "").trim()
                if (url.isBlank()) continue
                val title = obj.optString("title", "").trim().ifBlank { url }
                val addedRaw = obj.optString("added", "")
                val addedMs = parseIsoToMs(addedRaw)
                val addedIso = if (addedRaw.isNotBlank()) addedRaw else toIsoUtc(addedMs)
                parsed.add(
                    ReadLaterEntity(
                        url = url,
                        title = title,
                        addedAtIso = addedIso,
                        addedAtMs = addedMs,
                        dirty = false
                    )
                )
            }
            dao.replaceAllReadLater(parsed)
        } catch (_: Exception) {}
    }

    suspend fun serializeReadLaterJson(): String = withContext(Dispatchers.IO) {
        val items = dao.getAllReadLater()
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("url", item.url)
            obj.put("title", item.title)
            obj.put("added", item.addedAtIso.ifBlank { toIsoUtc(item.addedAtMs) })
            arr.put(obj)
        }
        arr.toString(2)
    }
}
