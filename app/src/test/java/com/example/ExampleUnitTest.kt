package com.example

import com.example.crypto.FloccusCrypto
import com.example.model.ClicksData
import com.example.parser.NetscapeBookmarkParser
import com.example.reader.ArticleExtractor
import com.example.reader.ReaderBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun `test netscape bookmark parser and serializer`() {
        val sampleHtml = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <TITLE>Bookmarks</TITLE>
            <H1>Bookmarks</H1>
            <DL><p>
              <DT><H3 ID="f_1">Trabajo</H3>
              <DL><p>
                <DT><A HREF="https://kotlinlang.org" ID="b_1" TAGS="#dev" ADD_DATE="1710000000">Kotlin Lang</A>
              </DL><p>
              <DT><A HREF="https://android.com" ID="b_2">Android Home</A>
            </DL><p>
        """.trimIndent()

        val tree = NetscapeBookmarkParser.parse(sampleHtml)
        assertEquals(2, tree.size)

        val folder = tree[0]
        assertTrue(folder.isFolder)
        assertEquals("Trabajo", folder.title)
        assertEquals(1, folder.children.size)

        val linkInside = folder.children[0]
        assertFalse(linkInside.isFolder)
        assertEquals("Kotlin Lang", linkInside.title)
        assertEquals("https://kotlinlang.org", linkInside.url)
        assertEquals("#dev", linkInside.rawTags)

        val rootLink = tree[1]
        assertFalse(rootLink.isFolder)
        assertEquals("Android Home", rootLink.title)
        assertEquals("https://android.com", rootLink.url)

        // Test serialize preserves structure and TAGS attribute
        val serialized = NetscapeBookmarkParser.serialize(tree)
        assertTrue(serialized.contains("Trabajo"))
        assertTrue(serialized.contains("https://kotlinlang.org"))
        assertTrue(serialized.contains("TAGS=\"#dev\""))
        assertTrue(serialized.contains("Android Home"))
    }

    @Test
    fun `test floccus crypto encryption and decryption`() {
        val passphrase = "mySecretPassword123"
        val salt = "bookmarks.html"
        val originalText = "<!DOCTYPE NETSCAPE-Bookmark-file-1><TITLE>Bookmarks</TITLE>"

        val encrypted = FloccusCrypto.encryptAES(passphrase, originalText, salt)
        assertTrue(FloccusCrypto.isContentEncrypted(encrypted))

        val decrypted = FloccusCrypto.decryptAES(passphrase, encrypted, salt)
        assertEquals(originalText, decrypted)
        assertFalse(FloccusCrypto.isContentEncrypted(decrypted))
    }

    @Test
    fun `test url extraction from mixed text`() {
        val rawText = "Hola mira este enlace interesante https://news.ycombinator.com/item?id=12345, al inicio o en medio!"
        val urlPattern = "(?i)https?://[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]+".toRegex()
        val match = urlPattern.find(rawText)
        assertTrue(match != null)
        var extracted = match?.value?.trim().orEmpty()
        while (extracted.endsWith(".") || extracted.endsWith(",") || extracted.endsWith(")")) {
            extracted = extracted.substring(0, extracted.length - 1)
        }
        assertEquals("https://news.ycombinator.com/item?id=12345", extracted)

        val wwwPattern = "(?i)\\bwww\\.[\\w\\d-]+(?:\\.[\\w\\d-]+)+(?::\\d+)?(?:/[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]*)?".toRegex()
        val wwwMatch = wwwPattern.find("Mira www.example.com/guia")
        assertTrue(wwwMatch != null)
        assertEquals("https://www.example.com/guia", "https://${wwwMatch?.value?.trim()}")
    }

    @Test
    fun `test readability article extractor filters boilerplate and resolves links`() {
        val html = """
            <!doctype html>
            <html>
            <head>
                <title>Guía de Kotlin - Mi Blog</title>
                <meta property="og:site_name" content="Mi Blog Técnico" />
                <meta name="author" content="Ana Dev" />
            </head>
            <body>
                <nav><a href="/home">Inicio</a> <a href="/about">Acerca</a></nav>
                <article class="post-content">
                    <h1>Guía práctica de corrutinas</h1>
                    <p>Las corrutinas permiten escribir código asíncrono secuencial en Android de forma clara y segura, evitando callbacks anidados.</p>
                    <h2>Ejemplo de uso</h2>
                    <p>Consulta la <a href="/docs/coroutines">documentación oficial</a> para profundizar en los dispatchers y scopes estructurados.</p>
                    <blockquote>La concurrencia estructurada evita fugas de memoria silenciosas.</blockquote>
                    <ul>
                        <li>Dispatchers.IO para red y disco</li>
                        <li>Dispatchers.Default para CPU</li>
                    </ul>
                </article>
                <footer>Copyright 2026 Mi Blog. Política de cookies.</footer>
                <script>console.log("ignore me");</script>
            </body>
            </html>
        """.trimIndent()

        val article = ArticleExtractor.extract(
            rawHtml = html,
            sourceUrl = "https://example.com/posts/coroutines",
            fallbackTitle = "Fallback"
        )

        assertNotNull(article)
        article!!
        assertEquals("Guía práctica de corrutinas", article.title)
        assertEquals("Ana Dev", article.byline)
        assertEquals("Mi Blog Técnico", article.siteName)
        assertTrue(article.readingTimeMinutes >= 1)

        val paragraphs = article.blocks.filterIsInstance<ReaderBlock.Paragraph>()
        assertTrue(paragraphs.any { it.text.contains("corrutinas permiten escribir") })
        assertTrue(paragraphs.flatMap { it.links }.any { it.url == "https://example.com/docs/coroutines" })

        val quotes = article.blocks.filterIsInstance<ReaderBlock.Quote>()
        assertTrue(quotes.any { it.text.contains("concurrencia estructurada") })

        val lists = article.blocks.filterIsInstance<ReaderBlock.ListBlock>()
        assertTrue(lists.any { it.items.size == 2 })

        // Verify nav/footer/script noise was stripped
        val allText = article.blocks.joinToString(" ") { block ->
            when (block) {
                is ReaderBlock.Heading -> block.text
                is ReaderBlock.Paragraph -> block.text
                is ReaderBlock.Quote -> block.text
                is ReaderBlock.CodeBlock -> block.code
                is ReaderBlock.ListBlock -> block.items.joinToString(" ")
                is ReaderBlock.ImageBlock, ReaderBlock.Divider -> ""
            }
        }
        assertFalse(allText.contains("Política de cookies"))
        assertFalse(allText.contains("ignore me"))
    }

    @Test
    fun `test readability article extractor returns null for empty or non-article html`() {
        assertNull(ArticleExtractor.extract("", "https://example.com"))
        assertNull(ArticleExtractor.extract("<html><body><div>Hola</div></body></html>", "https://example.com"))
    }

    @Test
    fun `test clicks data clickLog defaults`() {
        val data = ClicksData()
        assertTrue(data.clickLog.isEmpty())
        data.clickLog["https://kotlinlang.org"] = mutableListOf(1710000000000L, 1710086400000L)
        assertEquals(2, data.clickLog["https://kotlinlang.org"]?.size)
    }

    @Test
    fun `test deep html entity decoding in parser and unescapeHtml`() {
        assertEquals("SPX - S&P 500", NetscapeBookmarkParser.unescapeHtml("SPX - S&#38;#38;#38;P 500"))
        assertEquals("A & B — C & D 'E'", NetscapeBookmarkParser.unescapeHtml("A &amp;amp; B &mdash; C &#x26; D &#x27;E&#39;"))
        assertEquals("Tom & Jerry", NetscapeBookmarkParser.unescapeHtml("Tom & Jerry"))

        val html = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
              <DT><H3 ID="f_fin">Finanzas &amp;#38; Bolsa</H3>
              <DL><p>
                <DT><A HREF="https://finviz.com/index/SPX?p=d" ID="b_spx">SPX - S&#38;#38;#38;P 500</A>
              </DL><p>
            </DL><p>
        """.trimIndent()

        val parsed = NetscapeBookmarkParser.parse(html)
        assertEquals(1, parsed.size)
        assertEquals("Finanzas & Bolsa", parsed[0].title)
        assertEquals("SPX - S&P 500", parsed[0].children[0].title)

        val roundTrip = NetscapeBookmarkParser.parse(NetscapeBookmarkParser.serialize(parsed))
        assertEquals("Finanzas & Bolsa", roundTrip[0].title)
        assertEquals("SPX - S&P 500", roundTrip[0].children[0].title)
    }
}
