package com.example.service

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.example.data.BookmarkRepository

/**
 * Transparent short-lived activity launched when tapping the persistent
 * "Copiar Portapapeles" notification in the notification shade.
 * Gaining window focus lets Android 10+ read ClipboardManager.primaryClip reliably.
 */
class ClipboardCaptureActivity : Activity() {

    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !handled) {
            handled = true
            captureClipboard()
            finishWithoutAnimation()
        }
    }

    private fun captureClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        } else {
            ""
        }

        val repo = BookmarkRepository.getInstance(applicationContext)
        val url = repo.extractFirstUrl(text)
        if (url != null) {
            repo.markClipboardTextProcessed(text)
            repo.saveSharedUrlInBackground(
                appContext = applicationContext,
                rawText = text,
                fallbackTitle = null,
                showNotification = true
            )
        } else {
            Toast.makeText(applicationContext, "No hay ningún enlace en el portapapeles", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun finishWithoutAnimation() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }
}
