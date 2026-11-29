package com.example.service

import android.app.PendingIntent
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.WdLinksApp
import com.example.data.BookmarkRepository

class ClipboardMonitorService : Service() {

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ALERT_NOTIFICATION_ID = 1002
        const val ACTION_SAVE_CLIPBOARD = "com.example.service.ACTION_SAVE_CLIPBOARD"

        fun startService(context: Context) {
            val intent = Intent(context, ClipboardMonitorService::class.java)
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Guard against Android 12+ background start restrictions
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ClipboardMonitorService::class.java)
            context.stopService(intent)
        }
    }

    private var clipboardManager: ClipboardManager? = null

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        checkClipboardAndProcess()
    }

    override fun onCreate() {
        super.onCreate()
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
        try {
            startForeground(NOTIFICATION_ID, buildForegroundNotification())
        } catch (_: Exception) {
            // Guard against Android 14+ ForegroundServiceStartNotAllowedException
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SAVE_CLIPBOARD) {
            checkClipboardAndProcess()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkClipboardAndProcess() {
        val clip = clipboardManager?.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0)?.coerceToText(this)?.toString() ?: return

        val repository = BookmarkRepository.getInstance(applicationContext)
        if (!repository.shouldProcessClipboardText(text)) return
        if (repository.extractFirstUrl(text) != null) {
            repository.markClipboardTextProcessed(text)
            repository.saveSharedUrlInBackground(
                appContext = applicationContext,
                rawText = text,
                fallbackTitle = null,
                showNotification = true
            )
        }
    }

    private fun buildForegroundNotification(): android.app.Notification {
        val captureIntent = Intent(this, ClipboardCaptureActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val capturePendingIntent = PendingIntent.getActivity(
            this,
            10,
            captureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actionPendingIntent = PendingIntent.getActivity(
            this,
            11,
            captureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, WdLinksApp.CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentTitle("wdLinks · Copiar Portapapeles ON")
            .setContentText("Escuchando URLs · Toca para capturar el portapapeles")
            .setOngoing(true)
            .setContentIntent(capturePendingIntent)
            .addAction(
                android.R.drawable.ic_input_add,
                "Guardar URL copiada",
                actionPendingIntent
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
