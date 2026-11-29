package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = LightSurface,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkSecondary,
    onSecondary = LightSurface,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkSecondary,
    tertiary = DarkTertiary,
    error = RedAccentDark,
    onError = Color.White,
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorderSolid
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightPrimary,
    secondary = LightSecondary,
    onSecondary = LightSurface,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightSecondary,
    tertiary = LightTertiary,
    error = RedAccent,
    onError = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextMuted,
    outline = LightBorder,
    outlineVariant = LightBorderSolid
)

val LocalAppFontSize = compositionLocalOf { 15 }
val LocalAppIconSize = compositionLocalOf { 22 }

private fun getThemePrimaryColor(themeColor: String, isDark: Boolean): Pair<Color, Color> {
    return when (themeColor.lowercase()) {
        "teal" -> if (isDark) Color(0xFF38BDF8) to Color(0x2E38BDF8) else Color(0xFF0EA5E9) to Color(0x1F0EA5E9)
        "green" -> if (isDark) Color(0xFF34D399) to Color(0x2E34D399) else Color(0xFF10B981) to Color(0x1F10B981)
        "purple" -> if (isDark) Color(0xFFA78BFA) to Color(0x2EA78BFA) else Color(0xFF8B5CF6) to Color(0x1F8B5CF6)
        "orange" -> if (isDark) Color(0xFFFB923C) to Color(0x2EFB923C) else Color(0xFFF97316) to Color(0x1FF97316)
        "red" -> if (isDark) Color(0xFFFF4D6D) to Color(0x2EFF4D6D) else Color(0xFFE5384F) to Color(0x1FE5384F)
        "graphite" -> if (isDark) Color(0xFF94A3B8) to Color(0x2E94A3B8) else Color(0xFF475569) to Color(0x1F475569)
        else -> if (isDark) DarkPrimary to DarkPrimaryContainer else LightPrimary to LightPrimaryContainer
    }
}

@Composable
fun WdLinksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeColor: String = "blue",
    amoledDark: Boolean = false,
    fontSizePx: Int = 15,
    iconSizeDp: Int = 22,
    content: @Composable () -> Unit
) {
    val (primaryColor, primaryContainerColor) = getThemePrimaryColor(themeColor, darkTheme)

    val colorScheme = if (darkTheme) {
        DarkColorScheme.copy(
            primary = primaryColor,
            primaryContainer = primaryContainerColor,
            onPrimaryContainer = primaryColor,
            background = if (amoledDark) Color.Black else DarkBg,
            surface = if (amoledDark) Color(0xFF101010) else DarkSurface,
            surfaceVariant = if (amoledDark) Color(0xFF1A1A1A) else DarkSurfaceSubtle
        )
    } else {
        LightColorScheme.copy(
            primary = primaryColor,
            primaryContainer = primaryContainerColor,
            onPrimaryContainer = primaryColor
        )
    }

    CompositionLocalProvider(
        LocalAppFontSize provides fontSizePx,
        LocalAppIconSize provides iconSizeDp
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
