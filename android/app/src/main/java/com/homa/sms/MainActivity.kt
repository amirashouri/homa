package com.homa.sms

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import com.homa.sms.data.MessageSync
import com.homa.sms.ui.HomaApp
import com.homa.sms.ui.theme.HomaTheme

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

        setContent {
            HomaTheme {
                LaunchedEffect(Unit) {
                    requestPermissions.launch(
                        arrayOf(
                            Manifest.permission.READ_SMS,
                            Manifest.permission.RECEIVE_SMS,
                            Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_CONTACTS,
                            Manifest.permission.POST_NOTIFICATIONS,
                        )
                    )
                }
                HomaApp(
                    initialAddress = initialAddress,
                    initialThreadId = initialThreadId,
                )
            }
        }
    }
}
