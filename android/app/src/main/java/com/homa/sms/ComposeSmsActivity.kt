package com.homa.sms

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity

/** ROLE_SMS component 3: handles ACTION_SEND / ACTION_SENDTO for sms: and mms: URIs. */
class ComposeSmsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        val addresses = when (intent?.action) {
            Intent.ACTION_SENDTO -> recipientsFrom(data)
            Intent.ACTION_SEND -> recipientsFrom(
                intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)?.let(Uri::parse)
                    ?: data
            )
            else -> emptyList()
        }
        val body = intent?.getStringExtra("sms_body")
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: data?.getQueryParameter("body")

        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            addresses.firstOrNull()?.let { putExtra("address", it) }
            putStringArrayListExtra("addresses", ArrayList(addresses))
            if (!body.isNullOrBlank()) putExtra("body", body)
        }
        startActivity(open)
        finish()
    }

    private fun recipientsFrom(uri: Uri?): List<String> {
        if (uri == null) return emptyList()
        val raw = uri.schemeSpecificPart.substringBefore('?')
        return Uri.decode(raw)
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
