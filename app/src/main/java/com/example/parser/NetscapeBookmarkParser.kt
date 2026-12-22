package com.example.parser

import com.example.model.BookmarkItem
import java.security.MessageDigest
import java.util.regex.Pattern

object NetscapeBookmarkParser {

    private fun stableIdHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun computeSha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeItemSignature(item: BookmarkItem, folderPath: String, orderIndex: Int): String {
        val payload = buildString {
            append(item.id).append('|')
            append(item.isFolder).append('|')
            append(item.parentId ?: "").append('|')
            append(folderPath).append('|')
            append(orderIndex).append('|')
            append(item.title).append('|')
            append(item.url).append('|')
            append(item.rawTags).append('|')
            append(item.dateAdded).append('|')
            append(item.lastModified).append('|')
            append(item.icon).append('|')
            append(item.iconUri).append('|')
            append(item.articleImage).append('|')
            append(item.description)
        }
        return computeSha256(payload)
    }

    private fun parseEpochTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val num = raw.trim().toDoubleOrNull()?.toLong() ?: return 0L
        if (num <= 0L) return 0L
        return if (num < 10000000000L) num * 1000L else num
    }

    fun parse(htmlContent: String): List<BookmarkItem> {
        val rootItems = mutableListOf<BookmarkItem>()
        if (htmlContent.isBlank()) return rootItems

        val content = htmlContent.replace("\r\n", "\n").replace("\r", "\n")

        val folderStack = mutableListOf<MutableList<BookmarkItem>>()
        val folderIdStack = mutableListOf<String?>()
        val folderTitleStack = mutableListOf<String>()
        val seenKeys = mutableMapOf<String, Int>()
        folderStack.add(rootItems)
        folderIdStack.add(null)

        val lines = content.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty()) {
                i++
                continue
            }

            if (line.contains("</DL>", ignoreCase = true) || line.contains("</dl>", ignoreCase = true)) {
                if (folderStack.size > 1 && folderIdStack.size > 1) {
                    folderStack.removeAt(folderStack.size - 1)
                    folderIdStack.removeAt(folderIdStack.size - 1)
                    if (folderTitleStack.isNotEmpty()) {
                        folderTitleStack.removeAt(folderTitleStack.size - 1)
                    }
                }
                i++
                continue
            }

            val h3Match = Pattern.compile("(?i)<H3([^>]*)>(.*?)</H3>").matcher(line)
            if (h3Match.find()) {
                val attrs = h3Match.group(1) ?: ""
                val title = unescapeHtml(h3Match.group(2) ?: "").trim()
                val pathKey = "F:" + (folderTitleStack + title).joinToString("/")
                val occ = (seenKeys[pathKey] ?: 0) + 1
                seenKeys[pathKey] = occ
                val id = extractAttr(attrs, "ID")?.takeIf { it.isNotBlank() }
                    ?: "f_${stableIdHash("$pathKey#$occ")}"
                val dateAdded = parseEpochTimestamp(extractAttr(attrs, "ADD_DATE"))
                val lastMod = parseEpochTimestamp(extractAttr(attrs, "LAST_MODIFIED"))
                val currentParentId = folderIdStack.lastOrNull()

                val newFolder = BookmarkItem(
                    id = id,
                    title = title,
                    dateAdded = dateAdded,
                    lastModified = lastMod,
                    isFolder = true,
                    parentId = currentParentId
                )

                val currentList = folderStack.lastOrNull() ?: rootItems
                currentList.add(newFolder)
                folderStack.add(newFolder.children)
                folderIdStack.add(newFolder.id)
                folderTitleStack.add(title)
                i++
                continue
            }

            val aMatch = Pattern.compile("(?i)<A\\s+([^>]*?)>(.*?)</A>").matcher(line)
            if (aMatch.find()) {
                val attrs = aMatch.group(1) ?: ""
                val title = unescapeHtml(aMatch.group(2) ?: "").trim()
                val url = extractAttr(attrs, "HREF") ?: ""
                val linkKey = "B:${folderTitleStack.joinToString("/")}|$url|$title"
                val occ = (seenKeys[linkKey] ?: 0) + 1
                seenKeys[linkKey] = occ
                val id = extractAttr(attrs, "ID")?.takeIf { it.isNotBlank() }
                    ?: "b_${stableIdHash("$linkKey#$occ")}"
                val rawTags = extractAttr(attrs, "TAGS") ?: ""
                val dateAdded = parseEpochTimestamp(extractAttr(attrs, "ADD_DATE"))
                val lastModified = parseEpochTimestamp(extractAttr(attrs, "LAST_MODIFIED"))
                val icon = extractAttr(attrs, "ICON") ?: ""
                val iconUri = extractAttr(attrs, "ICON_URI") ?: ""
                val articleImage = extractAttr(attrs, "ARTICLE_IMAGE") ?: ""
                val description = extractAttr(attrs, "DESCRIPTION") ?: ""
                val currentParentId = folderIdStack.lastOrNull()

                val bookmark = BookmarkItem(
                    id = id,
                    title = title.ifEmpty { url },
                    url = url,
                    rawTags = rawTags,
                    dateAdded = dateAdded,
                    lastModified = lastModified,
                    icon = icon,
                    iconUri = iconUri,
                    articleImage = articleImage,
                    description = description,
                    isFolder = false,
                    parentId = currentParentId
                )
                val currentList = folderStack.lastOrNull() ?: rootItems
                currentList.add(bookmark)
                i++
                continue
            }

            i++
        }

        if (rootItems.isEmpty()) {
            val fallbackMatcher = Pattern.compile("(?i)<a\\s+([^>]*?)href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>").matcher(content)
            var count = 0
            while (fallbackMatcher.find()) {
                val attrs = fallbackMatcher.group(1) ?: ""
                val url = fallbackMatcher.group(2) ?: ""
                val title = unescapeHtml(fallbackMatcher.group(3) ?: "").trim()
                val id = extractAttr(attrs, "ID")?.takeIf { it.isNotBlank() }
                    ?: "b_${stableIdHash("FB:$url|$title#${count++}")}"
                val dateAdded = parseEpochTimestamp(extractAttr(attrs, "ADD_DATE"))
                val lastMod = parseEpochTimestamp(extractAttr(attrs, "LAST_MODIFIED"))
                rootItems.add(
                    BookmarkItem(
                        id = id,
                        title = title.ifEmpty { url },
                        url = url,
                        dateAdded = dateAdded,
                        lastModified = lastMod,
                        isFolder = false
                    )
                )
            }
        }

        return rootItems
    }

    fun serialize(tree: List<BookmarkItem>): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>Bookmarks</TITLE>\n")
        sb.append("<H1>Bookmarks</H1>\n")
        sb.append("<DL><p>\n")

        fun serializeList(list: List<BookmarkItem>, indent: String) {
            for (item in list) {
                if (item.isFolder) {
                    val addDateSec = if (item.dateAdded > 10000000000L) item.dateAdded / 1000L else item.dateAdded
                    val addAttr = if (addDateSec > 0L) " ADD_DATE=\"$addDateSec\"" else ""
                    val lastModSec = if (item.lastModified > 10000000000L) item.lastModified / 1000L else item.lastModified
                    val lastModAttr = if (lastModSec > 0L) " LAST_MODIFIED=\"$lastModSec\"" else ""
                    sb.append("${indent}<DT><H3 ID=\"${escapeHtml(item.id)}\"$addAttr$lastModAttr>${escapeHtml(item.title)}</H3>\n")
                    sb.append("${indent}<DL><p>\n")
                    if (item.children.isNotEmpty()) {
                        serializeList(item.children, "$indent  ")
                    }
                    sb.append("${indent}</DL><p>\n")
                } else {
                    val rawTags = if (item.rawTags.isNotBlank()) " TAGS=\"${escapeHtml(item.rawTags)}\"" else ""
                    val addDateSec = if (item.dateAdded > 10000000000L) item.dateAdded / 1000L else item.dateAdded
                    val addDateAttr = if (addDateSec > 0L) " ADD_DATE=\"$addDateSec\"" else ""
                    val lastModSec = if (item.lastModified > 10000000000L) item.lastModified / 1000L else item.lastModified
                    val lastModAttr = if (lastModSec > 0L) " LAST_MODIFIED=\"$lastModSec\"" else ""
                    val idAttr = " ID=\"${escapeHtml(item.id)}\""
                    val iconAttr = if (item.icon.isNotBlank()) " ICON=\"${escapeHtml(item.icon)}\"" else ""
                    val iconUriAttr = if (item.iconUri.isNotBlank()) " ICON_URI=\"${escapeHtml(item.iconUri)}\"" else ""
                    val articleImgAttr = if (item.articleImage.isNotBlank()) " ARTICLE_IMAGE=\"${escapeHtml(item.articleImage)}\"" else ""
                    val descAttr = if (item.description.isNotBlank()) " DESCRIPTION=\"${escapeHtml(item.description)}\"" else ""

                    sb.append("${indent}<DT><A HREF=\"${escapeHtml(item.url)}\"$rawTags$addDateAttr$lastModAttr$idAttr$iconAttr$iconUriAttr$articleImgAttr$descAttr>${escapeHtml(item.title)}</A>\n")
                }
            }
        }

        serializeList(tree, "  ")
        sb.append("</DL><p>\n")
        return sb.toString()
    }

    private fun extractAttr(attrs: String, name: String): String? {
        val pattern = Pattern.compile("(?i)\\b$name=[\"']([^\"']*)[\"']")
        val matcher = pattern.matcher(attrs)
        if (matcher.find()) {
            return unescapeHtml(matcher.group(1) ?: "")
        }
        return null
    }

    fun escapeHtml(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    private val ENTITY_REGEX = Regex("&(#\\d+|#x[0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);")

    private val HTML_NAMED_ENTITIES = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to "\u00A0",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "laquo" to "«",
        "raquo" to "»",
        "ldquo" to "“",
        "rdquo" to "”",
        "lsquo" to "‘",
        "rsquo" to "’",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "euro" to "€",
        "middot" to "·",
        "bull" to "•",
        "times" to "×",
        "divide" to "÷",
        "plusmn" to "±",
        "deg" to "°",
        "aacute" to "á",
        "eacute" to "é",
        "iacute" to "í",
        "oacute" to "ó",
        "uacute" to "ú",
        "ntilde" to "ñ",
        "uuml" to "ü",
        "iquest" to "¿",
        "iexcl" to "¡"
    )

    fun unescapeHtml(str: String): String {
        if (str.isEmpty() || !str.contains('&')) return str
        var text = str
        for (pass in 0 until 20) {
            val before = text
            text = ENTITY_REGEX.replace(text) { match ->
                val entity = match.groupValues[1]
                if (entity.startsWith("#")) {
                    val isHex = entity.length > 1 && (entity[1] == 'x' || entity[1] == 'X')
                    val numStr = if (isHex) entity.substring(2) else entity.substring(1)
                    val code = numStr.toIntOrNull(if (isHex) 16 else 10)
                    if (code != null && code in 1..0x10FFFF && code !in 0xD800..0xDFFF) {
                        String(Character.toChars(code))
                    } else {
                        match.value
                    }
                } else {
                    HTML_NAMED_ENTITIES[entity.lowercase()] ?: match.value
                }
            }
            if (text == before) break
        }
        return text
    }
}
