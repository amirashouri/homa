package com.homa.sms.debug

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.homa.sms.data.SettingsStore
import com.homa.sms.data.ThemeMode
import com.homa.sms.ui.theme.HomaTheme

/**
 * Debug-only console for fake SMS injection, opened from the flask action in
 * Homa's top bars. It can also be driven from adb:
 *
 * ```
 * adb shell am start -n com.homa.sms/com.homa.sms.debug.SmsTestLabActivity \
 *   --es sender 9830001234 --es body "test message" --ez auto true
 * ```
 *
 * `auto` injects immediately. The activity is declared only in
 * `src/debug/AndroidManifest.xml`, so release builds never contain it.
 */
class SmsTestLabActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mirror MainActivity: the same in-app theme choice (system/light/dark
        // and wallpaper colours) and edge-to-edge layout, so the lab's buttons,
        // surfaces and system-bar tint look like the app it is testing instead
        // of the platform's default Material theme.
        val settings = SettingsStore.get(applicationContext).settings.value
        val darkTheme = when (settings.themeMode) {
            ThemeMode.SYSTEM -> resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ) { darkTheme },
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ) { darkTheme },
        )

        val initialSender = intent.getStringExtra(EXTRA_SENDER).orEmpty()
        val initialBody = intent.getStringExtra(EXTRA_BODY).orEmpty()
        // Only auto-inject on a fresh launch, not on a configuration change.
        val autoInject = savedInstanceState == null &&
            intent.getBooleanExtra(EXTRA_AUTO, false)

        setContent {
            HomaTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.wallpaperColors,
            ) {
                SmsTestLabScreen(
                    initialSender = initialSender,
                    initialBody = initialBody,
                    autoInject = autoInject,
                    onBack = { finish() },
                )
            }
        }
    }

    private companion object {
        const val EXTRA_SENDER = "sender"
        const val EXTRA_BODY = "body"
        const val EXTRA_AUTO = "auto"
    }
}
