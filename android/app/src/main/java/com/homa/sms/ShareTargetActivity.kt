package com.homa.sms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Receives plain-text shares and the direct-share targets published by
 * [ShareTargets]. It never draws anything: it forwards the text and (for a
 * direct share) the recipient address to [MainActivity], which opens the
 * conversation composer with the draft already filled in.
 */
class ShareTargetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        val address = intent?.getStringExtra(EXTRA_ADDRESS)
            ?: intent?.getStringExtra(Intent.EXTRA_PHONE_NUMBER)
        // Some apps send a URL in EXTRA_TEXT and put the subject in the title.
        val body = shared?.takeIf { it.isNotBlank() }

        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!address.isNullOrBlank()) putExtra("address", address.trim())
            if (body != null) putExtra("body", body)
        }
        startActivity(open)
        finish()
    }

    companion object {
        /** Extra used by direct-share shortcuts to preselect the recipient. */
        const val EXTRA_ADDRESS = "share_address"

        /**
         * Category declared in res/xml/shortcuts.xml and on the activity's
         * second intent filter; it is what makes the shortcut a share target.
         */
        const val SHARE_CATEGORY = "com.homa.sms.SHARE_CONTACT"
    }
}
