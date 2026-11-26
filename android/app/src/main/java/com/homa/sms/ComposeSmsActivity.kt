package com.homa.sms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/** ROLE_SMS component 3: handles ACTION_SEND / ACTION_SENDTO for sms: and mms: URIs. */
class ComposeSmsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val address = when (intent?.action) {
            Intent.ACTION_SENDTO -> intent.data?.schemeSpecificPart
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)
                ?: intent.data?.schemeSpecificPart
            else -> null
        }?.takeIf { it.isNotBlank() }

        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (address != null) putExtra("address", address)
        }
        startActivity(open)
        finish()
    }
}
