package com.homa.sms.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Branded fallback palette for devices without Material You (API < 31) and for
 * experiments where [HomaTheme] is asked to ignore dynamic color. On Android 12+
 * the system dynamic scheme takes over, so only the accent hue here needs to
 * stay close to the brand.
 *
 * The tones follow the Material 3 tonal steps, which keeps body text at or
 * above 4.5:1 contrast in both modes.
 */
internal val HomaLightColors = lightColorScheme(
    primary = Color(0xFF2E6B5E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEE7),
    onPrimaryContainer = Color(0xFF0F2E27),
    secondary = Color(0xFF4A6360),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E2),
    onSecondaryContainer = Color(0xFF051F1C),
    tertiary = Color(0xFF416179),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC8E6FF),
    onTertiaryContainer = Color(0xFF001E30),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAFDFB),
    onBackground = Color(0xFF191C1B),
    surface = Color(0xFFFAFDFB),
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFDAE5E1),
    onSurfaceVariant = Color(0xFF3F4946),
    surfaceTint = Color(0xFF2E6B5E),
    inverseSurface = Color(0xFF2E312F),
    inverseOnSurface = Color(0xFFEFF1EF),
    inversePrimary = Color(0xFF9BD3C4),
    outline = Color(0xFF6F7976),
    outlineVariant = Color(0xFFBEC9C5),
    scrim = Color.Black,
    surfaceBright = Color(0xFFFAFDFB),
    surfaceDim = Color(0xFFD9DEDC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F9F7),
    surfaceContainer = Color(0xFFEEF4F2),
    surfaceContainerHigh = Color(0xFFE8EEEC),
    surfaceContainerHighest = Color(0xFFE2E9E6),
)

internal val HomaDarkColors = darkColorScheme(
    primary = Color(0xFF9BD3C4),
    onPrimary = Color(0xFF0F2E27),
    primaryContainer = Color(0xFF244A40),
    onPrimaryContainer = Color(0xFFD6EEE7),
    secondary = Color(0xFFB2C6C2),
    onSecondary = Color(0xFF1C3532),
    secondaryContainer = Color(0xFF324B48),
    onSecondaryContainer = Color(0xFFCCE8E2),
    tertiary = Color(0xFFA9CBE8),
    onTertiary = Color(0xFF103349),
    tertiaryContainer = Color(0xFF294A60),
    onTertiaryContainer = Color(0xFFC8E6FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101413),
    onBackground = Color(0xFFE0E3E1),
    surface = Color(0xFF101413),
    onSurface = Color(0xFFE0E3E1),
    surfaceVariant = Color(0xFF3F4946),
    onSurfaceVariant = Color(0xFFBEC9C5),
    surfaceTint = Color(0xFF9BD3C4),
    inverseSurface = Color(0xFFE0E3E1),
    inverseOnSurface = Color(0xFF2E312F),
    inversePrimary = Color(0xFF2E6B5E),
    outline = Color(0xFF889390),
    outlineVariant = Color(0xFF3F4946),
    scrim = Color.Black,
    surfaceBright = Color(0xFF363B39),
    surfaceDim = Color(0xFF101413),
    surfaceContainerLowest = Color(0xFF0B0F0E),
    surfaceContainerLow = Color(0xFF181D1B),
    surfaceContainer = Color(0xFF1C211F),
    surfaceContainerHigh = Color(0xFF272D2A),
    surfaceContainerHighest = Color(0xFF323835),
)

/** Monogram backgrounds for contacts that have no photo. */
val HomaAvatarColors = listOf(
    Color(0xFF2E6B5E),
    Color(0xFF4F6D9E),
    Color(0xFF9A5C7A),
    Color(0xFF8A6A3C),
    Color(0xFF5A6B4F),
)
