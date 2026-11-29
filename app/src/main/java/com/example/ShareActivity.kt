package com.example

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.example.data.BookmarkRepository

/**
 * Transparent zero-flicker receiver for ACTION_SEND intents.
 * Saves the shared URL immediately in the background to the last opened directory
 * (or "Compartido Android" if none) and shows a confirmation notification without
 * interrupting the user's current app.
 */
class ShareActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShareIntent(intent)
        finishWithoutAnimation()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
        finishWithoutAnimation()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
            if (sharedText.isNotBlank()) {
                val repo = BookmarkRepository.getInstance(applicationContext)
                val normalized = if (repo.extractFirstUrl(sharedText) != null) {
                    sharedText
                } else if (sharedText.startsWith("www.", ignoreCase = true) ||
                    (!sharedText.contains(" ") && sharedText.contains(".") && sharedText.any { it.isLetter() })
                ) {
                    "https://$sharedText"
                } else {
                    sharedText
                }
                repo.saveSharedUrlInBackground(
                    appContext = applicationContext,
                    rawText = normalized,
                    fallbackTitle = sharedSubject,
                    showNotification = true
                )
            }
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
