package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.diagnostics.AppDiagnostics
import com.example.model.ConfigJsonCodec
import com.example.model.WebDavConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfigAndDiagnosticsTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        AppDiagnostics.init(context)
        AppDiagnostics.setLoggingEnabled(false)
        AppDiagnostics.clearLogs()
    }

    @Test
    fun `export and import config json preserves names values and types`() {
        val original = WebDavConfig(
            baseUrl = "https://cloud.example.com/dav/links/",
            username = "ana",
            password = "secret-password",
            activeFile = "work.html",
            autoUpload = false,
            proxyType = "allorigins_remote",
            proxyUrl = "https://custom.proxy/raw?url=",
            useProxy = true,
            openWithNewPipe = true,
            clipboardMonitorEnabled = true,
            sortMode = "stars",
            viewMode = "articles",
            openInPrivateMode = true,
            pinnedFiles = listOf("bookmarks.html", "work.html"),
            isDarkMode = true,
            fontSizePx = 18,
            iconSizeDp = 26,
            themeColor = "teal",
            amoledDark = true,
            calendarMode = "clicks"
        )

        val exported = ConfigJsonCodec.exportToJson(original, diagnosticsLoggingEnabled = true)
        assertTrue(exported.contains("\"fontSizePx\": 18"))
        assertTrue(exported.contains("\"autoUpload\": false"))
        assertTrue(exported.contains("\"isDarkMode\": true"))
        assertTrue(exported.contains("\"diagnosticsLoggingEnabled\": true"))

        val result = ConfigJsonCodec.importFromJson(exported, WebDavConfig())
        assertTrue(result.isSuccess)
        val imported = result.getOrThrow()
        assertEquals(original, imported.config)
        assertEquals(true, imported.diagnosticsLoggingEnabled)
    }

    @Test
    fun `export and import preserves null isDarkMode`() {
        val original = WebDavConfig(isDarkMode = null)
        val exported = ConfigJsonCodec.exportToJson(original, diagnosticsLoggingEnabled = false)
        assertTrue(exported.contains("\"isDarkMode\": null"))

        val imported = ConfigJsonCodec.importFromJson(exported, WebDavConfig(isDarkMode = true)).getOrThrow()
        assertNull(imported.config.isDarkMode)
        assertEquals(false, imported.diagnosticsLoggingEnabled)
    }

    @Test
    fun `import rejects invalid syntax unknown keys and mismatched types`() {
        val current = WebDavConfig(baseUrl = "https://keep.me/dav/", fontSizePx = 17, autoUpload = false)

        // Malformed JSON
        assertTrue(ConfigJsonCodec.importFromJson("{bad json", current).isFailure)
        // Non-object root
        assertTrue(ConfigJsonCodec.importFromJson("[1, 2, 3]", current).isFailure)
        // Empty JSON object
        assertTrue(ConfigJsonCodec.importFromJson("{}", current).isFailure)
        // Unknown key
        assertTrue(ConfigJsonCodec.importFromJson("{\"unknownParam\": 123}", current).isFailure)
        // Wrong type for Boolean
        assertTrue(ConfigJsonCodec.importFromJson("{\"autoUpload\": \"true\"}", current).isFailure)
        // Wrong type for Int (string and decimal)
        assertTrue(ConfigJsonCodec.importFromJson("{\"fontSizePx\": \"18\"}", current).isFailure)
        assertTrue(ConfigJsonCodec.importFromJson("{\"fontSizePx\": 18.5}", current).isFailure)
        // Out of range Int
        assertTrue(ConfigJsonCodec.importFromJson("{\"fontSizePx\": 120}", current).isFailure)
        // Wrong type for pinnedFiles
        assertTrue(ConfigJsonCodec.importFromJson("{\"pinnedFiles\": \"bookmarks.html\"}", current).isFailure)
        // Incompatible enum value
        assertTrue(ConfigJsonCodec.importFromJson("{\"viewMode\": \"grid_3d\"}", current).isFailure)

        // Ensure original config remained intact in caller
        assertEquals("https://keep.me/dav/", current.baseUrl)
        assertEquals(17, current.fontSizePx)
        assertFalse(current.autoUpload)
    }

    @Test
    fun `diagnostics defaults to disabled and writes nothing when off`() {
        val prefs = context.getSharedPreferences("wdlinks_diagnostics_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertFalse(AppDiagnostics.isLoggingEnabled.value)

        AppDiagnostics.log("TEST", "Should not be written")
        AppDiagnostics.logError("TEST", "Error should not be written", IllegalStateException("nope"))
        assertEquals("", AppDiagnostics.getLogs())
        assertEquals(0L, AppDiagnostics.getLogFileSizeBytes())
    }

    @Test
    fun `diagnostics logs sanitized errors and clears cleanly`() {
        AppDiagnostics.setLoggingEnabled(true)
        assertTrue(AppDiagnostics.isLoggingEnabled.value)

        AppDiagnostics.logError(
            "WEBDAV",
            "Fallo conectando a https://alice:supersecret@dav.example.com/ con token=abc123",
            RuntimeException("Auth failed password=myPass99")
        )

        val logs = AppDiagnostics.getLogs()
        assertTrue(logs.contains("[ERROR] [WEBDAV]"))
        assertTrue(logs.contains("StackTrace:"))
        assertTrue(logs.contains("https://***:***@dav.example.com/"))
        assertFalse(logs.contains("supersecret"))
        assertFalse(logs.contains("abc123"))
        assertFalse(logs.contains("myPass99"))
        assertTrue(AppDiagnostics.getLogFileSizeBytes() > 0L)

        // Disabling stops writing but preserves existing file until cleared
        AppDiagnostics.setLoggingEnabled(false)
        val sizeBefore = AppDiagnostics.getLogFileSizeBytes()
        AppDiagnostics.log("TEST", "Ignored while disabled")
        assertEquals(sizeBefore, AppDiagnostics.getLogFileSizeBytes())

        // Clearing deletes log file completely
        assertTrue(AppDiagnostics.clearLogs())
        assertEquals("", AppDiagnostics.getLogs())
        assertEquals(0L, AppDiagnostics.getLogFileSizeBytes())
    }

    @Test
    fun `diagnostics bounds file size and keeps recent records`() {
        AppDiagnostics.setLoggingEnabled(true)
        val chunk = "X".repeat(2048)
        for (i in 1..320) {
            AppDiagnostics.log("BULK", "Entry-$i $chunk")
        }
        val size = AppDiagnostics.getLogFileSizeBytes()
        assertTrue("Expected bounded size <= 540KB, got $size", size <= 540 * 1024L)
        val logs = AppDiagnostics.getLogs()
        assertNotNull(logs)
        assertTrue(logs.contains("Entry-320"))
        assertTrue(logs.contains("Registros anteriores truncados"))
    }
}
