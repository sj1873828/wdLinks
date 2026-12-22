package com.example

import com.example.model.BookmarkItem
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.BookmarkDisplayFilter
import com.example.ui.DisplayItem
import com.example.ui.FilterViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderFilteringTest {

    private fun sampleTree(): List<BookmarkItem> {
        val rootLink = BookmarkItem(
            id = "b_root",
            title = "Root Link",
            url = "https://root.example.com",
            dateAdded = 100L,
            isFolder = false
        )

        val subLink = BookmarkItem(
            id = "b_sub1",
            title = "Sub Link",
            url = "https://sub.example.com",
            dateAdded = 300L,
            isFolder = false,
            parentId = "f_sub"
        )
        val subFolder = BookmarkItem(
            id = "f_sub",
            title = "Subcarpeta",
            isFolder = true,
            parentId = "f_work",
            children = mutableListOf(subLink)
        )

        val workLink = BookmarkItem(
            id = "b_work1",
            title = "Work Link",
            url = "https://work.example.com",
            dateAdded = 200L,
            isFolder = false,
            parentId = "f_work"
        )
        val workFolder = BookmarkItem(
            id = "f_work",
            title = "Trabajo",
            isFolder = true,
            children = mutableListOf(workLink, subFolder)
        )

        val personalLink = BookmarkItem(
            id = "b_pers1",
            title = "Personal Link",
            url = "https://personal.example.com",
            dateAdded = 400L,
            isFolder = false,
            parentId = "f_personal"
        )
        val personalFolder = BookmarkItem(
            id = "f_personal",
            title = "Personal",
            isFolder = true,
            children = mutableListOf(personalLink)
        )

        return listOf(workFolder, personalFolder, rootLink)
    }

    @Test
    fun `clicking a folder filters strictly to links inside that folder even with recent_all or oldest_all sort`() {
        val tree = sampleTree()

        // Root with file sort -> only rootLink
        val (rootItems, rootCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "file"
        )
        assertEquals(1, rootCount)
        assertEquals(listOf("b_root"), rootItems.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id })

        // Root with recent_all -> all 4 bookmarks globally
        val (rootRecentAll, rootRecentAllCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "recent_all"
        )
        assertEquals(4, rootRecentAllCount)
        assertEquals(4, rootRecentAll.size)

        // Inside "Personal" with recent_all -> ONLY Personal Link (must NOT show all 4!)
        val (personalItems, personalCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = "f_personal",
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "recent_all"
        )
        assertEquals(1, personalCount)
        assertEquals(listOf("b_pers1"), personalItems.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id })

        // Inside "Trabajo" with oldest_all -> ONLY links inside Trabajo (direct + subfolder), sorted oldest-first
        val (workItems, workCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = "f_work",
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "oldest_all"
        )
        assertEquals(2, workCount)
        assertEquals(listOf("b_work1", "b_sub1"), workItems.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id })

        // Inside "Subcarpeta" -> ONLY Sub Link
        val (subItems, subCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = "f_sub",
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "recent_all"
        )
        assertEquals(1, subCount)
        assertEquals(listOf("b_sub1"), subItems.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id })
    }

    @Test
    fun `folders only view followed by folder selection filters to selected folder`() {
        val tree = sampleTree()

        // Carpetas view lists all folders
        val (foldersItems, _) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.FOLDERS_ONLY,
            sortMode = "recent_all"
        )
        val folderIds = foldersItems.filterIsInstance<DisplayItem.Folder>().map { it.item.id }
        assertEquals(listOf("f_work", "f_sub", "f_personal"), folderIds)

        // Selecting "Personal" from Carpetas switches to NORMAL + currentFolderId = "f_personal"
        val (afterSelect, afterCount) = BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = "f_personal",
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "recent_all"
        )
        assertEquals(1, afterCount)
        assertEquals(listOf("b_pers1"), afterSelect.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id })
    }

    @Test
    fun `parser produces deterministic folder ids when ID attribute is absent`() {
        val htmlWithoutIds = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
              <DT><H3>Noticias</H3>
              <DL><p>
                <DT><A HREF="https://news.ycombinator.com">HN</A>
              </DL><p>
              <DT><H3>Tecnología</H3>
              <DL><p>
                <DT><A HREF="https://kotlinlang.org">Kotlin</A>
              </DL><p>
            </DL><p>
        """.trimIndent()

        val firstParse = NetscapeBookmarkParser.parse(htmlWithoutIds)
        val secondParse = NetscapeBookmarkParser.parse(htmlWithoutIds)

        assertEquals(2, firstParse.size)
        assertEquals(firstParse[0].id, secondParse[0].id)
        assertEquals(firstParse[1].id, secondParse[1].id)
        assertTrue(firstParse[0].id != firstParse[1].id)
        assertEquals(firstParse[0].children[0].id, secondParse[0].children[0].id)

        // Verify filtering on secondParse using ID obtained from firstParse returns only "Noticias" link
        val (filtered, count) = BookmarkDisplayFilter.buildDisplayItems(
            tree = secondParse,
            currentFolderId = firstParse[0].id,
            query = "",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "recent_all"
        )
        assertEquals(1, count)
        assertEquals(listOf("https://news.ycombinator.com"), filtered.filterIsInstance<DisplayItem.Bookmark>().map { it.item.url })
    }

    @Test
    fun `tree index resolves structural parent ids across nested folders`() {
        val index = com.example.ui.BookmarkTreeIndex.build(sampleTree())
        assertEquals("f_work", index.getParentId("f_sub"))
        assertEquals(null, index.getParentId("f_work"))
        assertEquals(null, index.getParentId("f_personal"))
        assertEquals(2, index.getFolderLinksCount("f_work"))
        assertEquals(1, index.getFolderLinksCount("f_sub"))
        assertEquals(1, index.getFolderLinksCount("f_personal"))
    }

    @Test
    fun `search inside folder is strictly scoped to active branch while root search is global`() {
        val index = com.example.ui.BookmarkTreeIndex.build(sampleTree())

        // Search "link" at root -> returns all 4 bookmarks
        val (rootSearch, rootCount) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "link",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "file"
        )
        assertEquals(4, rootCount)
        assertEquals(
            setOf("b_root", "b_work1", "b_sub1", "b_pers1"),
            rootSearch.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id }.toSet()
        )

        // Search "link" inside Trabajo ("f_work") -> only b_work1 + b_sub1 (excludes b_pers1 and b_root)
        val (workSearch, workCount) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = "f_work",
            query = "link",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "file"
        )
        assertEquals(2, workCount)
        assertEquals(
            setOf("b_work1", "b_sub1"),
            workSearch.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id }.toSet()
        )

        // Search "personal" inside Trabajo ("f_work") -> 0 results
        val (_, emptyWorkSearchCount) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = "f_work",
            query = "personal",
            viewMode = FilterViewMode.NORMAL,
            sortMode = "file"
        )
        assertEquals(0, emptyWorkSearchCount)
    }

    @Test
    fun `pinned search operator is scoped to active folder and multi-token search works`() {
        val index = com.example.ui.BookmarkTreeIndex.build(sampleTree())
        val pinned = setOf("https://work.example.com", "https://personal.example.com")

        // Root is:pinned -> both work & personal
        val (rootPinned, rootPinnedCount) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "is:pinned",
            viewMode = FilterViewMode.NORMAL,
            pinnedSet = pinned
        )
        assertEquals(2, rootPinnedCount)
        assertEquals(
            setOf("b_work1", "b_pers1"),
            rootPinned.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id }.toSet()
        )

        // Inside f_work is:pinned -> only b_work1
        val (workPinned, workPinnedCount) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = "f_work",
            query = "is:pinned",
            viewMode = FilterViewMode.NORMAL,
            pinnedSet = pinned
        )
        assertEquals(1, workPinnedCount)
        assertEquals(
            listOf("b_work1"),
            workPinned.filterIsInstance<DisplayItem.Bookmark>().map { it.item.id }
        )
    }

    @Test
    fun `spanish collator sorts accented titles naturally and index extracts groups and tags`() {
        val tree = listOf(
            BookmarkItem(id = "1", title = "Series :: Élite #ocio", url = "https://a.com", isFolder = false),
            BookmarkItem(id = "2", title = "Árbol Noticias #news", url = "https://b.com", isFolder = false),
            BookmarkItem(id = "3", title = "Casa Design &amp; Art", url = "https://c.com", isFolder = false)
        )
        val index = com.example.ui.BookmarkTreeIndex.build(tree)
        assertEquals(1, index.groupsCount)
        assertTrue(index.allUniqueTags.containsAll(listOf("#ocio", "#news")))

        val (sortedAz, _) = BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = index,
            currentFolderId = null,
            query = "",
            viewMode = FilterViewMode.ALL_LINKS,
            sortMode = "az"
        )
        val titlesAz = sortedAz.filterIsInstance<DisplayItem.Bookmark>().map { it.decodedTitle }
        assertEquals(
            listOf("Árbol Noticias #news", "Casa Design & Art", "Series :: Élite #ocio"),
            titlesAz
        )
    }
}
