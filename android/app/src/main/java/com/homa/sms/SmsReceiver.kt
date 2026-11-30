package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.homa.sms.data.IncomingSms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** ROLE_SMS component 1: receives SMS_DELIVER and applies the Rust filter. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        receiverScope.launch {
            try {
                handleSms(appContext, intent)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to process incoming SMS", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleSms(context: Context, intent: Intent) {
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return

        // One sender may arrive as several PDUs; reassemble them into one body.
        messages.groupBy { it.originatingAddress.orEmpty() }
            .forEach { (rawSender, parts) ->
                if (rawSender.isBlank()) return@forEach

                val body = parts.joinToString("") { it.messageBody.orEmpty() }
                val timestamp = parts.first().timestampMillis
                    .takeIf { it > 0 } ?: System.currentTimeMillis()

                // Shared with the debug test lab; contacts always win and the
                // Rust engine decides everything else.
                IncomingSms.handle(context, rawSender, body, timestamp)
            }
    }

    companion object {
        private const val TAG = "SmsReceiver"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
