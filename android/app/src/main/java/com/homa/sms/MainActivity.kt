package com.homa.sms

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.homa.sms.data.MessageSync
import com.homa.sms.data.SettingsStore
import com.homa.sms.data.ThemeMode
import com.homa.sms.ui.HomaApp
import com.homa.sms.ui.RouteRequest
import com.homa.sms.ui.theme.HomaTheme
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.ContactUtils

class MainActivity : ComponentActivity() {

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.READ_SMS] == true) {
            MessageSync.requestSync(applicationContext)
        }
    }

    /**
     * A destination requested from outside the app: a tapped notification, a
     * share target, a compose intent or a launcher shortcut.
     *
     * This is navigation state rather than an "initial" value. A notification
     * tapped while the app is already running arrives in [onNewIntent], and the
     * same Activity has to navigate again. It is cleared once the navigation
     * graph has consumed it, so rotating the screen does not replay a request
     * the user has already navigated away from.
     */
    private var request by mutableStateOf<RouteRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // On a restart the navigation state is restored, so the launch intent
        // must not be replayed.
        if (savedInstanceState == null) {
            request = RouteRequest.from(intent)
        }

        setContent {
            val settings by SettingsStore.get(applicationContext).settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            HomaTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.wallpaperColors,
            ) {
                LaunchedEffect(Unit) {
                    val missing = AppPermissions.startupGroups(applicationContext)
                    if (missing.isNotEmpty()) {
                        requestPermissions.launch(
                            missing
                                .flatMap(AppPermissions::groupPermissions)
                                .toTypedArray()
                        )
                    }
                }
                HomaApp(
                    request = request,
                    onRequestHandled = { request = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A permission granted from the dialog or app settings can make an
        // earlier "no such contact" lookup wrong; refresh only when it changed.
        ContactUtils.refreshIfContactsPermissionChanged(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request = RouteRequest.from(intent)
    }
}
