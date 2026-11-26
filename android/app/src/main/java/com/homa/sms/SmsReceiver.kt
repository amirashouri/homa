package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.homa.sms.data.ConfigPaths
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.evaluateSms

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
        val repository = MessageRepository(context)

        // One sender may arrive as several PDUs; reassemble them into one body.
        messages.groupBy { it.originatingAddress.orEmpty() }
            .forEach { (rawSender, parts) ->
                if (rawSender.isBlank()) return@forEach

                val body = parts.joinToString("") { it.messageBody.orEmpty() }
                val timestamp = parts.first().timestampMillis
                    .takeIf { it > 0 } ?: System.currentTimeMillis()

                // Contacts lookup is only safe for numeric senders. Named senders
                // such as "Snapp" are skipped entirely and go straight to Rust.
                val savedContact = ContactUtils.isSavedContact(context, rawSender)
                val verdict = if (savedContact) {
                    FilterVerdict.ALLOW
                } else {
                    runCatching {
                        evaluateSms(ConfigPaths.configPath(context), rawSender, body)
                    }.getOrDefault(FilterVerdict.ALLOW)
                }

                val inserted = repository.insertReceived(rawSender, body, timestamp, verdict)

                // Blocked messages are stored and marked read, but never notified.
                // Duplicate PDUs are ignored so they cannot notify twice.
                if (inserted && verdict == FilterVerdict.ALLOW) {
                    val title = ContactUtils.displayName(context, rawSender) ?: rawSender
                    Notifications.showAllowed(
                        context = context,
                        sender = title,
                        body = body,
                        threadId = repository.findThreadId(rawSender),
                        address = rawSender,
                    )
                }
            }
    }

    companion object {
        private const val TAG = "SmsReceiver"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
