package com.example

import com.example.data.SqliteIndexManager
import com.example.data.db.EntrySignatureTuple
import com.example.data.db.IndexedEntryEntity
import com.example.data.db.ReadLaterEntity
import com.example.data.db.SyncFileStateEntity
import com.example.data.db.UrlMetadataEntity
import com.example.data.db.WdLinksDao
import com.example.model.BookmarkItem
import com.example.model.ClicksData
import com.example.model.ReadLaterItem
import com.example.network.MetadataFetcher
import com.example.network.UrlMetadata
import com.example.model.WebDavConfig
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.BookmarkDisplayFilter
import com.example.ui.BookmarkTreeIndex
import com.example.ui.DisplayItem
import com.example.ui.FilterViewMode
import com.example.ui.HighlightTerm
import com.example.ui.SearchHighlightHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryWdLinksDao : WdLinksDao {
    private val entries = LinkedHashMap<String, IndexedEntryEntity>()
    private val fileStates = LinkedHashMap<String, SyncFileStateEntity>()
    private val metadata = LinkedHashMap<String, UrlMetadataEntity>()
    private val readLater = LinkedHashMap<String, ReadLaterEntity>()
    private val readLaterFlow = MutableStateFlow<List<ReadLaterEntity>>(emptyList())

    private fun refreshReadLaterFlow() {
        readLaterFlow.value = readLater.values.sortedByDescending { it.addedAtMs }
    }

    override suspend fun getEntriesByFile(activeFile: String): List<IndexedEntryEntity> =
        entries.values.filter { it.activeFile == activeFile }.sortedBy { it.orderIndex }

    override suspend fun getSignatureSnapshots(activeFile: String): List<EntrySignatureTuple> =
        entries.values.filter { it.activeFile == activeFile }.map {
            EntrySignatureTuple(
                id = it.id,
                contentSignature = it.contentSignature,
                dateAdded = it.dateAdded,
                icon = it.icon,
                iconUri = it.iconUri,
                articleImage = it.articleImage,
                description = it.description
            )
        }

    override suspend fun countEntriesForFile(activeFile: String): Int =
        entries.values.count { it.activeFile == activeFile }

    override suspend fun searchEntryIdsFts(activeFile: String, ftsQuery: String): List<String> {
        val terms = ftsQuery.split(Regex("\\s+")).map { it.removeSuffix("*").lowercase() }.filter { it.isNotEmpty() }
        return entries.values.filter { e ->
            e.activeFile == activeFile && terms.all { t ->
                e.decodedTitle.lowercase().contains(t) ||
                    e.url.lowercase().contains(t) ||
                    e.rawTags.lowercase().contains(t) ||
                    e.folderPath.lowercase().contains(t) ||
                    e.description.lowercase().contains(t)
            }
        }.map { it.id }
    }

    override suspend fun searchEntryIdsLike(activeFile: String, lowerPattern: String): List<String> {
        return entries.values.filter { e ->
            e.activeFile == activeFile && (
                e.decodedTitle.lowercase().contains(lowerPattern) ||
                    e.url.lowercase().contains(lowerPattern) ||
                    e.rawTags.lowercase().contains(lowerPattern) ||
                    e.folderPath.lowercase().contains(lowerPattern) ||
                    e.description.lowercase().contains(lowerPattern)
                )
        }.map { it.id }
    }

    override suspend fun upsertEntries(entries: List<IndexedEntryEntity>) {
        entries.forEach { this.entries[it.rowKey] = it }
    }

    override suspend fun deleteEntriesByIdsChunk(activeFile: String, ids: List<String>) {
        val idSet = ids.toSet()
        entries.entries.removeIf { it.value.activeFile == activeFile && idSet.contains(it.value.id) }
    }

    override suspend fun deleteEntriesForFile(activeFile: String) {
        entries.entries.removeIf { it.value.activeFile == activeFile }
    }

    override suspend fun getFileState(fileName: String): SyncFileStateEntity? = fileStates[fileName]

    override suspend fun upsertFileState(state: SyncFileStateEntity) {
        fileStates[state.fileName] = state
    }

    override suspend fun getMetadata(url: String): UrlMetadataEntity? = metadata[url]

    override suspend fun getAllMetadata(): List<UrlMetadataEntity> = metadata.values.toList()

    override suspend fun upsertMetadata(meta: UrlMetadataEntity) {
        metadata[meta.url] = meta
    }

    override fun observeReadLater(): Flow<List<ReadLaterEntity>> = readLaterFlow.map { it.toList() }

    override suspend fun getAllReadLater(): List<ReadLaterEntity> =
        readLater.values.sortedByDescending { it.addedAtMs }

    override suspend fun upsertReadLater(item: ReadLaterEntity) {
        readLater[item.url] = item
        refreshReadLaterFlow()
    }

    override suspend fun upsertAllReadLater(items: List<ReadLaterEntity>) {
        items.forEach { readLater[it.url] = it }
        refreshReadLaterFlow()
    }

    override suspend fun deleteReadLater(url: String) {
        readLater.remove(url)
        refreshReadLaterFlow()
    }

    override suspend fun clearReadLater() {
        readLater.clear()
        refreshReadLaterFlow()
    }
}

