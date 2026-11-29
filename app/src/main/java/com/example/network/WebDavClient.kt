package com.example.network

import com.example.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class WebDavClient(private val configProvider: () -> WebDavConfig) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private fun buildRequest(url: String, method: String = "GET", body: okhttp3.RequestBody? = null, depth: String? = null): Request {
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

    suspend fun getFile(fileName: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val request = buildRequest(url)
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string() ?: ""
                Result.success(body)
            } else {
                Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun putFile(fileName: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = resolveUrl(fileName)
            val body = content.toRequestBody("text/plain; charset=utf-8".toMediaType())
            val request = buildRequest(url, method = "PUT", body = body)
            val response = client.newCall(request).execute()
            if (response.isSuccessful || response.code in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("HTTP ${response.code}: ${response.message}"))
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
            val response = client.newCall(request).execute()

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
            val response = client.newCall(request).execute()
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
            if (discovered.isEmpty()) {
                val htmlReq = buildRequest(cleanBase, method = "GET")
                val htmlResp = client.newCall(htmlReq).execute()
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
        } catch (_: Exception) {
        }
        Result.success(discovered.entries.map { it.key to it.value }.sortedBy { it.first.lowercase() })
    }

    suspend fun testConnection(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val config = configProvider()
            val url = resolveUrl(config.activeFile)
            val request = buildRequest(url, method = "HEAD")
            val response = client.newCall(request).execute()
            Result.success(response.code in 200..399 || response.code == 401)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
