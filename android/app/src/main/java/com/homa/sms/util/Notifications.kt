package com.homa.sms.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.homa.sms.HomaApplication
import com.homa.sms.MainActivity
import com.homa.sms.NotificationActionReceiver
import com.homa.sms.R
import com.homa.sms.data.HomaDatabase
import com.homa.sms.data.ThreadEntity
import com.homa.sms.widget.UnreadWidget

object Notifications {

    const val GROUP_KEY = "com.homa.sms.MESSAGES"
    const val ACTION_REPLY = "com.homa.sms.action.NOTIFICATION_REPLY"
    const val ACTION_MARK_READ = "com.homa.sms.action.NOTIFICATION_MARK_READ"
    const val ACTION_COPY_CODE = "com.homa.sms.action.NOTIFICATION_COPY_CODE"
    const val ACTION_DISMISSED = "com.homa.sms.action.NOTIFICATION_DISMISSED"
    const val EXTRA_ADDRESS = "notificationAddress"
    const val EXTRA_UP_TO = "notificationAcknowledgedUpTo"
    const val EXTRA_CODE = "notificationOtpCode"
    const val KEY_REPLY = "homaReply"

    private const val SUMMARY_ID = 1_000
    private const val THREAD_ID_BASE = 10_000
    private const val MMS_NOTIFICATION_ID = 90_001

    /** Unread lines the group summary shows before it needs expanding. */
    private const val SUMMARY_LINES = 5

    fun areEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * Shows a MessagingStyle notification for one conversation, with its local
     * history, inline reply, mark-read action and a per-conversation channel.
     */
    suspend fun showAllowed(
        context: Context,
        sender: String,
        body: String,
        threadId: Long,
        address: String,
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val database = HomaDatabase.get(context)
        val history = database.messageDao()
            .recentForAddress(address, limit = 10)
            .sortedBy { it.timestamp }
        val flags = database.threadDao().findForAddress(address)
        val muted = flags?.muted == true
        val channelId = ensureThreadChannel(context, address, sender, flags, muted)

        val senderPerson = personFor(context, sender, address)
        val me = Person.Builder().setName(context.getString(R.string.me)).build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(sender)
        if (history.isEmpty()) {
            style.addMessage(body, System.currentTimeMillis(), senderPerson)
        } else {
            history.forEach { message ->
                style.addMessage(
                    message.body,
                    message.timestamp,
                    if (message.incoming) senderPerson else me,
                )
            }
        }

        val notificationId = threadNotificationId(address)
        val openThread = Intent(context, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // The address is always sent, even when the provider thread id is
            // known: Room stores the address for every message, so it is the
            // key the thread screen can always resolve. A thread id can still
            // be 0 or not yet linked while the first message of a conversation
            // is being written, and opening that id lands on an empty thread.
            putExtra("address", address)
            if (threadId > 0) putExtra("threadId", threadId)
        }
        val flagsUpdate = PendingIntent.FLAG_UPDATE_CURRENT
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openThread,
            flagsUpdate or PendingIntent.FLAG_IMMUTABLE,
        )

