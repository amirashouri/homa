package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * ROLE_SMS component 2: acknowledges WAP_PUSH_DELIVER so the system keeps Homa
 * as the default handler. MMS bodies are not stored by this lightweight build;
 * incoming SMS filtering and the full SMS thread UX live in SmsReceiver / UI.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only the protected WAP_PUSH_DELIVER broadcast is expected; ignore spoofs.
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        // Intentionally a no-op: no network fetch and no notification for MMS.
    }
}
