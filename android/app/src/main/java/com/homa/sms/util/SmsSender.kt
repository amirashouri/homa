package com.homa.sms.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.homa.sms.SmsStatusReceiver
import java.util.ArrayList

/**
 * Sends SMS through the selected subscription and attaches sent/delivery
 * PendingIntents so [SmsStatusReceiver] can update the message row.
 */
object SmsSender {

    const val ACTION_SENT = "com.homa.sms.action.SMS_SENT"
    const val ACTION_DELIVERED = "com.homa.sms.action.SMS_DELIVERED"
    const val EXTRA_MESSAGE_ID = "messageId"
    const val EXTRA_PART_INDEX = "partIndex"
    const val EXTRA_PART_COUNT = "partCount"

    /**
     * Debug builds only: the SMS lab arms a single dry run so the send path
     * (message row, provider write, composer → conversation hand-off) can be
     * exercised without dispatching a real SMS. It is one-shot and expires on
     * its own, so an armed-but-unused dry run can never swallow a later real
     * message; release builds ignore it entirely.
     */
    @Volatile
    private var dryRunUntil: Long = 0L

    /** Only the debug SMS lab calls this; there is no other caller. */
    internal fun armDryRun(durationMs: Long = DRY_RUN_WINDOW_MS) {
        dryRunUntil = System.currentTimeMillis() + durationMs
    }

    fun send(
        context: Context,
        address: String,
        body: String,
        messageId: Long,
        subscriptionId: Int?,
    ): Boolean {
        if (consumeDryRun(context)) return true
        val manager = managerFor(context, subscriptionId)
        val parts = manager.divideMessage(body)
        if (parts.isEmpty()) return false
        SmsSendResults.begin(messageId, parts.size)

        val sentIntents = ArrayList<PendingIntent>(parts.size)
        val deliveryIntents = ArrayList<PendingIntent>(parts.size)
        parts.indices.forEach { index ->
            sentIntents += pendingIntent(context, messageId, ACTION_SENT, index, parts.size)
            deliveryIntents += pendingIntent(context, messageId, ACTION_DELIVERED, index, parts.size)
        }

        if (parts.size > 1) {
            manager.sendMultipartTextMessage(
                address,
                null,
                parts,
                sentIntents,
                deliveryIntents,
            )
        } else {
            manager.sendTextMessage(
                address,
                null,
                body,
                sentIntents.first(),
                deliveryIntents.first(),
            )
        }
        return true
    }

    private fun consumeDryRun(context: Context): Boolean {
        // Debuggable-only, so a release APK can never skip the radio even if a
        // dry run were armed some other way.
        val debuggable = context.applicationInfo.flags and
            ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!debuggable) return false
        val until = dryRunUntil
        if (until <= 0L || System.currentTimeMillis() > until) return false
        // One message per arming: the next send is the simulated one.
        dryRunUntil = 0L
        return true
    }

    @Suppress("DEPRECATION")
    fun managerFor(context: Context, subscriptionId: Int?): SmsManager {
        val id = subscriptionId ?: try {
            SubscriptionManager.getDefaultSmsSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID && id >= 0) {
            val modern = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.getSystemService(SmsManager::class.java)
                        ?.createForSubscriptionId(id)
                }.getOrNull()
            } else {
                null
            }
            if (modern != null) return modern

            // Min SDK 26: createForSubscriptionId is only available on 31+.
            runCatching { SmsManager.getSmsManagerForSubscriptionId(id) }
                .getOrNull()
                ?.let { return it }
        }
        return SmsManager.getDefault()
    }

    private fun pendingIntent(
        context: Context,
        messageId: Long,
        action: String,
        partIndex: Int,
        partCount: Int,
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_PART_INDEX, partIndex)
            putExtra(EXTRA_PART_COUNT, partCount)
        }
        val requestCode = (messageId * 31 + partIndex * 7 + action.hashCode()).toInt()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** How long an armed dry run stays armed, in milliseconds. */
    private const val DRY_RUN_WINDOW_MS = 120_000L
}