class SqliteIndexAndFeaturesTest {

    private lateinit var dao: InMemoryWdLinksDao
    private lateinit var indexManager: SqliteIndexManager

    @Before
    fun setUp() {
        dao = InMemoryWdLinksDao()
        indexManager = SqliteIndexManager(dao)
    }

    @Test
    fun `incremental sqlite sync skips unchanged items updates changed items and indexes paths`() = runBlocking {
        val htmlV1 = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><H3 ADD_DATE="1700000000">Trabajo</H3>
                <DL><p>
                    <DT><A HREF="https://kotlinlang.org" ADD_DATE="1700000100" TAGS="kotlin,dev">Kotlin Docs</A>
                    <DT><A HREF="https://developer.android.com" ADD_DATE="1700000200" TAGS="android">Android Dev</A>
                </DL><p>
            </DL><p>
        """.trimIndent()

        val treeV1 = NetscapeBookmarkParser.parse(htmlV1)
        val res1 = indexManager.syncTreeIncremental(
            activeFile = "bookmarks.html",
            tree = treeV1,
            fileSignature = NetscapeBookmarkParser.computeSha256(htmlV1),
            emitProgressiveTree = false
        )
        assertEquals(3, res1.totalItems)
        assertEquals(3, res1.updatedItems)
        assertEquals(0, res1.skippedItems)

        // Second sync with identical content should skip all 3 entries
        val treeV1Again = NetscapeBookmarkParser.parse(htmlV1)
        val res2 = indexManager.syncTreeIncremental(
            activeFile = "bookmarks.html",
            tree = treeV1Again,
            fileSignature = NetscapeBookmarkParser.computeSha256(htmlV1),
            emitProgressiveTree = false
        )
        assertEquals(3, res2.totalItems)
        assertEquals(0, res2.updatedItems)
        assertEquals(3, res2.skippedItems)

        // Third sync changing one title should skip the other 2 unchanged entries
        val htmlV2 = htmlV1.replace("Android Dev", "Android Developers Updated")
        val treeV2 = NetscapeBookmarkParser.parse(htmlV2)
        val res3 = indexManager.syncTreeIncremental(
            activeFile = "bookmarks.html",
            tree = treeV2,
            fileSignature = NetscapeBookmarkParser.computeSha256(htmlV2),
            emitProgressiveTree = true
        )
        assertEquals(3, res3.totalItems)
        assertEquals(1, res3.updatedItems)
        assertEquals(2, res3.skippedItems)

        // SQLite reload & indexed search should return updated title & persisted folder path
        val reloaded = indexManager.loadTreeFromSqlite("bookmarks.html")
        assertEquals(1, reloaded.size)
        assertEquals(2, reloaded[0].children.size)
        val ftsMatches = indexManager.searchEntryIds("bookmarks.html", "Developers")
        assertTrue(ftsMatches.contains(treeV2[0].children[1].id))
    }

    @Test
    fun `missing ADD_DATE preserves historical indexed dateAdded instead of resetting on reparse`() = runBlocking {
        val htmlNoDate = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
                <DT><A HREF="https://example.org/article">Sin Fecha</A>
            </DL><p>
        """.trimIndent()

        val firstParsed = NetscapeBookmarkParser.parse(htmlNoDate)
        assertEquals(0L, firstParsed[0].dateAdded)

        val fixedFallbackDate = 1710000000000L
        indexManager.syncTreeIncremental(
            activeFile = "bookmarks.html",
            tree = firstParsed,
            fallbackDatesMap = mapOf("https://example.org/article" to fixedFallbackDate)
        )
        assertEquals(fixedFallbackDate, firstParsed[0].dateAdded)

        // Re-parse same HTML (ADD_DATE is still absent) and sync without fallback map
        val secondParsed = NetscapeBookmarkParser.parse(htmlNoDate)
        indexManager.syncTreeIncremental(
            activeFile = "bookmarks.html",
            tree = secondParsed
        )
        assertEquals(fixedFallbackDate, secondParsed[0].dateAdded)
    }

