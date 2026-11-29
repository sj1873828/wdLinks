package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.model.BookmarkItem
import java.net.URLEncoder

/**
 * Ultra-fast global in-memory cache for decoded Favicons and hosts.
 * Prevents main-thread Base64 decode, BitmapFactory parsing, and regex during scroll.
 */
object FaviconCache {
    private val bitmapCache = object : LruCache<String, ImageBitmap>(600) {}
    private val hostCache = object : LruCache<String, String>(1000) {}
    private val faviconUrlCache = object : LruCache<String, String>(1000) {}

    fun getBitmap(iconData: String): ImageBitmap? {
        if (!iconData.startsWith("data:image/", ignoreCase = true)) return null
        synchronized(bitmapCache) {
            val cached = bitmapCache.get(iconData)
            if (cached != null) return cached
        }
        return try {
            val base64Data = iconData.substringAfter(",", "")
            if (base64Data.isNotEmpty()) {
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                if (bmp != null) {
                    synchronized(bitmapCache) {
                        bitmapCache.put(iconData, bmp)
                    }
                    bmp
                } else null
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    fun prewarm(icons: Collection<String>) {
        for (icon in icons) {
            if (icon.startsWith("data:image/", ignoreCase = true)) {
                getBitmap(icon)
            }
        }
    }

    fun getHost(url: String): String {
        if (url.isBlank()) return ""
        synchronized(hostCache) {
            val cached = hostCache.get(url)
            if (cached != null) return cached
        }
        val cleanHost = fastExtractHost(url)
        synchronized(hostCache) {
            hostCache.put(url, cleanHost)
        }
        return cleanHost
    }

    fun getFaviconUrl(url: String, icon: String): String? {
        if (icon.startsWith("http://", ignoreCase = true) || icon.startsWith("https://", ignoreCase = true)) {
            return icon
        }
        if (url.isBlank()) return null
        synchronized(faviconUrlCache) {
            val cached = faviconUrlCache.get(url)
            if (cached != null) return cached
        }
        val host = getHost(url)
        if (host.isBlank()) return null
        val generatedUrl = try {
            "https://t3.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=${URLEncoder.encode("https://$host", "UTF-8")}&size=64"
        } catch (_: Exception) {
            null
        }
        if (generatedUrl != null) {
            synchronized(faviconUrlCache) {
                faviconUrlCache.put(url, generatedUrl)
            }
        }
        return generatedUrl
    }

    private fun fastExtractHost(url: String): String {
        val withoutProto = when {
            url.startsWith("https://", ignoreCase = true) -> url.substring(8)
            url.startsWith("http://", ignoreCase = true) -> url.substring(7)
            else -> url
        }
        val slashIdx = withoutProto.indexOf('/')
        val hostWithPort = if (slashIdx != -1) withoutProto.substring(0, slashIdx) else withoutProto
        val colonIdx = hostWithPort.indexOf(':')
        val host = if (colonIdx != -1) hostWithPort.substring(0, colonIdx) else hostWithPort
        return if (host.startsWith("www.", ignoreCase = true)) host.substring(4) else host
    }
}

@Composable
fun BookmarkFavicon(
    item: BookmarkItem,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    // 1. Check if item.icon is a Base64 Data URI from cache (instant)
    val decodedBitmap = remember(item.icon) {
        FaviconCache.getBitmap(item.icon)
    }

    // 2. Derive Favicon URL if not base64
    val faviconUrl = remember(item.icon, item.url, decodedBitmap) {
        if (decodedBitmap != null) null else FaviconCache.getFaviconUrl(item.url, item.icon)
    }

    val initialLetter = remember(item.title) {
        item.title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "B"
    }

    val context = LocalContext.current

    if (decodedBitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = decodedBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else if (faviconUrl != null) {
        val imageRequest = remember(faviconUrl, context) {
            ImageRequest.Builder(context)
                .data(faviconUrl)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(96, 96)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = initialLetter,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
