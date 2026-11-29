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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.homa.sms.data.MessageSync
import com.homa.sms.data.SettingsStore
import com.homa.sms.data.ThemeMode
import com.homa.sms.ui.HomaApp
import com.homa.sms.ui.theme.HomaTheme
import com.homa.sms.util.AppPermissions

class MainActivity : ComponentActivity() {

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.READ_SMS] == true) {
            MessageSync.requestSync(applicationContext)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialAddress = intent.getStringExtra("address")
        val initialThreadId = intent.getLongExtra("threadId", -1L)
        val initialAddresses = intent.getStringArrayListExtra("addresses").orEmpty()
        val initialBody = intent.getStringExtra("body")
        val initialShortcut = intent.getStringExtra("homaShortcut")

        setContent {
            val settings by SettingsStore.get(applicationContext).settings.collectAsState()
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
                    initialAddress = initialAddress,
                    initialThreadId = initialThreadId,
                    initialAddresses = initialAddresses,
                    initialBody = initialBody,
                    initialShortcut = initialShortcut,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }
}
