package com.homa.sms.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.homa.sms.HomaApplication
import com.homa.sms.MainActivity
import com.homa.sms.R

object Notifications {

    /**
     * Shows an allowed-message notification that opens the matching conversation.
     *
     * [threadId] is 0 when the provider write failed, so the sender address is
     * passed as a fallback and the app opens the thread by address instead of
     * the conversation list.
     */
    fun showAllowed(
        context: Context,
        sender: String,
        body: String,
        threadId: Long,
        address: String,
    ) {
        val openThread = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (threadId > 0) {
                putExtra("threadId", threadId)
            } else {
                putExtra("address", address)
            }
        }
        val notificationId = if (threadId > 0) threadId.toInt() else address.hashCode()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(context, notificationId, openThread, flags)

        val notification = NotificationCompat.Builder(context, HomaApplication.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(sender)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Notification permission not granted yet.
        }
    }

    /**
     * MMS is intentionally unsupported: Homa never uses the network, so it
     * cannot download a WAP push. Tell the user instead of dropping it silently.
     */
    fun showMmsUnsupported(context: Context) {
        val notification = NotificationCompat.Builder(context, HomaApplication.MMS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.mms_unsupported_title))
            .setContentText(context.getString(R.string.mms_unsupported_body))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.mms_unsupported_body))
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(MMS_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission not granted yet.
        }
    }

    private const val MMS_NOTIFICATION_ID = 90_001
}
