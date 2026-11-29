package com.example.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.RandomAccessFile
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Diagnostic logger and main-thread watchdog.
 * - Private app-internal logging only (no passwords, tokens or external app data).
 * - Bounded log size with automatic truncation (keeps the most recent entries).
 * - UI jank and freeze detector (Watchdog on background thread).
 * - Memory & CPU diagnostic metrics.
 * - Uncaught exception handler without preventing normal crash or hiding exceptions.
 */
object AppDiagnostics {

    private const val TAG = "AppDiagnostics"
    private const val PREFS_NAME = "wdlinks_diagnostics_prefs"
    private const val KEY_ENABLED = "diagnostics_logging_enabled"
    private const val LOG_FILE_NAME = "wdlinks_diagnostics.log"
    private const val MAX_LOG_BYTES = 512 * 1024L // 512 KB max file size
    private const val TRUNCATE_TARGET_BYTES = 300 * 1024L // Keep newest ~300 KB when exceeding limit

    // Main thread watchdog settings
    private const val WATCHDOG_CHECK_INTERVAL_MS = 1000L
    private const val JANK_THRESHOLD_MS = 700L // Report main-thread blockage > 700ms

    @Volatile
    private var appContext: Context? = null

    private val _isLoggingEnabled = MutableStateFlow(false)
    val isLoggingEnabled: StateFlow<Boolean> = _isLoggingEnabled.asStateFlow()

    private val _currentActiveScreen = MutableStateFlow("Inicio")
    val currentActiveScreen: StateFlow<String> = _currentActiveScreen.asStateFlow()

    private val isInitialized = AtomicBoolean(false)
    private val isWatchdogRunning = AtomicBoolean(false)

    // Watchdog state
    private val mainThreadHandler = Handler(Looper.getMainLooper())
    private val lastMainHeartbeat = AtomicLong(System.currentTimeMillis())
    private val lastReportedFreezeTime = AtomicLong(0L)
    private var watchdogThread: Thread? = null

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val fileLock = Any()

    fun init(context: Context) {
        if (!isInitialized.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app

        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        _isLoggingEnabled.value = enabled

        // Setup uncaught exception handler (crash logging without swallowing the original exception)
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                if (_isLoggingEnabled.value) {
                    logCritical(
                        category = "UNCAUGHT_EXCEPTION",
                        message = "Excepción no capturada en hilo '${thread.name}': ${throwable.javaClass.simpleName} - ${throwable.message}",
                        throwable = throwable
                    )
                }
            } catch (_: Throwable) {
                // Ignore any error in logging during crash
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }

        if (enabled) {
            startWatchdog()
            log("DIAGNOSTICS", "Registro de diagnóstico iniciado (App arrancada)")
        }
    }

    fun setLoggingEnabled(enabled: Boolean) {
        val app = appContext ?: return
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _isLoggingEnabled.value = enabled

        if (enabled) {
            startWatchdog()
            log("DIAGNOSTICS", "Logs habilitados por el usuario")
        } else {
            stopWatchdog()
        }
    }

    fun setActiveScreen(screenName: String) {
        _currentActiveScreen.value = screenName
    }

    fun log(category: String, message: String) {
        if (!_isLoggingEnabled.value) return
        writeEntry(level = "INFO", category = category, message = sanitize(message), throwable = null)
    }

    fun logWarning(category: String, message: String) {
        if (!_isLoggingEnabled.value) return
        writeEntry(level = "WARN", category = category, message = sanitize(message), throwable = null)
    }

    fun logError(category: String, message: String, throwable: Throwable? = null) {
        if (!_isLoggingEnabled.value) return
        writeEntry(level = "ERROR", category = category, message = sanitize(message), throwable = throwable)
    }

    private fun logCritical(category: String, message: String, throwable: Throwable? = null) {
        writeEntry(level = "CRITICAL", category = category, message = sanitize(message), throwable = throwable)
    }

