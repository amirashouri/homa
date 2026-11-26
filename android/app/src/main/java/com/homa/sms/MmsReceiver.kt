package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.homa.sms.util.Notifications

/**
 * ROLE_SMS component 2: acknowledges WAP_PUSH_DELIVER so the system keeps Homa
 * as the default handler. MMS retrieval is intentionally unsupported because
 * the app has no network access; the user is notified instead of the message
 * being dropped silently.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only the protected WAP_PUSH_DELIVER broadcast is expected; ignore spoofs.
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        Notifications.showMmsUnsupported(context)
    }
}
