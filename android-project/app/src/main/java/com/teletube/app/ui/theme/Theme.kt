package com.teletube.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.teletube.app.model.ThemePreference

// TeleTube Monochrome Obsidian Palette
val ObsidianCanvas = Color(0xFF09090B)
val ObsidianSurface = Color(0xFF121215)
val ObsidianElevated = Color(0xFF18181C)
val ObsidianOutline = Color(0xFF232329)
val AlabasterPrimary = Color(0xFFF5F5F7)
val PlatinumMuted = Color(0xFF8A8A96)

// Subtle micro-accents only (never loud filled boxes)
val SubtleSignalRose = Color(0xFFE11D48)
val SubtleSignalIce = Color(0xFF7DD3FC)

private val GalleryCanvas = Color(0xFFFAFAFB)
private val GallerySurface = Color(0xFFFFFFFF)
private val GalleryElevated = Color(0xFFF2F2F5)
private val GalleryOutline = Color(0xFFE6E6EC)
private val GalleryInk = Color(0xFF09090B)
private val GalleryMuted = Color(0xFF686875)

private val TeleTubeDarkColors = darkColorScheme(
    primary = AlabasterPrimary,
    onPrimary = ObsidianCanvas,
    secondary = Color(0xFFD4D4D8),
    onSecondary = ObsidianCanvas,
    background = ObsidianCanvas,
    onBackground = AlabasterPrimary,
    surface = ObsidianSurface,
    onSurface = AlabasterPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = PlatinumMuted,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline
)

private val TeleTubeLightColors = lightColorScheme(
    primary = GalleryInk,
    onPrimary = Color.White,
    secondary = Color(0xFF3F3F46),
    onSecondary = Color.White,
    background = GalleryCanvas,
    onBackground = GalleryInk,
    surface = GallerySurface,
    onSurface = GalleryInk,
    surfaceVariant = GalleryElevated,
    onSurfaceVariant = GalleryMuted,
    outline = GalleryOutline,
    outlineVariant = GalleryOutline
)

@Composable
fun TeleTubeTheme(
    preference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (preference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) TeleTubeDarkColors else TeleTubeLightColors,
        content = content
    )
}
