package com.example.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.WdLinksApp

object NotificationHelper {
    const val EXTRA_FOLDER_ID = "extra_folder_id"

    fun showSavedLinkNotification(
        context: Context,
        title: String,
        url: String,
        folderId: String?,
        folderTitle: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!folderId.isNullOrBlank()) {
                putExtra(EXTRA_FOLDER_ID, folderId)
            }
        }
        val reqCode = (url.hashCode() and 0x7FFF) + 100
        val openPendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = title.ifBlank { url }
        val notification = NotificationCompat.Builder(context, WdLinksApp.CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Guardado en $folderTitle")
            .setContentText(displayTitle)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Enlace guardado en \"$folderTitle\":\n$displayTitle\n$url")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .build()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = ClipboardMonitorService.ALERT_NOTIFICATION_ID + (url.hashCode() and 0xFF)
        notificationManager.notify(notifId, notification)
    }
}
