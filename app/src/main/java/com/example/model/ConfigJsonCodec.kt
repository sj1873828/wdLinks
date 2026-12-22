package com.example.model

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

data class ImportedConfigResult(
    val config: WebDavConfig,
    val diagnosticsLoggingEnabled: Boolean?,
    val importedCount: Int
)

/**
 * Serializes and strictly validates user-configured app parameters in JSON format,
 * preserving parameter names, values, and JSON data types.
 */
object ConfigJsonCodec {

    private val ALLOWED_PROXY_TYPES = setOf("local", "allorigins", "allorigins_remote", "direct", "custom")
    private val ALLOWED_VIEW_MODES = setOf("list", "articles", "moodboard")
    private val ALLOWED_CALENDAR_MODES = setOf("added", "clicks")
    private val ALLOWED_THEME_COLORS = setOf("blue", "teal", "green", "purple", "orange", "red", "graphite")
    private val ALLOWED_SORT_MODES = setOf(
        "file", "stars", "clicks", "pinned_first", "recent", "recent_all", "oldest", "oldest_all", "az", "za", "relevance"
    )

    private val KNOWN_KEYS = setOf(
        "baseUrl",
        "username",
        "password",
        "activeFile",
        "autoUpload",
        "proxyType",
        "proxyUrl",
        "useProxy",
        "openWithNewPipe",
        "clipboardMonitorEnabled",
        "sortMode",
        "sortDirection",
        "viewMode",
        "openInPrivateMode",
        "pinnedFiles",
        "isDarkMode",
        "fontSizePx",
        "iconSizeDp",
        "themeColor",
        "amoledDark",
        "calendarMode",
        "diagnosticsLoggingEnabled"
    )

    fun exportToJson(
        config: WebDavConfig,
        diagnosticsLoggingEnabled: Boolean
    ): String {
        val json = JSONObject()
        json.put("baseUrl", config.baseUrl)
        json.put("username", config.username)
        json.put("password", config.password)
        json.put("activeFile", config.activeFile)
        json.put("autoUpload", config.autoUpload)
        json.put("proxyType", config.proxyType)
        json.put("proxyUrl", config.proxyUrl)
        json.put("useProxy", config.useProxy)
        json.put("openWithNewPipe", config.openWithNewPipe)
        json.put("clipboardMonitorEnabled", config.clipboardMonitorEnabled)
        json.put("sortMode", config.sortMode)
        json.put("sortDirection", config.sortDirection)
        json.put("viewMode", config.viewMode)
        json.put("openInPrivateMode", config.openInPrivateMode)

        val pinnedArray = JSONArray()
        config.pinnedFiles.forEach { pinnedArray.put(it) }
        json.put("pinnedFiles", pinnedArray)

        if (config.isDarkMode == null) {
            json.put("isDarkMode", JSONObject.NULL)
        } else {
            json.put("isDarkMode", config.isDarkMode)
        }

        json.put("fontSizePx", config.fontSizePx)
        json.put("iconSizeDp", config.iconSizeDp)
        json.put("themeColor", config.themeColor)
        json.put("amoledDark", config.amoledDark)
        json.put("calendarMode", config.calendarMode)
        json.put("diagnosticsLoggingEnabled", diagnosticsLoggingEnabled)

        return json.toString(2)
    }

