package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy

class WdLinksApp : Application(), ImageLoaderFactory {

    companion object {
        const val CHANNEL_MONITOR = "wdlinks_monitor_channel"
        const val CHANNEL_ALERTS = "wdlinks_alerts_channel"
    }

    override fun onCreate() {
        super.onCreate()
        com.example.diagnostics.AppDiagnostics.init(this)
        createNotificationChannels()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024) // 100 MB
                    .build()
            }
            .respectCacheHeaders(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                "wdLinks Notificación Persistente",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notificación para captura rápida y 'Copiar para agregar a wdLinks'"
                setShowBadge(false)
            }

            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS,
                "wdLinks Avisos de Enlaces",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificaciones al detectar y guardar enlaces exitosamente"
                enableVibration(true)
            }

            notificationManager.createNotificationChannel(monitorChannel)
            notificationManager.createNotificationChannel(alertsChannel)
        }
    }
}