    @Test
    fun `read later sqlite persistence and metadata cache work without network`() = runBlocking {
        assertTrue(indexManager.toggleReadLater("https://example.com/one", "Article One"))
        assertTrue(indexManager.toggleReadLater("https://example.com/two", "Article Two"))
        val stored = indexManager.getAllReadLater()
        assertEquals(2, stored.size)
        assertTrue(stored.any { it.url == "https://example.com/one" && it.title == "Article One" })

        // Toggling existing URL removes it cleanly
        assertEquals(false, indexManager.toggleReadLater("https://example.com/one", "Article One"))
        val remaining = indexManager.getAllReadLater()
        assertEquals(1, remaining.size)
        assertEquals("https://example.com/two", remaining[0].url)

        indexManager.removeReadLater("https://example.com/two")
        assertEquals(0, indexManager.getAllReadLater().size)

        // Persistent metadata cache + preloading into MetadataFetcher
        indexManager.saveUrlMetadata(
            "https://example.com/hero",
            UrlMetadata(
                title = "Hero Title",
                favicon = "https://example.com/fav.ico",
                articleImage = "https://example.com/hero.jpg",
                description = "Cached summary"
            )
        )
        val fetcher = MetadataFetcher(configProvider = { WebDavConfig() })
        indexManager.preloadMetadataInto(fetcher)
        val cached = fetcher.fetchMetadata("https://example.com/hero")
        assertEquals("Hero Title", cached.title)
        assertEquals("Cached summary", cached.description)
    }

    @Test
    fun `true dateAdded drives recent and oldest sort independent of click timestamps`() {
        val olderAddedButRecentlyClicked = BookmarkItem(
            id = "b1",
            title = "Older Link",
            url = "https://older.example.com",
            dateAdded = 1700000000000L
        )
        val newerAddedNeverClicked = BookmarkItem(
            id = "b2",
            title = "Newer Link",
            url = "https://newer.example.com",
            dateAdded = 1720000000000L
        )
        val clickDates = mapOf(
            "https://older.example.com" to 1790000000000L
        )

        val recentDisplay = BookmarkDisplayFilter.buildDisplayItems(
            tree = listOf(olderAddedButRecentlyClicked, newerAddedNeverClicked),
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.ALL_LINKS,
            sortMode = "recent",
            datesMap = clickDates,
            sortDirection = 1
        ).first.filterIsInstance<DisplayItem.Bookmark>()

        assertEquals(listOf("b2", "b1"), recentDisplay.map { it.item.id })

        // Reversing sortDirection flips order
        val reversedDisplay = BookmarkDisplayFilter.buildDisplayItems(
            tree = listOf(olderAddedButRecentlyClicked, newerAddedNeverClicked),
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.ALL_LINKS,
            sortMode = "recent",
            datesMap = clickDates,
            sortDirection = -1
        ).first.filterIsInstance<DisplayItem.Bookmark>()

        assertEquals(listOf("b1", "b2"), reversedDisplay.map { it.item.id })
    }

