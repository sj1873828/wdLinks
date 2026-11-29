package com.example.service

import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.data.BookmarkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ClipboardMonitorService.ACTION_SAVE_CLIPBOARD) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = clipboard?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0)?.coerceToText(context)?.toString() ?: return
                val repository = BookmarkRepository.getInstance(context)
                if (repository.extractFirstUrl(text) == null) return
                repository.markClipboardTextProcessed(text)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val saved = repository.saveSharedUrl(text)
                        if (saved != null) {
                            NotificationHelper.showSavedLinkNotification(
                                context = context.applicationContext,
                                title = saved.item.title,
                                url = saved.item.url,
                                folderId = saved.folderId,
                                folderTitle = saved.folderTitle
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