    /**
     * Start/End timing trace for critical UI or data operations.
     */
    fun <T> trace(operationName: String, category: String = "TRACE", block: () -> T): T {
        if (!_isLoggingEnabled.value) return block()
        val start = System.currentTimeMillis()
        log(category, "INICIO: $operationName [Pantalla: ${_currentActiveScreen.value}]")
        return try {
            val result = block()
            val duration = System.currentTimeMillis() - start
            val level = if (duration > 300) "WARN" else "INFO"
            if (level == "WARN") {
                logWarning(category, "FIN: $operationName completado en ${duration}ms (lento)")
            } else {
                log(category, "FIN: $operationName completado en ${duration}ms")
            }
            result
        } catch (e: Throwable) {
            val duration = System.currentTimeMillis() - start
            logError(category, "ERROR: $operationName falló tras ${duration}ms: ${e.message}", e)
            throw e
        }
    }

    /**
     * Measures memory & process metrics and logs them if usage is high or requested.
     */
    fun logSystemMetrics(tag: String = "METRICS") {
        if (!_isLoggingEnabled.value) return
        val app = appContext ?: return
        try {
            val runtime = Runtime.getRuntime()
            val usedMem = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
            val maxMem = runtime.maxMemory() / (1024 * 1024)
            val percentUsed = (usedMem * 100) / maxMem.coerceAtLeast(1)

            val actManager = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            actManager?.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024 * 1024)
            val lowMem = memInfo.lowMemory

            val msg = "RAM App: ${usedMem}MB / ${maxMem}MB (${percentUsed}%) | Disp Sistema: ${availMb}MB | LowMemory: $lowMem"
            if (percentUsed > 80 || lowMem) {
                logWarning(tag, "Alerta de alta memoria: $msg")
            } else {
                log(tag, msg)
            }
        } catch (_: Throwable) {}
    }

    private fun startWatchdog() {
        if (isWatchdogRunning.compareAndSet(false, true)) {
            lastMainHeartbeat.set(System.currentTimeMillis())

            watchdogThread = Thread({
                while (isWatchdogRunning.get()) {
                    try {
                        val beforePost = System.currentTimeMillis()
                        // Post a heartbeat to the main thread looper
                        mainThreadHandler.post {
                            lastMainHeartbeat.set(System.currentTimeMillis())
                        }

                        Thread.sleep(WATCHDOG_CHECK_INTERVAL_MS)

                        val now = System.currentTimeMillis()
                        val lastHb = lastMainHeartbeat.get()
                        val blockedDuration = now - lastHb

                        if (blockedDuration >= JANK_THRESHOLD_MS) {
                            // Check if we haven't already reported this specific freeze recently (avoid spam)
                            val lastReported = lastReportedFreezeTime.get()
                            if (now - lastReported > 2000L) {
                                lastReportedFreezeTime.set(now)
                                reportMainThreadFreeze(blockedDuration)
                            }
                        }
                    } catch (_: InterruptedException) {
                        break
                    } catch (_: Throwable) {}
                }
            }, "WdLinks-Watchdog").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
                start()
            }
        }
    }

    private fun stopWatchdog() {
        isWatchdogRunning.set(false)
        watchdogThread?.interrupt()
        watchdogThread = null
    }

    private fun reportMainThreadFreeze(blockedDurationMs: Long) {
        try {
            val mainLooperThread = Looper.getMainLooper().thread
            val stack = mainLooperThread.stackTrace

            val sb = java.lang.StringBuilder()
            sb.append("BLOQUEO DEL HILO PRINCIPAL DETECTADO (${blockedDurationMs}ms)\n")
            sb.append("Pantalla Activa: ").append(_currentActiveScreen.value).append("\n")

            // Append memory diagnostic
            val runtime = Runtime.getRuntime()
            val usedMem = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
            val maxMem = runtime.maxMemory() / (1024 * 1024)
            sb.append("Memoria: ").append(usedMem).append("MB/").append(maxMem).append("MB\n")

            sb.append("Stack trace del hilo principal en el momento del bloqueo:\n")
            val maxLines = 15.coerceAtMost(stack.size)
            for (i in 0 until maxLines) {
                sb.append("  at ").append(stack[i].toString()).append("\n")
            }

            writeEntry(
                level = "WARN",
                category = "UI_FREEZE_WATCHDOG",
                message = sb.toString().trimEnd(),
                throwable = null
            )
        } catch (_: Throwable) {}
    }

    private fun writeEntry(level: String, category: String, message: String, throwable: Throwable?) {
        val app = appContext ?: return
        val timestamp = synchronized(dateFormat) { dateFormat.format(Date()) }

        val sb = java.lang.StringBuilder()
        sb.append("[").append(timestamp).append("] ")
        sb.append("[").append(level).append("] ")
        sb.append("[").append(category).append("] ")
        sb.append("[Pantalla: ").append(_currentActiveScreen.value).append("] ")
        sb.append(message).append("\n")

        if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val sanitizedTrace = sanitize(sw.toString().trimEnd())
            sb.append("StackTrace: ").append(sanitizedTrace).append("\n")
        }

        val logLine = sb.toString()

        synchronized(fileLock) {
            try {
                val logFile = File(app.filesDir, LOG_FILE_NAME)
                if (logFile.exists() && logFile.length() > MAX_LOG_BYTES) {
                    truncateLogFile(logFile)
                }
                logFile.appendText(logLine, Charsets.UTF_8)
            } catch (e: Throwable) {
                Log.e(TAG, "Failed writing diagnostic log entry", e)
            }
        }
    }

    private fun truncateLogFile(file: File) {
        try {
            if (!file.exists() || file.length() <= TRUNCATE_TARGET_BYTES) return
            RandomAccessFile(file, "r").use { raf ->
                val fileLength = raf.length()
                val skip = (fileLength - TRUNCATE_TARGET_BYTES).coerceAtLeast(0L)
                if (skip <= 0L) return

                raf.seek(skip)
                // Advance to next newline byte so we don't split a UTF-8 char or log line
                var b = raf.read()
                while (b != -1 && b != '\n'.code) {
                    b = raf.read()
                }

                val remainingLength = (fileLength - raf.filePointer).toInt()
                val remainingBytes = if (remainingLength > 0) {
                    ByteArray(remainingLength).also { raf.readFully(it) }
                } else {
                    // Single entry exceeded TRUNCATE_TARGET_BYTES: retain tail safely
                    val fallbackStart = (fileLength - (TRUNCATE_TARGET_BYTES / 2)).coerceAtLeast(0L)
                    raf.seek(fallbackStart)
                    ByteArray((fileLength - fallbackStart).toInt()).also { raf.readFully(it) }
                }

                val header = "[... Registros anteriores truncados automáticamente por límite de tamaño ...]\n"
                file.writeBytes(header.toByteArray(Charsets.UTF_8) + remainingBytes)
            }
        } catch (_: Throwable) {
            // If truncation fails, delete safely
            try { file.delete() } catch (_: Throwable) {}
        }
    }

    fun getLogFileSizeBytes(): Long {
        val app = appContext ?: return 0L
        synchronized(fileLock) {
            val file = File(app.filesDir, LOG_FILE_NAME)
            return if (file.exists()) file.length() else 0L
        }
    }

    fun getLogs(): String {
        val app = appContext ?: return ""
        synchronized(fileLock) {
            val file = File(app.filesDir, LOG_FILE_NAME)
            return if (file.exists() && file.length() > 0) {
                try {
                    file.readText(Charsets.UTF_8)
                } catch (e: Exception) {
                    "Error leyendo logs: ${e.message}"
                }
            } else {
                ""
            }
        }
    }

    fun clearLogs(): Boolean {
        val app = appContext ?: return false
        synchronized(fileLock) {
            val file = File(app.filesDir, LOG_FILE_NAME)
            return try {
                if (file.exists()) {
                    file.delete()
                } else {
                    true
                }
            } catch (e: Exception) {
                false
            }
        }
    }

    /**
     * Sanitizes strings to prevent sensitive data leaks (passwords, tokens, credentials, personal data).
     */
    internal fun sanitize(input: String): String {
        return input
            .replace(Regex("(?i)(https?://)([^:@/\\s]+):([^@/\\s]+)@"), "$1***:***@")
            .replace(Regex("(?i)(password|passphrase|pass|token|secret|salt|cookie|webdav_pass)\\s*=\\s*[^,\\s&;]+"), "$1=***")
            .replace(Regex("(?i)\"(password|passphrase|pass|token|secret|username|user|email)\"\\s*:\\s*\"[^\"]*\""), "\"$1\":\"***\"")
            .replace(Regex("(?i)auth(?:orization)?\\s*:\\s*Basic\\s+[^\\s]+"), "Authorization: Basic ***")
            .replace(Regex("(?i)auth(?:orization)?\\s*:\\s*Bearer\\s+[^\\s]+"), "Authorization: Bearer ***")
    }
}