    @Test
    fun `spa search operators negation phrase quotes and relevance sort work accurately`() {
        val folderDev = BookmarkItem(
            id = "f_dev",
            title = "Desarrollo Movil",
            isFolder = true
        )
        val subFolder = BookmarkItem(
            id = "f_kotlin",
            title = "Kotlin",
            isFolder = true,
            parentId = "f_dev"
        )
        val bKotlin = BookmarkItem(
            id = "b1",
            title = "Kotlin Coroutines Guide",
            url = "https://kotlinlang.org/coroutines",
            rawTags = "kotlin,async",
            articleImage = "https://kotlinlang.org/hero.png",
            parentId = "f_kotlin",
            dateAdded = 1710000000000L
        )
        val bJava = BookmarkItem(
            id = "b2",
            title = "Legacy Java Reference",
            url = "https://docs.oracle.com/javase",
            rawTags = "java",
            parentId = "f_dev",
            dateAdded = 1705000000000L
        )
        val bDuplicate = BookmarkItem(
            id = "b3",
            title = "Kotlin Mirror",
            url = "http://www.kotlinlang.org/coroutines/",
            rawTags = "kotlin",
            dateAdded = 1708000000000L
        )
        subFolder.children.add(bKotlin)
        folderDev.children.addAll(listOf(subFolder, bJava))

        val tree = listOf(folderDev, bDuplicate)
        val index = BookmarkTreeIndex.build(tree)

        // Breadcrumb chain test
        val chain = index.getBreadcrumbChain("f_kotlin")
        assertEquals(listOf("f_dev" to "Desarrollo Movil", "f_kotlin" to "Kotlin"), chain)

        // Operator folder:"Desarrollo Movil" + rating filter + exclusion
        val ratings = mapOf(bKotlin.url to 5, bJava.url to 2)
        val clicks = mapOf(bKotlin.url to 10, bJava.url to 1)

        val highRatedInDev = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "folder:\"Desarrollo Movil\" rating:>=4 -java",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "relevance",
            ratingsMap = ratings,
            clicksMap = clicks
        ).first.filterIsInstance<DisplayItem.Bookmark>()

        assertEquals(listOf("b1"), highRatedInDev.map { it.item.id })

        // is:duplicate matches URLs differing only by http/https/www/trailing slash
        val dups = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "is:duplicate",
            viewMode = FilterViewMode.NORMAL
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(setOf("b1", "b3"), dups.map { it.item.id }.toSet())

        // has:image matches only items with articleImage
        val withImg = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "has:image",
            viewMode = FilterViewMode.NORMAL
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(listOf("b1"), withImg.map { it.item.id })

