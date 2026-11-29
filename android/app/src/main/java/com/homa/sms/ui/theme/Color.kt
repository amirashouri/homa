package com.homa.sms.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Branded palette built from the launcher icon's turquoise (`#0A7980`). It is
 * used whenever the wallpaper-colour option is off, which is the default, so
 * the app keeps its own identity on every Android version.
 *
 * The tones follow the Material 3 tonal steps, which keeps body text at or
 * above 4.5:1 contrast in both modes.
 */
internal val HomaLightColors = lightColorScheme(
    primary = Color(0xFF006A71),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF1F7),
    onPrimaryContainer = Color(0xFF002021),
    secondary = Color(0xFF4A6365),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE7E9),
    onSecondaryContainer = Color(0xFF051F20),
    tertiary = Color(0xFF3F6560),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC1ECE4),
    onTertiaryContainer = Color(0xFF00201C),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFAFDFD),
    onBackground = Color(0xFF191C1C),
    surface = Color(0xFFFAFDFD),
    onSurface = Color(0xFF191C1C),
    surfaceVariant = Color(0xFFD9E4E4),
    onSurfaceVariant = Color(0xFF3F4949),
    surfaceTint = Color(0xFF006A71),
    inverseSurface = Color(0xFF2E3131),
    inverseOnSurface = Color(0xFFEFF1F1),
    inversePrimary = Color(0xFF7ADBE1),
    outline = Color(0xFF6F7979),
    outlineVariant = Color(0xFFBEC9C9),
    scrim = Color.Black,
    surfaceBright = Color(0xFFFAFDFD),
    surfaceDim = Color(0xFFD8DEDE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F9F9),
    surfaceContainer = Color(0xFFEEF4F4),
    surfaceContainerHigh = Color(0xFFE8EEEE),
    surfaceContainerHighest = Color(0xFFE2E9E9),
)

internal val HomaDarkColors = darkColorScheme(
    primary = Color(0xFF7ADBE1),
    onPrimary = Color(0xFF00363A),
    primaryContainer = Color(0xFF004F55),
    onPrimaryContainer = Color(0xFF9CF1F7),
    secondary = Color(0xFFB1CBCB),
    onSecondary = Color(0xFF1C3536),
    secondaryContainer = Color(0xFF324B4C),
    onSecondaryContainer = Color(0xFFCCE7E9),
    tertiary = Color(0xFFA5CCC7),
    onTertiary = Color(0xFF0E3733),
    tertiaryContainer = Color(0xFF24504B),
    onTertiaryContainer = Color(0xFFC1ECE4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101414),
    onBackground = Color(0xFFE0E3E3),
    surface = Color(0xFF101414),
    onSurface = Color(0xFFE0E3E3),
    surfaceVariant = Color(0xFF3F4949),
    onSurfaceVariant = Color(0xFFBEC9C9),
    surfaceTint = Color(0xFF7ADBE1),
    inverseSurface = Color(0xFFE0E3E3),
    inverseOnSurface = Color(0xFF2E3131),
    inversePrimary = Color(0xFF006A71),
    outline = Color(0xFF889393),
    outlineVariant = Color(0xFF3F4949),
    scrim = Color.Black,
    surfaceBright = Color(0xFF363B3B),
    surfaceDim = Color(0xFF101414),
    surfaceContainerLowest = Color(0xFF0B0F0F),
    surfaceContainerLow = Color(0xFF181D1D),
    surfaceContainer = Color(0xFF1C2121),
    surfaceContainerHigh = Color(0xFF272D2D),
    surfaceContainerHighest = Color(0xFF323838),
)

/** Monogram backgrounds for contacts that have no photo. */
val HomaAvatarColors = listOf(
    Color(0xFF0A7980),
    Color(0xFF4F6D9E),
    Color(0xFF9A5C7A),
    Color(0xFF8A6A3C),
    Color(0xFF5A6B4F),
)
