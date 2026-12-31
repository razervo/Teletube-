package com.teletube.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.teletube.app.model.ThemePreference
import kotlin.math.abs

// TeleTube sleek dark obsidian palette with complete Light + Dark parity
val ObsidianCanvas = Color(0xFF09090D)
val ObsidianSurface = Color(0xFF121218)
val ObsidianElevated = Color(0xFF1A1A23)
val ObsidianOutline = Color(0xFF242430)
val AlabasterPrimary = Color(0xFFF5F5F7)
val PlatinumMuted = Color(0xFF9898A6)

// Functional semantic accents
val TeleTubeCrimson = Color(0xFFFF1A40)
val SignalGreen = Color(0xFF1DB954)
val SignalAmber = Color(0xFFF59E0B)
val SubtleSignalRose = Color(0xFFF43F5E)
val SubtleSignalIce = Color(0xFF38BDF8)

private val GalleryCanvas = Color(0xFFF7F7FA)
private val GallerySurface = Color(0xFFFFFFFF)
private val GalleryElevated = Color(0xFFECECF2)
private val GalleryOutline = Color(0xFFE2E2EC)
private val GalleryInk = Color(0xFF0B0B0F)
private val GalleryMuted = Color(0xFF63636E)

private val TeleTubeDarkColors = darkColorScheme(
    primary = AlabasterPrimary,
    onPrimary = ObsidianCanvas,
    secondary = SignalGreen,
    onSecondary = Color(0xFF052E16),
    tertiary = SubtleSignalIce,
    onTertiary = Color(0xFF082F49),
    background = ObsidianCanvas,
    onBackground = AlabasterPrimary,
    surface = ObsidianSurface,
    onSurface = AlabasterPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = PlatinumMuted,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
    error = SubtleSignalRose,
    onError = Color.White
)

private val TeleTubeLightColors = lightColorScheme(
    primary = GalleryInk,
    onPrimary = Color.White,
    secondary = Color(0xFF15803D),
    onSecondary = Color.White,
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = GalleryCanvas,
    onBackground = GalleryInk,
    surface = GallerySurface,
    onSurface = GalleryInk,
    surfaceVariant = GalleryElevated,
    onSurfaceVariant = GalleryMuted,
    outline = GalleryOutline,
    outlineVariant = GalleryOutline,
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val ArtworkAccentPalette = longArrayOf(
    0xFF1E3A5F, // Midnight blue
    0xFF1B4332, // Deep emerald
    0xFF4A1D3D, // Plum velvet
    0xFF3D2B1F, // Warm espresso
    0xFF2B2D42, // Slate indigo
    0xFF5C1F2B, // Burgundy wine
    0xFF134E4A, // Deep teal
    0xFF3B1E54  // Dusk violet
)

fun accentColorHexForKey(key: String): Long {
    if (key.isBlank()) return ArtworkAccentPalette[0]
    val idx = abs(key.hashCode()) % ArtworkAccentPalette.size
    return ArtworkAccentPalette[idx]
}

fun accentColorForHex(hex: Long): Color = Color(hex)

fun accentColorForKey(key: String): Color = Color(accentColorHexForKey(key))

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
