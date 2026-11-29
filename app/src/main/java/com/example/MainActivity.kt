package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.MainViewModel
import com.example.ui.WdLinksScreen
import com.example.ui.theme.WdLinksTheme

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Permission result handled
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Handle shared URL if opened via Share intent
        handleIntent(intent)

        setContent {
            val config by viewModel.config.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = config.isDarkMode ?: systemDark

            WdLinksTheme(
                darkTheme = isDark,
                themeColor = config.themeColor,
                amoledDark = config.amoledDark,
                fontSizePx = config.fontSizePx,
                iconSizeDp = config.iconSizeDp
            ) {
                WdLinksScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.recordAppActive()
        if (viewModel.config.value.clipboardMonitorEnabled) {
            com.example.service.ClipboardMonitorService.startService(this)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && viewModel.config.value.clipboardMonitorEnabled) {
            viewModel.checkClipboardOnFocus(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val folderExtra = intent.getStringExtra(com.example.service.NotificationHelper.EXTRA_FOLDER_ID)
        if (!folderExtra.isNullOrBlank()) {
            viewModel.enterFolder(folderExtra)
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.saveSharedUrlAndNotify(sharedText, sharedSubject)
                finish()
            }
        }
    }
}
