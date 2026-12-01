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
            ?: queryParameter(data, "body")

        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            addresses.firstOrNull()?.let { putExtra("address", it) }
            putStringArrayListExtra("addresses", ArrayList(addresses))
            // A compose intent starts a message, so it opens the compose page
            // with the recipient ready rather than the recipient's thread; the
            // thread (when there is one) is a shortcut from there.
            putExtra("compose", true)
            if (!body.isNullOrBlank()) putExtra("body", body)
        }
        startActivity(open)
        finish()
    }

    private fun recipientsFrom(uri: Uri?): List<String> {
        if (uri == null) return emptyList()
        // `sms:0912…` and `smsto:0912…` have the number in the scheme-specific
        // part; a hierarchical `sms://0912…` carries it in the authority (or the
        // path, for the `sms:///0912…` form).
        val raw = if (uri.isHierarchical) {
            uri.path.orEmpty().ifBlank { uri.authority.orEmpty() }
        } else {
            uri.schemeSpecificPart.substringBefore('?')
        }
        return Uri.decode(raw)
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /**
     * A parameter from the data URI, opaque or not.
     *
     * [Uri.getQueryParameter] throws `UnsupportedOperationException` on an
     * opaque URI, and those are exactly the ones a compose intent uses
     * (`smsto:0912…?body=hi`), so the parameters are read from the
     * scheme-specific part there instead.
     */
    private fun queryParameter(uri: Uri?, name: String): String? {
        if (uri == null) return null
        val query = if (uri.isHierarchical) {
            uri.encodedQuery
        } else {
            uri.schemeSpecificPart.substringAfter('?', "")
                .takeIf { it.isNotEmpty() }
        } ?: return null
        return query.split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && Uri.decode(it[0]) == name }
            ?.let { Uri.decode(it[1]) }
    }
}
