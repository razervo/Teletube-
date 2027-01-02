package com.teletube.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.teletube.app.model.ThemePreference
import kotlin.math.abs

// TeleTube editorial dark obsidian & alabaster gallery palette (60-30-10 discipline)
val ObsidianCanvas = Color(0xFF09090D)
val ObsidianSurface = Color(0xFF121218)
val ObsidianElevated = Color(0xFF1B1B24)
val ObsidianOutline = Color(0xFF252532)
val AlabasterPrimary = Color(0xFFF5F5F7)
val PlatinumMuted = Color(0xFF9A9AA8)

// Functional semantic accents
val TeleTubeCrimson = Color(0xFFFF1A40)
val SignalGreen = Color(0xFF1DB954)
val SignalAmber = Color(0xFFF59E0B)
val SubtleSignalRose = Color(0xFFF43F5E)
val SubtleSignalIce = Color(0xFF2AABEE)

private val GalleryCanvas = Color(0xFFF7F7FA)
private val GallerySurface = Color(0xFFFFFFFF)
private val GalleryElevated = Color(0xFFECECF3)
private val GalleryOutline = Color(0xFFE1E1EC)
private val GalleryInk = Color(0xFF0B0B0F)
private val GalleryMuted = Color(0xFF60606C)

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

private val TeleTubeTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.45).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum"
    )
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
        typography = TeleTubeTypography,
        content = content
    )
}
