package com.homa.sms.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Fallback palette for devices without Material You (API < 31). On newer
 * Android versions [HomaTheme] uses the system dynamic color scheme instead.
 */
internal val HomaLightColors = lightColorScheme(
    primary = Color(0xFF2E6B5E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEE7),
    onPrimaryContainer = Color(0xFF0F2E27),
    secondary = Color(0xFF4A6360),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFF0F4F2),
    onSurfaceVariant = Color(0xFF44504C),
)

internal val HomaDarkColors = darkColorScheme(
    primary = Color(0xFF9BD3C4),
    onPrimary = Color(0xFF0F2E27),
    primaryContainer = Color(0xFF244A40),
    onPrimaryContainer = Color(0xFFD6EEE7),
    secondary = Color(0xFFB2C6C2),
    surface = Color(0xFF121614),
    onSurface = Color(0xFFE4E9E7),
    surfaceVariant = Color(0xFF252D2A),
    onSurfaceVariant = Color(0xFFC2CCC8),
)

/** Monogram backgrounds for contacts that have no photo. */
val HomaAvatarColors = listOf(
    Color(0xFF2E6B5E),
    Color(0xFF4F6D9E),
    Color(0xFF9A5C7A),
    Color(0xFF8A6A3C),
    Color(0xFF5A6B4F),
)
