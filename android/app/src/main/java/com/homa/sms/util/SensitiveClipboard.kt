package com.homa.sms.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/** Clipboard writes for message content and one-time codes. */
object SensitiveClipboard {

    /**
     * Copies [text]. Message bodies and OTPs are marked sensitive so Android 13+
     * hides the preview and keeps the clip out of the clipboard history that
     * other apps can read.
     */
    fun copy(context: Context, text: String, label: String = "message") {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        manager.setPrimaryClip(clip)
    }
}
