package com.example.network

import com.example.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class WebDavClient(private val configProvider: () -> WebDavConfig) {

    data class RemoteHeadInfo(
        val etag: String = "",
        val lastModified: String = "",
        val contentLength: Long = -1L,
        val reachable: Boolean = false
    )

    data class RemoteFileResponse(
        val content: String = "",
        val etag: String = "",
        val lastModified: String = "",
        val notModified: Boolean = false
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun buildRequest(
        url: String,
        method: String = "GET",
        body: okhttp3.RequestBody? = null,
        depth: String? = null,
        ifNoneMatch: String? = null,
        ifModifiedSince: String? = null
    ): Request {
        val config = configProvider()
        val builder = Request.Builder()
            .url(url)
            .method(method, body)
            .header("Cache-Control", "no-cache")

        if (config.username.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(config.username, config.password))
        }

        if (depth != null) {
            builder.header("Depth", depth)
        }
        if (!ifNoneMatch.isNullOrBlank()) {
            builder.header("If-None-Match", ifNoneMatch)
        }
        if (!ifModifiedSince.isNullOrBlank()) {
            builder.header("If-Modified-Since", ifModifiedSince)
        }

        return builder.build()
    }

    private fun resolveUrl(fileName: String): String {
        val config = configProvider()
        val base = config.baseUrl.trim()
        val cleanBase = if (base.endsWith("/")) base else "$base/"
        return if (fileName.startsWith("http://") || fileName.startsWith("https://")) {
            fileName
        } else {
            val cleanFile = fileName.trimStart('/')
            "$cleanBase$cleanFile"
        }
    }

    suspend fun headFile(fileName: String): Result<RemoteHeadInfo> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val request = buildRequest(url, method = "HEAD")
            client.newCall(request).execute().use { response ->
                val etag = response.header("ETag")?.trim().orEmpty()
                val lastMod = response.header("Last-Modified")?.trim().orEmpty()
                val len = response.header("Content-Length")?.toLongOrNull() ?: -1L
                Result.success(
                    RemoteHeadInfo(
                        etag = etag,
                        lastModified = lastMod,
                        contentLength = len,
                        reachable = response.isSuccessful || response.code == 304
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFileWithMetadata(
        fileName: String,
        ifNoneMatch: String? = null,
        ifModifiedSince: String? = null
    ): Result<RemoteFileResponse> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val request = buildRequest(
                url = url,
                method = "GET",
                ifNoneMatch = ifNoneMatch,
                ifModifiedSince = ifModifiedSince
            )
            client.newCall(request).execute().use { response ->
                val etag = response.header("ETag")?.trim().orEmpty()
                val lastMod = response.header("Last-Modified")?.trim().orEmpty()
                if (response.code == 304) {
                    Result.success(
                        RemoteFileResponse(
                            content = "",
                            etag = etag.ifBlank { ifNoneMatch.orEmpty() },
                            lastModified = lastMod.ifBlank { ifModifiedSince.orEmpty() },
                            notModified = true
                        )
                    )
                } else if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    Result.success(
                        RemoteFileResponse(
                            content = body,
                            etag = etag,
                            lastModified = lastMod,
                            notModified = false
                        )
                    )
                } else {
                    Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFile(fileName: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val request = buildRequest(url)
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    Result.success(body)
                } else {
                    Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun putFile(fileName: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val mediaType = if (fileName.endsWith(".json", ignoreCase = true)) {
                "application/json; charset=utf-8".toMediaType()
            } else {
                "text/plain; charset=utf-8".toMediaType()
            }
            val body = content.toRequestBody(mediaType)
            val request = buildRequest(url, method = "PUT", body = body)
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful || response.code in 200..299) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listHtmlFiles(): Result<List<String>> = withContext(Dispatchers.IO) {
        val discovered = mutableSetOf("bookmarks.html")
        try {
            val config = configProvider()
            val base = config.baseUrl.trim()
            val cleanBase = if (base.endsWith("/")) base else "$base/"
            val request = buildRequest(cleanBase, method = "PROPFIND", depth = "1")
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val xml = response.body?.string() ?: ""
                    val hrefMatcher = Pattern.compile("(?i)<(?:[a-zA-Z0-9]+:)?href>(.*?)</(?:[a-zA-Z0-9]+:)?href>").matcher(xml)
                    while (hrefMatcher.find()) {
                        val rawHref = hrefMatcher.group(1)?.trim() ?: continue
                        val fileName = rawHref.split("/").filter { it.isNotEmpty() }.lastOrNull()
                        if (fileName != null &&
                            (fileName.endsWith(".html", ignoreCase = true) || fileName.endsWith(".xbel", ignoreCase = true)) &&
                            !fileName.equals("index.html", ignoreCase = true)
                        ) {
                            discovered.add(fileName)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore error and return default discovered set
        }
        Result.success(discovered.toList())
    }

    fun resolveFileUrl(fileName: String): String = resolveUrl(fileName)

    suspend fun listExtensionFiles(): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        val discovered = linkedMapOf<String, String>()
        try {
            val config = configProvider()
            val base = config.baseUrl.trim()
            val cleanBase = if (base.endsWith("/")) base else "$base/"
            val request = buildRequest(cleanBase, method = "PROPFIND", depth = "1")
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val xml = response.body?.string() ?: ""
                    val hrefMatcher = Pattern.compile("(?i)<(?:[a-zA-Z0-9]+:)?href>(.*?)</(?:[a-zA-Z0-9]+:)?href>").matcher(xml)
                    while (hrefMatcher.find()) {
                        val rawHref = hrefMatcher.group(1)?.trim() ?: continue
                        val fileName = rawHref.split("/").filter { it.isNotEmpty() }.lastOrNull() ?: continue
                        if (fileName.endsWith("_EXT.html", ignoreCase = true)) {
                            discovered[fileName] = resolveUrl(fileName)
                        }
                    }
                }
            }
            if (discovered.isEmpty()) {
                val htmlReq = buildRequest(cleanBase, method = "GET")
                client.newCall(htmlReq).execute().use { htmlResp ->
                    if (htmlResp.isSuccessful) {
                        val html = htmlResp.body?.string() ?: ""
                        val aMatcher = Pattern.compile("(?i)href=[\"']([^\"']*_EXT\\.html)[\"']").matcher(html)
                        while (aMatcher.find()) {
                            val href = aMatcher.group(1)?.trim() ?: continue
                            val fileName = href.split("/").filter { it.isNotEmpty() }.lastOrNull() ?: href
                            discovered[fileName] = resolveUrl(fileName)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        Result.success(discovered.entries.map { it.key to it.value }.sortedBy { it.first.lowercase() })
    }

    suspend fun testConnection(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val config = configProvider()
            val url = resolveUrl(config.activeFile)
            val request = buildRequest(url, method = "HEAD")
            client.newCall(request).execute().use { response ->
                Result.success(response.code in 200..399 || response.code == 401)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Checks reachability of an external HTTP(S) bookmark URL.
     * Uses configured proxy when enabled, falling back to direct HEAD/GET check.
     */
    suspend fun checkUrlStatus(targetUrl: String): Triple<Boolean, Int, String> = withContext(Dispatchers.IO) {
        val config = configProvider()
        val encoded = try {
            URLEncoder.encode(targetUrl, "UTF-8")
        } catch (_: Exception) {
            targetUrl
        }
        val candidates = mutableListOf<Pair<String, Boolean>>() // url to isProxy
        if (config.useProxy) {
            val proxyReq = when (config.proxyType) {
                "allorigins", "local" -> "http://192.168.1.116:94/raw?url=$encoded"
                "allorigins_remote" -> "https://api.allorigins.win/raw?url=$encoded"
                "custom" -> "${config.proxyUrl}$encoded"
                else -> targetUrl
            }
            if (proxyReq != targetUrl) {
                candidates.add(proxyReq to true)
            }
        }
        candidates.add(targetUrl to false)

        var lastCode = 0
        var lastReason = "Sin respuesta"
        for ((probeUrl, isProxy) in candidates) {
            // Try HEAD first on direct URLs; GET on proxies (since raw proxies only serve GET)
            val methods = if (isProxy) listOf("GET") else listOf("HEAD", "GET")
            for (method in methods) {
                try {
                    val req = Request.Builder()
                        .url(probeUrl)
                        .method(method, null)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0 Mobile Safari/537.36")
                        .header("Range", "bytes=0-1023")
                        .build()
                    probeClient.newCall(req).execute().use { resp ->
                        lastCode = resp.code
                        if (resp.isSuccessful || resp.code in listOf(301, 302, 303, 307, 308, 403, 405, 429)) {
                            // 403/429 mean the host exists and responded actively (anti-bot); 404/410/5xx fail
                            if (resp.code == 405 && method == "HEAD") {
                                // retry GET
                            } else {
                                return@withContext Triple(true, resp.code, "OK (${resp.code})")
                            }
                        } else {
                            lastReason = "HTTP ${resp.code}"
                        }
                    }
                } catch (e: Exception) {
                    val msg = e.message.orEmpty()
                    lastReason = when {
                        msg.contains("timeout", ignoreCase = true) -> "Tiempo agotado"
                        msg.contains("Unable to resolve host", ignoreCase = true) -> "Dominio no encontrado"
                        msg.isNotBlank() -> msg.take(60)
                        else -> "Error de conexión"
                    }
                }
            }
        }
        Triple(false, lastCode, lastReason)
    }
}
