package com.example.reader

import androidx.compose.runtime.Immutable
import java.net.URI
import java.util.regex.Pattern
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ReaderLink(
    val start: Int,
    val end: Int,
    val url: String
)

@Immutable
sealed class ReaderBlock {
    @Immutable
    data class Heading(val level: Int, val text: String) : ReaderBlock()

    @Immutable
    data class Paragraph(val text: String, val links: List<ReaderLink> = emptyList()) : ReaderBlock()

    @Immutable
    data class Quote(val text: String) : ReaderBlock()

    @Immutable
    data class CodeBlock(val code: String) : ReaderBlock()

    @Immutable
    data class ListBlock(val ordered: Boolean, val items: List<String>) : ReaderBlock()

    @Immutable
    data class ImageBlock(val imageUrl: String, val caption: String = "") : ReaderBlock()

    @Immutable
    data object Divider : ReaderBlock()
}

@Immutable
data class ReaderArticle(
    val url: String,
    val title: String,
    val byline: String,
    val siteName: String,
    val readingTimeMinutes: Int,
    val blocks: List<ReaderBlock>
)

/**
 * Pure-Kotlin Mozilla Readability-inspired article parser.
 * Scores DOM-like content blocks (<article>, <main>, <section>, <div>) using text/paragraph
 * density, punctuation frequency, class/id hints, and link-density penalties, then converts
 * the winning subtree into structured ReaderBlocks for Compose rendering.
 */
object ArticleExtractor {

    private val NOISE_TAG_REGEX = Regex(
        "(?is)<(script|style|noscript|template|iframe|svg|canvas|form|button|select|textarea|nav|footer|aside)\\b[^>]*>.*?</\\1>"
    )
    private val SELF_CLOSING_NOISE_REGEX = Regex("(?is)<!--.*?-->|<meta\\b[^>]*>|<link\\b[^>]*>|<input\\b[^>]*>")
    private val POSITIVE_HINTS = Regex("(?i)(article|body|content|entry|hentry|h-entry|main|page|post|text|blog|story|prose|markdown)")
    private val NEGATIVE_HINTS = Regex("(?i)(combx|comment|com-|contact|foot|footer|footnote|masthead|media|meta|outbrain|promo|related|scroll|share|shoutbox|sidebar|skyscraper|sponsor|shopping|tags|tool|widget|cookie|newsletter|popup|banner|menu|nav|breadcrumb|recommend)")

    private val P_REGEX = Regex("(?is)<p\\b[^>]*>(.*?)</p>")
    private val A_REGEX = Regex("(?is)<a\\b([^>]*)>(.*?)</a>")
    private val TAG_STRIP_REGEX = Regex("(?is)<[^>]+>")

