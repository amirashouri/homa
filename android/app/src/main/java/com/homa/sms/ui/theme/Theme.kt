package com.homa.sms.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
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

private val DarkColors = darkColorScheme(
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

@Composable
fun HomaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