    fun importFromJson(
        rawJson: String,
        currentConfig: WebDavConfig
    ): Result<ImportedConfigResult> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("El contenido JSON está vacío. Pega un JSON válido antes de importar."))
        }

        val json: JSONObject = try {
            val tokener = JSONTokener(trimmed)
            val root = tokener.nextValue()
            if (root !is JSONObject) {
                return Result.failure(IllegalArgumentException("Estructura incompatible: el JSON debe ser un objeto ({ ... })."))
            }
            if (tokener.more()) {
                val trailing = trimmed.substringAfterLast('}').trim()
                if (trailing.isNotEmpty()) {
                    return Result.failure(IllegalArgumentException("JSON inválido: hay texto inesperado después del cierre '}'."))
                }
            }
            root
        } catch (e: JSONException) {
            return Result.failure(IllegalArgumentException("JSON inválido: revisa la sintaxis (${e.message ?: "error de formato"})."))
        } catch (e: Throwable) {
            return Result.failure(IllegalArgumentException("No se pudo leer el JSON: ${e.message ?: "error inesperado"}."))
        }

        if (json.length() == 0) {
            return Result.failure(IllegalArgumentException("Estructura incompatible: el objeto JSON no contiene ningún parámetro."))
        }

        val keys = json.keys().asSequence().toList()
        for (key in keys) {
            if (!KNOWN_KEYS.contains(key)) {
                return Result.failure(
                    IllegalArgumentException("Estructura incompatible: parámetro desconocido '$key'.")
                )
            }
        }

        return try {
            val baseUrl = readString(json, "baseUrl", currentConfig.baseUrl, allowBlank = false)
            val username = readString(json, "username", currentConfig.username, allowBlank = true)
            val password = readString(json, "password", currentConfig.password, allowBlank = true)
            val activeFile = readString(json, "activeFile", currentConfig.activeFile, allowBlank = false)
            val autoUpload = readBoolean(json, "autoUpload", currentConfig.autoUpload)
            val proxyType = readString(json, "proxyType", currentConfig.proxyType, allowBlank = false)
            if (!ALLOWED_PROXY_TYPES.contains(proxyType)) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'proxyType': '$proxyType'."))
            }
            val proxyUrl = readString(json, "proxyUrl", currentConfig.proxyUrl, allowBlank = true)
            val useProxy = readBoolean(json, "useProxy", currentConfig.useProxy)
            val openWithNewPipe = readBoolean(json, "openWithNewPipe", currentConfig.openWithNewPipe)
            val clipboardMonitorEnabled = readBoolean(json, "clipboardMonitorEnabled", currentConfig.clipboardMonitorEnabled)

            val sortMode = readString(json, "sortMode", currentConfig.sortMode, allowBlank = false)
            if (!ALLOWED_SORT_MODES.contains(sortMode)) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'sortMode': '$sortMode'."))
            }

            val sortDirection = readInt(json, "sortDirection", currentConfig.sortDirection, min = -1, max = 1)
            if (sortDirection != 1 && sortDirection != -1) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'sortDirection': debe ser 1 o -1."))
            }

            val viewMode = readString(json, "viewMode", currentConfig.viewMode, allowBlank = false)
            if (!ALLOWED_VIEW_MODES.contains(viewMode)) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'viewMode': '$viewMode'."))
            }

            val openInPrivateMode = readBoolean(json, "openInPrivateMode", currentConfig.openInPrivateMode)
            val pinnedFiles = readStringList(json, "pinnedFiles", currentConfig.pinnedFiles)
            val isDarkMode = readNullableBoolean(json, "isDarkMode", currentConfig.isDarkMode)

            val fontSizePx = readInt(json, "fontSizePx", currentConfig.fontSizePx, min = 10, max = 40)
            val iconSizeDp = readInt(json, "iconSizeDp", currentConfig.iconSizeDp, min = 12, max = 60)

            val themeColor = readString(json, "themeColor", currentConfig.themeColor, allowBlank = false)
            if (!ALLOWED_THEME_COLORS.contains(themeColor)) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'themeColor': '$themeColor'."))
            }

            val amoledDark = readBoolean(json, "amoledDark", currentConfig.amoledDark)
            val calendarMode = readString(json, "calendarMode", currentConfig.calendarMode, allowBlank = false)
            if (!ALLOWED_CALENDAR_MODES.contains(calendarMode)) {
                return Result.failure(IllegalArgumentException("Valor incompatible para 'calendarMode': '$calendarMode'."))
            }

            val diagnosticsLoggingEnabled: Boolean? = if (json.has("diagnosticsLoggingEnabled")) {
                readBoolean(json, "diagnosticsLoggingEnabled", false)
            } else {
                null
            }

            val updatedConfig = currentConfig.copy(
                baseUrl = baseUrl,
                username = username,
                password = password,
                activeFile = activeFile,
                autoUpload = autoUpload,
                proxyType = proxyType,
                proxyUrl = proxyUrl,
                useProxy = useProxy,
                openWithNewPipe = openWithNewPipe,
                clipboardMonitorEnabled = clipboardMonitorEnabled,
                sortMode = sortMode,
                sortDirection = sortDirection,
                viewMode = viewMode,
                openInPrivateMode = openInPrivateMode,
                pinnedFiles = pinnedFiles,
                isDarkMode = isDarkMode,
                fontSizePx = fontSizePx,
                iconSizeDp = iconSizeDp,
                themeColor = themeColor,
                amoledDark = amoledDark,
                calendarMode = calendarMode
            )

            Result.success(
                ImportedConfigResult(
                    config = updatedConfig,
                    diagnosticsLoggingEnabled = diagnosticsLoggingEnabled,
                    importedCount = keys.size
                )
            )
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }

    private fun readString(json: JSONObject, key: String, fallback: String, allowBlank: Boolean): String {
        if (!json.has(key)) return fallback
        val raw = json.get(key)
        if (raw !is String) {
            throw IllegalArgumentException("Tipo incompatible en '$key': se esperaba texto (String).")
        }
        if (!allowBlank && raw.isBlank()) {
            throw IllegalArgumentException("El parámetro '$key' no puede estar vacío.")
        }
        return raw
    }

    private fun readBoolean(json: JSONObject, key: String, fallback: Boolean): Boolean {
        if (!json.has(key)) return fallback
        val raw = json.get(key)
        if (raw !is Boolean) {
            throw IllegalArgumentException("Tipo incompatible en '$key': se esperaba booleano (true/false).")
        }
        return raw
    }

    private fun readNullableBoolean(json: JSONObject, key: String, fallback: Boolean?): Boolean? {
        if (!json.has(key)) return fallback
        val raw = json.get(key)
        if (raw === JSONObject.NULL) return null
        if (raw !is Boolean) {
            throw IllegalArgumentException("Tipo incompatible en '$key': se esperaba booleano (true/false) o null.")
        }
        return raw
    }

    private fun readInt(json: JSONObject, key: String, fallback: Int, min: Int, max: Int): Int {
        if (!json.has(key)) return fallback
        val raw = json.get(key)
        val intVal = when (raw) {
            is Int -> raw
            is Long -> {
                if (raw < Int.MIN_VALUE || raw > Int.MAX_VALUE) {
                    throw IllegalArgumentException("Valor fuera de rango en '$key'.")
                }
                raw.toInt()
            }
            else -> throw IllegalArgumentException("Tipo incompatible en '$key': se esperaba número entero.")
        }
        if (intVal < min || intVal > max) {
            throw IllegalArgumentException("Valor fuera de rango en '$key': debe estar entre $min y $max.")
        }
        return intVal
    }

    private fun readStringList(json: JSONObject, key: String, fallback: List<String>): List<String> {
        if (!json.has(key)) return fallback
        val raw = json.get(key)
        if (raw !is JSONArray) {
            throw IllegalArgumentException("Tipo incompatible en '$key': se esperaba una lista JSON ([...]).")
        }
        val list = mutableListOf<String>()
        for (i in 0 until raw.length()) {
            val elem = raw.get(i)
            if (elem !is String || elem.isBlank()) {
                throw IllegalArgumentException("Elemento inválido en '$key'[$i]: se esperaba texto no vacío.")
            }
            list.add(elem)
        }
        return list
    }
}