        // tag: and clicks:> operator with OR
        val orQuery = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "clicks:>5 OR tag:java",
            viewMode = FilterViewMode.NORMAL,
            clicksMap = clicks
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(setOf("b1", "b2"), orQuery.map { it.item.id }.toSet())
    }

    @Test
    fun `sync file state stores etag lastModified and signature for incremental skip`() = runBlocking {
        indexManager.updateFileStateTimestamps(
            activeFile = "work.html",
            etag = "\"etag-123\"",
            lastModifiedHeader = "Wed, 16 Dec 2026 10:00:00 GMT",
            fileSignature = "sha256-abc",
            totalItems = 42
        )
        val state = indexManager.getFileState("work.html")
        assertEquals("\"etag-123\"", state?.etag)
        assertEquals("Wed, 16 Dec 2026 10:00:00 GMT", state?.lastModifiedHeader)
        assertEquals("sha256-abc", state?.fileSignature)
        assertEquals(42, state?.totalItems)
    }

    @Test
    fun `normalizeUrlForCompare strips tracking params fragments and sorts query params`() {
        val a = "https://www.example.com/post/?utm_source=x&b=2&fbclid=123&a=1&si=abc&_ga=xyz#top"
        val b = "http://example.com/post?a=1&b=2&gclid=999&utm_campaign=fall"
        assertEquals("example.com/post?a=1&b=2", SqliteIndexManager.normalizeUrlForCompare(a))
        assertEquals(
            SqliteIndexManager.normalizeUrlForCompare(a),
            SqliteIndexManager.normalizeUrlForCompare(b)
        )
    }

    @Test
    fun `folder chips sort descending by latest bookmark added in subtree`() {
        val fOld = BookmarkItem(id = "f_old", title = "Old Folder", isFolder = true)
        fOld.children.add(BookmarkItem(id = "b_old", title = "Old", url = "https://old.example", dateAdded = 1700000000000L))

        val fNew = BookmarkItem(id = "f_new", title = "New Folder", isFolder = true)
        val fNested = BookmarkItem(id = "f_nested", title = "Nested", isFolder = true, parentId = "f_new")
        fNested.children.add(BookmarkItem(id = "b_new", title = "New", url = "https://new.example", dateAdded = 1750000000000L))
        fNew.children.add(fNested)

        val fEmpty = BookmarkItem(id = "f_empty", title = "Empty Folder", isFolder = true)

        val index = BookmarkTreeIndex.build(listOf(fOld, fNew, fEmpty))
        assertEquals(listOf("f_new", "f_old", "f_empty"), index.rootSubfolders.map { it.id })
        assertEquals(1750000000000L, index.folderById["f_new"]?.lastIconAdded)
        assertEquals(0L, index.folderById["f_empty"]?.lastIconAdded)
    }

    @Test
    fun `fuzzy search subsequence and damerau levenshtein plus relevance default on file mode`() {
        val bExact = BookmarkItem(
            id = "b1",
            title = "Kotlin Coroutines Guide",
            url = "https://example.org/k",
            dateAdded = 1710000000000L
        )
        val bUrlOnly = BookmarkItem(
            id = "b2",
            title = "Random Notes",
            url = "https://docs.example.org/kotlin-tips",
            dateAdded = 1710000000000L
        )
        val index = BookmarkTreeIndex.build(listOf(bUrlOnly, bExact))

        // Relevance default when sortMode = "file" ranks title prefix match ahead of URL-only match
        val ordered = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "kotlin",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "file"
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(listOf("b1", "b2"), ordered.map { it.item.id })

        // Transposition typo ("kotiln") matches via Damerau-Levenshtein distance 1
        assertTrue(BookmarkDisplayFilter.damerauLevenshtein1("kotiln", "kotlin"))
        val typoRes = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "kotiln",
            viewMode = FilterViewMode.NORMAL
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertTrue(typoRes.any { it.item.id == "b1" })

        // Subsequence ("kcrg") matches "Kotlin Coroutines Guide"
        val subseqRes = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "kcrg",
            viewMode = FilterViewMode.NORMAL
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(listOf("b1"), subseqRes.map { it.item.id })
    }

    @Test
    fun `has image matches image extensions and highlight ranges preserve accents`() {
        val bExt = BookmarkItem(id = "img1", title = "Foto", url = "https://cdn.example.com/pic.webp?w=800")
        val bNoImg = BookmarkItem(id = "txt1", title = "Texto", url = "https://example.com/page")
        val index = BookmarkTreeIndex.build(listOf(bExt, bNoImg))

        val res = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "has:image",
            viewMode = FilterViewMode.NORMAL
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(listOf("img1"), res.map { it.item.id })

        val ranges = SearchHighlightHelper.computeHighlightRanges(
            "Programación en Kotlin",
            listOf(HighlightTerm("programacion", fuzzy = false))
        )
        assertEquals(listOf(0..11), ranges)
    }

    @Test
    fun `review collection finds duplicates unused links and empty folders`() {
        val nowMs = 1_800_000_000_000L
        val oldMs = nowMs - 200L * 86_400_000L
        val recentMs = nowMs - 10L * 86_400_000L

        val fEmpty = BookmarkItem(id = "fe", title = "Vacia", isFolder = true)
        val bDup1 = BookmarkItem(id = "d1", title = "One", url = "https://site.com/p?utm_source=a", dateAdded = oldMs)
        val bDup2 = BookmarkItem(id = "d2", title = "Two", url = "http://www.site.com/p/", dateAdded = recentMs)
        val bUsed = BookmarkItem(id = "u1", title = "Used", url = "https://used.com", dateAdded = oldMs)

        val index = BookmarkTreeIndex.build(listOf(fEmpty, bDup1, bDup2, bUsed))
        val clicks = ClicksData(
            clickLog = mutableMapOf("https://used.com" to mutableListOf(recentMs)),
            favorites = mutableSetOf("https://site.com/p?utm_source=a", "https://used.com")
        )
        val oldRl = ReadLaterItem(
            url = "https://stale.example/read",
            title = "Old Read Later",
            addedIso = "2026-09-09T00:00:00Z",
            addedMs = nowMs - 100L * 86_400_000L
        )
        val freshRl = ReadLaterItem(
            url = "https://fresh.example/read",
            title = "Fresh Read Later",
            addedIso = "2026-12-08T00:00:00Z",
            addedMs = nowMs - 10L * 86_400_000L
        )

        val review = BookmarkDisplayFilter.buildReviewCollectionData(
            index = index,
            clicks = clicks,
            readLaterItems = listOf(oldRl, freshRl),
            nowMs = nowMs
        )
        assertEquals(2, review.duplicateTotalCount)
        assertEquals(1, review.duplicateGroups.size)
        // Only bDup1 is unused > 180d (bUsed was clicked recently, bDup2 was added recently)
        assertEquals(listOf("d1"), review.unusedBookmarks.map { it.item.id })
        assertEquals(listOf("fe"), review.emptyFolders.map { it.folder.id })
        assertEquals(listOf("d1"), review.staleFavorites.map { it.item.id })
        assertEquals(listOf("https://stale.example/read"), review.staleReadLater.map { it.url })

        // Autocomplete no longer suggests operator prefixes (tag:, folder:, domain:, etc.)
        val emptySuggestions = BookmarkDisplayFilter.buildSearchSuggestions("", index, listOf("kotlin"))
        assertTrue(emptySuggestions.none { it.section == "OPERADORES" })
        assertEquals(listOf("kotlin"), emptySuggestions.map { it.label })

        val typedSuggestions = BookmarkDisplayFilter.buildSearchSuggestions("site", index, listOf("kotlin"))
        assertTrue(typedSuggestions.none { it.section == "OPERADORES" || it.insertText.contains(":") })
        assertTrue(typedSuggestions.any { it.label == "site.com" && it.insertText == "site.com " })
    }

    @Test
    fun `favorites deepCopy isFav operator and flat favorites view work properly`() {
        val b1 = BookmarkItem(id = "f1", title = "GrupoA :: Kotlin Guide", url = "https://kotlin.example/1")
        val b2 = BookmarkItem(id = "f2", title = "GrupoA :: Compose Tips", url = "https://compose.example/2")
        val b3 = BookmarkItem(id = "f3", title = "Other Link", url = "https://other.example/3")
        val index = BookmarkTreeIndex.build(listOf(b1, b2, b3))

        val original = ClicksData(favorites = mutableSetOf(b1.url, b2.url))
        val copied = original.deepCopy()
        copied.favorites.remove(b2.url)
        assertEquals(setOf(b1.url, b2.url), original.favorites)
        assertEquals(setOf(b1.url), copied.favorites)

        // is:fav / is:favorito search operator works even though autocomplete omits operators
        // In NORMAL mode, items sharing "GrupoA ::" are grouped into a single DisplayItem.Group card
        val isFavGroups = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "is:fav",
            viewMode = FilterViewMode.NORMAL,
            favoritesSet = original.favorites
        ).first.filterIsInstance<DisplayItem.Group>()
        assertEquals(1, isFavGroups.size)
        assertEquals("GrupoA", isFavGroups.first().group.title)
        assertEquals(setOf("f1", "f2"), isFavGroups.first().group.items.map { it.id }.toSet())

        // FilterViewMode.FAVORITES returns a flat list and scopes search inside favorites
        val favView = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.FAVORITES,
            favoritesSet = original.favorites
        ).first
        assertEquals(2, favView.size)
        assertTrue(favView.all { it is DisplayItem.Bookmark })

        val favScopedSearch = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "compose",
            viewMode = FilterViewMode.FAVORITES,
            favoritesSet = original.favorites
        ).first.filterIsInstance<DisplayItem.Bookmark>()
        assertEquals(listOf("f2"), favScopedSearch.map { it.item.id })
    }

    @Test
    fun `selectedGroupName flat view and tree folder and group summaries sort A to Z`() {
        val fZ = BookmarkItem(id = "fz", title = "Zebra", isFolder = true)
        val fA = BookmarkItem(id = "fa", title = "Alpha", isFolder = true)
        val fChildB = BookmarkItem(id = "fcb", title = "Beta", isFolder = true, parentId = "fa")
        val fChildA = BookmarkItem(id = "fca", title = "Acorn", isFolder = true, parentId = "fa")

        val g1 = BookmarkItem(id = "g1", title = "Herramientas :: Linear", url = "https://linear.app", parentId = "fca")
        val g2 = BookmarkItem(id = "g2", title = "Herramientas :: Figma", url = "https://figma.com", parentId = "fz")
        val g3 = BookmarkItem(id = "g3", title = "Aprendizaje :: Rust Book", url = "https://rust-lang.org", parentId = "fcb")

        fChildA.children.add(g1)
        fChildB.children.add(g3)
        fA.children.addAll(listOf(fChildB, fChildA))
        fZ.children.add(g2)

        val tree = listOf(fZ, fA)
        val index = BookmarkTreeIndex.build(tree)

        val treeNodes = BookmarkDisplayFilter.buildFolderTreeNodes(tree, index)
        assertEquals(
            listOf("Alpha" to 0, "Acorn" to 1, "Beta" to 1, "Zebra" to 0),
            treeNodes.map { it.decodedTitle to it.depth }
        )

        val groupSummaries = BookmarkDisplayFilter.getAllGroupSummaries(index)
        assertEquals(listOf("Aprendizaje" to 1, "Herramientas" to 2), groupSummaries.map { it.name to it.count })

        val insideGroup = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.NORMAL,
            selectedGroupName = "Herramientas"
        ).first
        assertEquals(2, insideGroup.size)
        assertTrue(insideGroup.all { it is DisplayItem.Bookmark })
        assertEquals(setOf("g1", "g2"), insideGroup.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id }.toSet())
    }

    @Test
    fun `buildGroupSuggestions and findSuggestCandidates score and precheck first twenty`() {
        val fKotlin = BookmarkItem(id = "fk", title = "Kotlin", isFolder = true)
        val existingMember = BookmarkItem(
            id = "m1",
            title = "Kotlin :: Coroutines Reference",
            url = "https://kotlinlang.org/docs",
            parentId = "fk"
        )
        fKotlin.children.add(existingMember)

        val target1 = BookmarkItem(id = "t1", title = "Compose Coroutines Tutorial", url = "https://example.org/1")
        val target2 = BookmarkItem(id = "t2", title = "Android Coroutines Patterns", url = "https://example.org/2")

        // 25 matching candidates to verify preChecked only marks the first 20
        val extraCandidates = (1..25).map { idx ->
            BookmarkItem(
                id = "c$idx",
                title = if (idx == 25) "Kotlin Official Blog" else "Coroutines Article $idx",
                url = "https://blog.example.org/$idx"
            )
        }

        val tree = listOf(fKotlin, target1, target2) + extraCandidates
        val index = BookmarkTreeIndex.build(tree)

        val suggestions = BookmarkDisplayFilter.buildGroupSuggestions(
            targetBookmarks = listOf(target1, target2),
            index = index,
            currentQuery = "coroutines",
            currentFolderId = "fk"
        )
        assertTrue(suggestions.any { it.kind == "query" && it.value == "coroutines" })
        assertTrue(suggestions.any { it.kind == "folder" && it.folderId == "fk" })
        assertTrue(suggestions.any { it.kind == "word" && it.value.equals("coroutines", ignoreCase = true) })

        val candidates = BookmarkDisplayFilter.findSuggestCandidates(
            targetKind = "folder",
            targetIdOrName = "fk",
            targetDisplayName = "Kotlin",
            index = index
        )
        assertTrue(candidates.size >= 25)
        // Name match (+30) ranks "Kotlin Official Blog" first
        assertEquals("c25", candidates.first().item.id)
        assertTrue(candidates.first().reason.contains("Kotlin"))
        assertEquals(20, candidates.count { it.preChecked })
    }
}
