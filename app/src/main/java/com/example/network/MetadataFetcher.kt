package com.example.network

import com.example.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class UrlMetadata(
    val title: String,
    val favicon: String,
    val articleImage: String,
    val description: String = ""
)

class MetadataFetcher(
    private val configProvider: () -> WebDavConfig,
    private val onMetadataFetched: (suspend (url: String, meta: UrlMetadata) -> Unit)? = null
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val readerClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val cache = ConcurrentHashMap<String, UrlMetadata>()

    fun preloadCache(entries: Map<String, UrlMetadata>) {
        if (entries.isNotEmpty()) {
            cache.putAll(entries)
        }
    }

    suspend fun fetchRawHtml(targetUrl: String): Result<String> = withContext(Dispatchers.IO) {
        if (targetUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("URL vacía"))

        val config = configProvider()
        val encoded = try {
            URLEncoder.encode(targetUrl, "UTF-8")
        } catch (_: Exception) {
            targetUrl
        }
        val proxyRequestUrl = if (config.useProxy) {
            when (config.proxyType) {
                "allorigins", "local" -> "http://192.168.1.116:94/raw?url=$encoded"
                "allorigins_remote" -> "https://api.allorigins.win/raw?url=$encoded"
                "custom" -> "${config.proxyUrl}$encoded"
                else -> targetUrl
            }
        } else {
            targetUrl
        }

        val candidates = if (proxyRequestUrl != targetUrl) {
            listOf(proxyRequestUrl, targetUrl)
        } else {
            listOf(targetUrl)
        }

        var lastError: Throwable? = null
        for (reqUrl in candidates) {
            try {
                com.example.diagnostics.AppDiagnostics.log("READER", "Descargando HTML desde $reqUrl")
                val request = Request.Builder()
                    .url(reqUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Mobile Safari/537.36")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .build()

                readerClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            return@withContext Result.success(body)
                        }
                    } else {
                        lastError = IllegalStateException("HTTP ${response.code}")
                    }
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }

        Result.failure(lastError ?: IllegalStateException("No se pudo descargar el artículo"))
    }

    suspend fun fetchMetadata(targetUrl: String): UrlMetadata = withContext(Dispatchers.IO) {
        if (targetUrl.isBlank()) return@withContext UrlMetadata("", "", "", "")
        cache[targetUrl]?.let { return@withContext it }

        var title = targetUrl
        var favicon = ""
        var articleImage = ""
        var description = ""

        try {
            val uri = URI(targetUrl)
            val host = uri.host ?: ""
            if (host.isNotEmpty()) {
                title = host
                favicon = "https://t3.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=${URLEncoder.encode(uri.scheme + "://" + host, "UTF-8")}&size=32"
            }
        } catch (_: Exception) {}

        // Special YouTube regex
        val ytPattern = Pattern.compile("(?i)(?:youtube\\.com/(?:[^/]+/.*|(?:v|e(?:mbed)?)/|.*[?&]v=)|youtu\\.be/)([a-zA-Z0-9_-]{11})")
        val ytMatcher = ytPattern.matcher(targetUrl)
        if (ytMatcher.find()) {
            val videoId = ytMatcher.group(1) ?: ""
            title = "YouTube Video"
            articleImage = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
            favicon = "https://t3.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://youtube.com&size=32"
        }

        // Special Reddit regex
        val redditPattern = Pattern.compile("(?i)reddit\\.com/r/([^/]+)")
        val redditMatcher = redditPattern.matcher(targetUrl)
        if (redditMatcher.find()) {
            val sub = redditMatcher.group(1) ?: ""
            title = "Reddit r/$sub"
            favicon = "https://www.redditstatic.com/desktop2x/img/favicon/favicon-32x32.png"
        }

        // Fetch HTML via proxy or direct
        try {
            val config = configProvider()
            val requestUrl = if (config.useProxy) {
                when (config.proxyType) {
                    "allorigins" -> "http://192.168.1.116:94/raw?url=${URLEncoder.encode(targetUrl, "UTF-8")}"
                    "local" -> "http://192.168.1.116:94/raw?url=${URLEncoder.encode(targetUrl, "UTF-8")}"
                    "allorigins_remote" -> "https://api.allorigins.win/raw?url=${URLEncoder.encode(targetUrl, "UTF-8")}"
                    "custom" -> "${config.proxyUrl}${URLEncoder.encode(targetUrl, "UTF-8")}"
                    else -> targetUrl
                }
            } else {
                targetUrl
            }

            com.example.diagnostics.AppDiagnostics.log("METADATA", "Obteniendo metadatos para $targetUrl mediante $requestUrl")

            val request = Request.Builder()
                .url(requestUrl)
                .header("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val html = response.body?.string() ?: ""
                    if (html.isNotEmpty()) {
                        // Extract og:title or <title>
                        val ogTitlePattern = Pattern.compile("(?i)<meta\\s+[^>]*(?:property|name)=[\"']og:title[\"'][^>]*content=[\"']([^\"']*)[\"']")
                        val ogTitleMatcher = ogTitlePattern.matcher(html)
                        if (ogTitleMatcher.find()) {
                            val ogT = com.example.parser.NetscapeBookmarkParser.unescapeHtml(ogTitleMatcher.group(1)?.trim() ?: "").trim()
                            if (ogT.isNotEmpty()) title = ogT
                        } else {
                            val titlePattern = Pattern.compile("(?i)<title[^>]*>(.*?)</title>")
                            val titleMatcher = titlePattern.matcher(html)
                            if (titleMatcher.find()) {
                                val t = com.example.parser.NetscapeBookmarkParser.unescapeHtml(titleMatcher.group(1)?.trim() ?: "").trim()
                                if (t.isNotEmpty()) title = t
                            }
                        }

                        // Extract og:description or description
                        val ogDescPattern = Pattern.compile("(?i)<meta\\s+[^>]*(?:property|name)=[\"'](?:og:description|description)[\"'][^>]*content=[\"']([^\"']*)[\"']")
                        val ogDescMatcher = ogDescPattern.matcher(html)
                        if (ogDescMatcher.find()) {
                            val d = com.example.parser.NetscapeBookmarkParser.unescapeHtml(ogDescMatcher.group(1)?.trim() ?: "").trim()
                            if (d.isNotEmpty()) description = d.take(300)
                        }

                        // Extract og:image
                        val ogImgPattern = Pattern.compile("(?i)<meta\\s+[^>]*(?:property|name)=[\"']og:image[\"'][^>]*content=[\"']([^\"']*)[\"']")
                        val ogImgMatcher = ogImgPattern.matcher(html)
                        if (ogImgMatcher.find()) {
                            val img = com.example.parser.NetscapeBookmarkParser.unescapeHtml(ogImgMatcher.group(1)?.trim() ?: "").trim()
                            if (img.isNotEmpty()) {
                                articleImage = resolveRelativeUrl(targetUrl, img)
                            }
                        }

                        // Extract favicon link
                        val favPattern = Pattern.compile("(?i)<link\\s+[^>]*rel=[\"'](?:shortcut )?icon[\"'][^>]*href=[\"']([^\"']*)[\"']")
                        val favMatcher = favPattern.matcher(html)
                        if (favMatcher.find()) {
                            val fav = com.example.parser.NetscapeBookmarkParser.unescapeHtml(favMatcher.group(1)?.trim() ?: "").trim()
                            if (fav.isNotEmpty()) {
                                favicon = resolveRelativeUrl(targetUrl, fav)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            com.example.diagnostics.AppDiagnostics.logWarning("METADATA", "No se pudo obtener metadatos completos para $targetUrl (${e.message}). Se usará fallback.")
        }

        val result = UrlMetadata(
            title = title,
            favicon = favicon,
            articleImage = articleImage,
            description = description
        )
        cache[targetUrl] = result
        try {
            onMetadataFetched?.invoke(targetUrl, result)
        } catch (_: Exception) {}
        com.example.diagnostics.AppDiagnostics.log("METADATA", "Metadatos listos: título='$title', favicon=${favicon.take(30)}..., imagen=${articleImage.take(30)}...")
        result
    }

    private fun resolveRelativeUrl(baseUrl: String, rel: String): String {
        return try {
            val base = URI(baseUrl)
            base.resolve(rel).toString()
        } catch (_: Exception) {
            rel
        }
    }
}
