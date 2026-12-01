package com.homa.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.SmsSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives SMS sent/delivery PendingIntent results and updates the message row. */
class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(SmsSender.EXTRA_MESSAGE_ID, -1L)
        if (messageId <= 0) return
        val action = intent.action ?: return
        // Every part carries its own sent/delivery intent; a multipart message
        // is only "Not sent" when every part failed (see SmsSendResults).
        val partIndex = intent.getIntExtra(SmsSender.EXTRA_PART_INDEX, 0)
        val partCount = intent.getIntExtra(SmsSender.EXTRA_PART_COUNT, 1)
        val sent = resultCode == Activity.RESULT_OK
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        scope.launch {
            try {
                val repository = MessageRepository(appContext)
                when (action) {
                    SmsSender.ACTION_DELIVERED -> repository.recordDeliveryResult(messageId, sent)
                    SmsSender.ACTION_SENT -> repository.recordSentResult(
                        messageId = messageId,
                        partIndex = partIndex,
                        partCount = partCount,
                        ok = sent,
                        errorCode = resultCode,
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not apply SMS result", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SmsStatusReceiver"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