    fun extract(rawHtml: String, sourceUrl: String, fallbackTitle: String = ""): ReaderArticle? {
        if (rawHtml.isBlank()) return null

        val extractedTitle = extractTitle(rawHtml, fallbackTitle)
        val byline = extractMeta(rawHtml, listOf("author", "article:author", "parsely-author", "twitter:creator"))
        val siteName = extractMeta(rawHtml, listOf("og:site_name", "application-name"))
            .ifBlank { extractHost(sourceUrl) }
        val ogImage = extractMeta(rawHtml, listOf("og:image", "twitter:image", "twitter:image:src"))
            .let { if (it.isNotBlank()) resolveUrl(sourceUrl, it) else "" }

        // Strip head + boilerplate tags
        var body = rawHtml
            .replace(Regex("(?is)<head\\b[^>]*>.*?</head>"), "")
            .replace(NOISE_TAG_REGEX, " ")
            .replace(SELF_CLOSING_NOISE_REGEX, " ")

        val bodyMatch = Regex("(?is)<body\\b[^>]*>(.*)</body>").find(body)
        if (bodyMatch != null) {
            body = bodyMatch.groupValues[1]
        }

        // Remove explicit boilerplate headers when outside <article>
        body = body.replace(Regex("(?is)<header\\b[^>]*>.*?</header>"), " ")

        val bestContentHtml = selectBestContainer(body)
        val blocks = parseBlocks(bestContentHtml, sourceUrl, ogImage).toMutableList()

        // Ensure meaningful readable prose
        val totalWords = blocks.sumOf { block ->
            when (block) {
                is ReaderBlock.Paragraph -> block.text.split(Regex("\\s+")).count { it.isNotBlank() }
                is ReaderBlock.Heading -> block.text.split(Regex("\\s+")).count { it.isNotBlank() }
                is ReaderBlock.Quote -> block.text.split(Regex("\\s+")).count { it.isNotBlank() }
                is ReaderBlock.ListBlock -> block.items.sumOf { it.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
                is ReaderBlock.CodeBlock -> block.code.split(Regex("\\s+")).count { it.isNotBlank() }
                is ReaderBlock.ImageBlock, ReaderBlock.Divider -> 0
            }
        }

        val totalChars = blocks.sumOf { block ->
            when (block) {
                is ReaderBlock.Paragraph -> block.text.length
                is ReaderBlock.Heading -> block.text.length
                is ReaderBlock.Quote -> block.text.length
                is ReaderBlock.ListBlock -> block.items.sumOf { it.length }
                is ReaderBlock.CodeBlock -> block.code.length
                is ReaderBlock.ImageBlock, ReaderBlock.Divider -> 0
            }
        }

        if (totalChars < 60 && blocks.none { it is ReaderBlock.ImageBlock }) {
            return null
        }

        val readMinutes = max(1, (totalWords + 199) / 200)

        return ReaderArticle(
            url = sourceUrl,
            title = extractedTitle.ifBlank { fallbackTitle.ifBlank { extractHost(sourceUrl) } },
            byline = byline,
            siteName = siteName,
            readingTimeMinutes = readMinutes,
            blocks = blocks
        )
    }

    private fun selectBestContainer(bodyHtml: String): String {
        val candidates = mutableListOf<Pair<Double, String>>()

        // Collect candidate <article>, <main>, <section>, <div> blocks using balanced tag scanner
        val openPattern = Pattern.compile("(?i)<(article|main|section|div)\\b([^>]*)>")
        val matcher = openPattern.matcher(bodyHtml)
        var scanned = 0
        while (matcher.find() && scanned < 180) {
            scanned++
            val tagName = matcher.group(1)?.lowercase() ?: continue
            val attrs = matcher.group(2) ?: ""
            val startIdx = matcher.start()
            val innerStart = matcher.end()
            val closeIdx = findMatchingCloseTag(bodyHtml, tagName, innerStart)
            if (closeIdx <= innerStart) continue

            val innerHtml = bodyHtml.substring(innerStart, closeIdx)
            val fullSlice = bodyHtml.substring(startIdx, closeIdx)
            if (innerHtml.length < 120) continue

            val score = scoreContainer(tagName, attrs, innerHtml)
            if (score > 0.0) {
                candidates.add(score to fullSlice)
            }
        }

        val best = candidates.maxByOrNull { it.first }
        return if (best != null && best.first >= 15.0) {
            best.second
        } else {
            bodyHtml
        }
    }

    private fun scoreContainer(tagName: String, attrs: String, innerHtml: String): Double {
        var score = when (tagName) {
            "article" -> 30.0
            "main" -> 25.0
            "section" -> 8.0
            else -> 5.0
        }

        if (attrs.contains("role=\"main\"", ignoreCase = true) || attrs.contains("role='main'", ignoreCase = true)) {
            score += 25.0
        }

        val idClass = extractAttr(attrs, "id") + " " + extractAttr(attrs, "class")
        if (idClass.isNotBlank()) {
            if (POSITIVE_HINTS.containsMatchIn(idClass)) score += 25.0
            if (NEGATIVE_HINTS.containsMatchIn(idClass) && !POSITIVE_HINTS.containsMatchIn(idClass)) score -= 35.0
        }

        val paragraphs = P_REGEX.findAll(innerHtml).toList()
        var paragraphTextLen = 0
        paragraphs.forEach { m ->
            val pText = cleanPlainText(m.groupValues[1])
            if (pText.length >= 25) {
                paragraphTextLen += pText.length
                score += 1.0 + pText.count { it == ',' || it == ';' }.toDouble() + min(3.0, pText.length / 100.0)
            }
        }

        val allPlainLen = cleanPlainText(innerHtml).length
        if (allPlainLen < 120) return -10.0

        // Penalize containers dominated by hyperlinks (navigation/link lists)
        val linkTextLen = A_REGEX.findAll(innerHtml).sumOf { cleanPlainText(it.groupValues[2]).length }
        val linkDensity = if (allPlainLen > 0) linkTextLen.toDouble() / allPlainLen.toDouble() else 1.0

        // Prefer compact container over huge whole-page wrapper if density drops
        val adjusted = score * (1.0 - min(0.85, linkDensity))
        return if (paragraphTextLen == 0 && allPlainLen < 350) adjusted * 0.4 else adjusted
    }

    private fun findMatchingCloseTag(html: String, tagName: String, fromIndex: Int): Int {
        val tagPattern = Pattern.compile("(?i)<(/?)$tagName\\b[^>]*>")
        val matcher = tagPattern.matcher(html)
        matcher.region(fromIndex, html.length)
        var depth = 1
        while (matcher.find()) {
            if (matcher.group(1) == "/") {
                depth--
                if (depth == 0) return matcher.start()
            } else {
                depth++
            }
        }
        return -1
    }

    private fun parseBlocks(html: String, baseUrl: String, fallbackHeroImage: String): List<ReaderBlock> {
        val result = mutableListOf<ReaderBlock>()
        val seenText = HashSet<String>()
        var hasAnyImage = false

        val blockPattern = Pattern.compile(
            "(?is)<(h[1-6]|p|blockquote|pre|ul|ol|figure|img|hr)\\b([^>]*)>(.*?)</\\1>|<(img|hr)\\b([^>]*)/?>"
        )
        val matcher = blockPattern.matcher(html)
        while (matcher.find()) {
            val closedTag = matcher.group(1)?.lowercase()
            val singleTag = matcher.group(4)?.lowercase()

            if (singleTag == "hr" || closedTag == "hr") {
                result.add(ReaderBlock.Divider)
                continue
            }

            if (singleTag == "img" || closedTag == "img") {
                val attrs = matcher.group(5) ?: matcher.group(2) ?: ""
                val imgUrl = extractImageSrc(attrs, baseUrl)
                if (imgUrl.isNotBlank() && !isTinyOrTrackerImage(imgUrl, attrs)) {
                    hasAnyImage = true
                    result.add(ReaderBlock.ImageBlock(imgUrl, extractAttr(attrs, "alt")))
                }
                continue
            }

            val tag = closedTag ?: continue
            val attrs = matcher.group(2) ?: ""
            val inner = matcher.group(3) ?: ""

            when {
                tag.startsWith("h") -> {
                    val lvl = tag.removePrefix("h").toIntOrNull()?.coerceIn(1, 6) ?: 2
                    val text = cleanPlainText(inner)
                    if (text.length >= 2 && seenText.add("h:$text")) {
                        result.add(ReaderBlock.Heading(lvl, text))
                    }
                }

                tag == "p" -> {
                    // Also pick up standalone image inside <p>
                    val inlineImg = Regex("(?is)<img\\b([^>]*)/?>").find(inner)
                    if (inlineImg != null) {
                        val imgAttrs = inlineImg.groupValues[1]
                        val imgUrl = extractImageSrc(imgAttrs, baseUrl)
                        if (imgUrl.isNotBlank() && !isTinyOrTrackerImage(imgUrl, imgAttrs)) {
                            hasAnyImage = true
                            result.add(ReaderBlock.ImageBlock(imgUrl, extractAttr(imgAttrs, "alt")))
                        }
                    }

                    val (plain, links) = extractParagraphWithLinks(inner, baseUrl)
                    if (plain.length >= 12 && seenText.add("p:$plain")) {
                        result.add(ReaderBlock.Paragraph(plain, links))
                    }
                }

                tag == "blockquote" -> {
                    val text = cleanPlainText(inner)
                    if (text.length >= 10 && seenText.add("q:$text")) {
                        result.add(ReaderBlock.Quote(text))
                    }
                }

                tag == "pre" -> {
                    val code = decodeHtmlEntities(
                        inner.replace(Regex("(?is)<br\\s*/?>"), "\n")
                            .replace(TAG_STRIP_REGEX, "")
                    ).trim()
                    if (code.isNotBlank()) {
                        result.add(ReaderBlock.CodeBlock(code))
                    }
                }

                tag == "ul" || tag == "ol" -> {
                    val items = Regex("(?is)<li\\b[^>]*>(.*?)</li>")
                        .findAll(inner)
                        .map { cleanPlainText(it.groupValues[1]) }
                        .filter { it.isNotBlank() }
                        .toList()
                    if (items.isNotEmpty()) {
                        result.add(ReaderBlock.ListBlock(ordered = tag == "ol", items = items))
                    }
                }

                tag == "figure" -> {
                    val imgMatch = Regex("(?is)<img\\b([^>]*)/?>").find(inner)
                    if (imgMatch != null) {
                        val imgUrl = extractImageSrc(imgMatch.groupValues[1], baseUrl)
                        val cap = Regex("(?is)<figcaption\\b[^>]*>(.*?)</figcaption>")
                            .find(inner)?.groupValues?.get(1)?.let { cleanPlainText(it) } ?: ""
                        if (imgUrl.isNotBlank() && !isTinyOrTrackerImage(imgUrl, imgMatch.groupValues[1])) {
                            hasAnyImage = true
                            result.add(ReaderBlock.ImageBlock(imgUrl, cap))
                        }
                    }
                }
            }
        }

        // Prepend hero image if article had images in metadata but none parsed inline
        if (!hasAnyImage && fallbackHeroImage.isNotBlank() && result.isNotEmpty()) {
            result.add(0, ReaderBlock.ImageBlock(fallbackHeroImage))
        }

        return result
    }

    private fun extractParagraphWithLinks(innerHtml: String, baseUrl: String): Pair<String, List<ReaderLink>> {
        val withNewlines = innerHtml.replace(Regex("(?is)<br\\s*/?>"), "\n")
        val sb = StringBuilder()
        val links = mutableListOf<ReaderLink>()

        val matcher = Pattern.compile("(?is)<a\\b([^>]*)>(.*?)</a>").matcher(withNewlines)
        var lastIdx = 0
        while (matcher.find()) {
            val before = cleanFragment(withNewlines.substring(lastIdx, matcher.start()))
            sb.append(before)

            val href = extractAttr(matcher.group(1) ?: "", "href")
            val label = cleanFragment(matcher.group(2) ?: "")
            val startOffset = sb.length
            sb.append(label)
            val endOffset = sb.length

            if (href.isNotBlank() && label.isNotBlank() && !href.startsWith("javascript:", ignoreCase = true) && !href.startsWith("#")) {
                val resolved = resolveUrl(baseUrl, href)
                if (resolved.startsWith("http://", ignoreCase = true) || resolved.startsWith("https://", ignoreCase = true)) {
                    links.add(ReaderLink(startOffset, endOffset, resolved))
                }
            }
            lastIdx = matcher.end()
        }
        sb.append(cleanFragment(withNewlines.substring(lastIdx)))

        // Normalize surrounding whitespace while shifting link offsets cleanly
        val raw = sb.toString()
        val trimmedStart = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
        val trimmedEnd = raw.indexOfLast { !it.isWhitespace() }.let { if (it < 0) 0 else it + 1 }
        if (trimmedStart >= trimmedEnd) return "" to emptyList()

        val finalText = raw.substring(trimmedStart, trimmedEnd)
        val shiftedLinks = links.mapNotNull { link ->
            val ns = (link.start - trimmedStart).coerceIn(0, finalText.length)
            val ne = (link.end - trimmedStart).coerceIn(0, finalText.length)
            if (ns < ne) ReaderLink(ns, ne, link.url) else null
        }
        return finalText to shiftedLinks
    }

    private fun extractImageSrc(attrs: String, baseUrl: String): String {
        val raw = extractAttr(attrs, "src")
            .ifBlank { extractAttr(attrs, "data-src") }
            .ifBlank { extractAttr(attrs, "data-lazy-src") }
            .ifBlank { extractAttr(attrs, "data-original") }
        return if (raw.isNotBlank()) resolveUrl(baseUrl, raw) else ""
    }

    private fun isTinyOrTrackerImage(url: String, attrs: String): Boolean {
        if (url.startsWith("data:image/svg", ignoreCase = true)) return true
        val lower = url.lowercase()
        if (lower.contains("1x1") || lower.contains("pixel.") || lower.contains("doubleclick")) return true
        val w = extractAttr(attrs, "width").toIntOrNull()
        val h = extractAttr(attrs, "height").toIntOrNull()
        if ((w != null && w <= 24) || (h != null && h <= 24)) return true
        return false
    }

    private fun extractTitle(html: String, fallback: String): String {
        val og = extractMeta(html, listOf("og:title", "twitter:title"))
        if (og.isNotBlank()) return og
        val h1 = Regex("(?is)<h1\\b[^>]*>(.*?)</h1>").find(html)?.groupValues?.get(1)?.let { cleanPlainText(it) }
        if (!h1.isNullOrBlank()) return h1
        val titleTag = Regex("(?is)<title\\b[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)?.let { cleanPlainText(it) }
        if (!titleTag.isNullOrBlank()) return titleTag
        return fallback
    }

    private fun extractMeta(html: String, keys: List<String>): String {
        val metaRegex = Pattern.compile("(?is)<meta\\b([^>]+)>")
        val matcher = metaRegex.matcher(html.take(40_000))
        while (matcher.find()) {
            val attrs = matcher.group(1) ?: continue
            val prop = extractAttr(attrs, "property").ifBlank { extractAttr(attrs, "name") }
            if (keys.any { it.equals(prop, ignoreCase = true) }) {
                val content = extractAttr(attrs, "content").trim()
                if (content.isNotBlank()) return decodeHtmlEntities(content)
            }
        }
        return ""
    }

    private fun extractAttr(attrs: String, name: String): String {
        val p1 = Pattern.compile("(?i)(?:^|\\s)$name\\s*=\\s*\"([^\"]*)\"")
        val m1 = p1.matcher(attrs)
        if (m1.find()) return decodeHtmlEntities(m1.group(1) ?: "")

        val p2 = Pattern.compile("(?i)(?:^|\\s)$name\\s*=\\s*'([^']*)'")
        val m2 = p2.matcher(attrs)
        if (m2.find()) return decodeHtmlEntities(m2.group(1) ?: "")

        return ""
    }

    private fun resolveUrl(baseUrl: String, rel: String): String {
        return try {
            URI(baseUrl).resolve(rel.trim()).toString()
        } catch (_: Exception) {
            rel.trim()
        }
    }

    private fun extractHost(url: String): String {
        return try {
            URI(url).host?.removePrefix("www.") ?: url
        } catch (_: Exception) {
            url
        }
    }

    private fun cleanFragment(fragment: String): String {
        return decodeHtmlEntities(fragment.replace(TAG_STRIP_REGEX, ""))
            .replace(Regex("[ \\t\\r\\xA0]+"), " ")
    }

    private fun cleanPlainText(fragment: String): String {
        return decodeHtmlEntities(
            fragment.replace(Regex("(?is)<br\\s*/?>"), "\n")
                .replace(TAG_STRIP_REGEX, "")
        ).replace(Regex("[ \\t\\r\\xA0]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var out = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&copy;", "©")
            .replace("&reg;", "®")
            .replace("&euro;", "€")

        out = Regex("&#(\\d+);").replace(out) { mr ->
            val code = mr.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else mr.value
        }
        out = Regex("&#[xX]([0-9a-fA-F]+);").replace(out) { mr ->
            val code = mr.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else mr.value
        }
        return out
    }
}