        val replyIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_REPLY
                putExtra(EXTRA_ADDRESS, address)
            },
            flagsUpdate or PendingIntent.FLAG_MUTABLE,
        )
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            context.getString(R.string.reply),
            replyIntent,
        )
            .addRemoteInput(
                RemoteInput.Builder(KEY_REPLY)
                    .setLabel(context.getString(R.string.reply))
                    .build()
            )
            .build()

        val markReadIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_MARK_READ
                putExtra(EXTRA_ADDRESS, address)
            },
            flagsUpdate or PendingIntent.FLAG_IMMUTABLE,
        )

        // A one-time code is the reason the user opens the notification, so it
        // gets its own action instead of a copy-everything + manual selection.
        val copyCodeAction = OtpCode.from(history.lastOrNull()?.body ?: body)?.let { code ->
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_edit,
                context.getString(R.string.copy_code),
                PendingIntent.getBroadcast(
                    context,
                    notificationId + 4,
                    Intent(context, NotificationActionReceiver::class.java).apply {
                        action = ACTION_COPY_CODE
                        putExtra(EXTRA_CODE, code)
                    },
                    flagsUpdate or PendingIntent.FLAG_IMMUTABLE,
                ),
            ).build()
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(sender)
            .setContentText(history.lastOrNull()?.body ?: body)
            .setStyle(style)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(
                if (muted) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH
            )
            .setSilent(muted)
            .setGroup(GROUP_KEY)
            .setWhen(history.lastOrNull()?.timestamp ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // Swiping this away acknowledges the conversation up to what the
            // notification showed; the messages stay unread in the inbox.
            .setDeleteIntent(
                dismissedIntent(
                    context = context,
                    address = address,
                    upTo = history.lastOrNull()?.timestamp ?: System.currentTimeMillis(),
                ),
            )
        // Copy first: it is the shortest path out of an OTP notification.
        copyCodeAction?.let(builder::addAction)
        builder.addAction(replyAction)
        builder.addAction(
            android.R.drawable.checkbox_on_background,
            context.getString(R.string.mark_read),
            markReadIntent,
        )
        val notification = builder.build()

        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            return
        }
        refreshSummary(context)
    }

    /** Cancels a conversation notification and refreshes the group summary. */
    suspend fun onThreadRead(context: Context, address: String) {
        NotificationManagerCompat.from(context).cancel(threadNotificationId(address))
        refreshSummary(context)
    }

    fun cancelThread(context: Context, address: String) {
        NotificationManagerCompat.from(context).cancel(threadNotificationId(address))
    }

    fun clearAll(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
        UnreadWidget.requestUpdate(context)
    }

    /**
     * Rebuilds the grouped summary. Its number drives launcher badges on
     * launchers that derive badges from active notifications.
     */
    suspend fun refreshSummary(context: Context) {
        // The unread widget follows the same local count, and must also update
        // when the summary is about to be cancelled.
        runCatching { UnreadWidget.update(context) }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            manager.cancel(SUMMARY_ID)
            return
        }
        val dao = HomaDatabase.get(context).messageDao()
        // Dismissed conversations are still unread in the inbox, but they are
        // not news: the summary counts and lists only messages the user has not
        // already swiped away. A newer message brings its conversation back.
        // Read the header columns first: the bodies are only needed for the
        // handful of lines actually shown, and loading every unread body on
        // each allowed SMS was pure waste.
        val unread = NotificationAcks.unacknowledgedHeaders(
            dao.unreadInboxHeaders(),
            NotificationAcks.all(context),
        )
        if (unread.isEmpty()) {
            manager.cancel(SUMMARY_ID)
            return
        }

        // Dismissing the summary acknowledges everything it listed. Use the
        // newest message timestamp rather than the wall clock: a message whose
        // carrier timestamp runs ahead of the device clock would otherwise
        // survive its own dismissal and show up again.
        val newest = unread.maxOf { it.timestamp }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(context.getString(R.string.notification_group_title))
        val listed = unread.take(SUMMARY_LINES)
        val bodies = dao.messagesByIds(listed.map { it.id }).associateBy { it.id }
        listed.forEach { header ->
            val message = bodies[header.id] ?: return@forEach
            val name = ContactUtils.displayName(context, message.address) ?: message.address
            inboxStyle.addLine(
                "$name: ${message.body.replace('\n', ' ').take(120)}"
            )
        }

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            SUMMARY_ID,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val summary = NotificationCompat.Builder(context, HomaApplication.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(context.getString(R.string.notification_group_title))
            .setContentText(context.getString(R.string.notification_unread_count, unread.size))
            .setStyle(inboxStyle)
            .setNumber(unread.size)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setContentIntent(contentIntent)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            // Closing the whole summary acknowledges everything it showed.
            .setDeleteIntent(
                dismissedIntent(context = context, address = null, upTo = newest),
            )
            .build()

        try {
            manager.notify(SUMMARY_ID, summary)
        } catch (_: SecurityException) {
            // Notification permission was revoked between the checks.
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

    private fun ensureThreadChannel(
        context: Context,
        address: String,
        sender: String,
        flags: ThreadEntity?,
        muted: Boolean,
    ): String {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return HomaApplication.CHANNEL_ID
        val sound = flags?.notificationSound ?: true
        val vibration = flags?.notificationVibration ?: true
        val dnd = flags?.notificationDndOverride == true &&
            manager.isNotificationPolicyAccessGranted
        val variant = buildString {
            append(if (muted) '1' else '0')
            append(if (!muted && sound) '1' else '0')
            append(if (!muted && vibration) '1' else '0')
            append(if (!muted && dnd) '1' else '0')
        }
        val channelId = "homa_thread_${address.hashCode() and 0x7FFFFFFF}_$variant"
        if (manager.getNotificationChannel(channelId) == null) {
            val importance = when {
                muted -> NotificationManager.IMPORTANCE_LOW
                !sound && !vibration -> NotificationManager.IMPORTANCE_DEFAULT
                else -> NotificationManager.IMPORTANCE_HIGH
            }
            val channel = NotificationChannel(channelId, sender, importance).apply {
                description = context.getString(
                    R.string.notification_channel_description,
                    sender,
                )
                setShowBadge(!muted)
                if (!muted && sound) {
                    setSound(
                        Settings.System.DEFAULT_NOTIFICATION_URI,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .build(),
                    )
                } else {
                    setSound(null, null)
                }
                val vibrates = !muted && vibration
                enableVibration(vibrates)
                if (vibrates) vibrationPattern = longArrayOf(0, 250, 250, 250)
                if (!muted && dnd) {
                    runCatching { setBypassDnd(true) }
                }
            }
            manager.createNotificationChannel(channel)
        }
        return channelId
    }

    private fun personFor(context: Context, sender: String, address: String): Person {
        val builder = Person.Builder().setName(sender)
        runCatching {
            ContactUtils.photo(context, address)?.let { bitmap ->
                builder.setIcon(
                    IconCompat.createWithBitmap(
                        Bitmap.createScaledBitmap(bitmap, 96, 96, true)
                    )
                )
            }
        }
        return builder.build()
    }

    /**
     * Delete intent for a notification: Android delivers it when the user
     * swipes the notification away, which [com.homa.sms.NotificationActionReceiver]
     * records as an acknowledgement instead of marking anything read.
     */
    private fun dismissedIntent(context: Context, address: String?, upTo: Long): PendingIntent {
        val requestCode = if (address == null) SUMMARY_ID else threadNotificationId(address)
        return PendingIntent.getBroadcast(
            context,
            requestCode + 3,
            Intent(context, com.homa.sms.NotificationActionReceiver::class.java).apply {
                action = ACTION_DISMISSED
                putExtra(EXTRA_UP_TO, upTo)
                if (address != null) putExtra(EXTRA_ADDRESS, address)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun threadNotificationId(address: String): Int =
        THREAD_ID_BASE + (address.hashCode() and 0xFFFF)
}
