package com.homa.sms.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun HomaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Wallpaper-derived Material You colours are opt-in: by default Homa keeps
    // its own turquoise identity and only follows the system's light/dark mode.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> HomaDarkColors
        else -> HomaLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
