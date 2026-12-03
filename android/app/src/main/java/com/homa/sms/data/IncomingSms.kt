package com.homa.sms.data

import android.content.Context
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.Notifications
import uniffi.homa_core.FilterVerdict

/** Outcome of one incoming message, used by the receiver and the debug lab. */
data class IncomingSmsResult(
    val verdict: FilterVerdict,
    /** False when the fingerprint already existed (a retried PDU). */
    val stored: Boolean,
    /**
     * True when the allowed-message notification path ran. The system may still
     * hide the notification (permission or channel disabled).
     */
    val notified: Boolean,
)

/**
 * The part of the receive pipeline that does not depend on SMS PDUs.
 *
 * `SmsReceiver` reassembles multipart messages and then hands each completed
 * message to [handle], so the classifier, contact override, Room/provider
 * write and notification decision are identical for live messages, provider
 * imports and the debug-only test lab.
 */
object IncomingSms {

    /**
     * Classifies and stores one received message. Returns null for a blank
     * sender, mirroring the receiver's "nothing to do" case.
     *
     * [notify] is false when a caller seeds test data and does not want a
     * notification for every message.
     */
    suspend fun handle(
        context: Context,
        sender: String,
        body: String,
        timestamp: Long = System.currentTimeMillis(),
        notify: Boolean = true,
    ): IncomingSmsResult? {
        if (sender.isBlank()) return null

        val repository = MessageRepository(context)
        // Contacts always win; the classifier applies the Rust rules otherwise.
        val verdict = SmsClassifier(context).verdict(sender, body)
        val stored = repository.insertReceived(sender, body, timestamp, verdict)

        // The user may be reading this conversation right now: a message that
        // lands in the open thread is already seen, so it is marked read (which
        // also clears whatever notification the conversation had) instead of
        // raising a new one and leaving an unread dot behind the open thread.
        // Junk is stored read and never notified anyway, so only an allowed
        // message needs this.
        val open = stored && verdict == FilterVerdict.ALLOW && ActiveThread.isOpen(sender)
        if (open) {
            repository.markRead(sender)
        }

        // Blocked messages are stored and marked read, but never notified.
        // Duplicate PDUs are ignored so they cannot notify twice.
        val notified = stored && verdict == FilterVerdict.ALLOW && notify && !open
        if (notified) {
            val title = ContactUtils.displayName(context, sender) ?: sender
            Notifications.showAllowed(
                context = context,
                sender = title,
                body = body,
                threadId = repository.findThreadId(sender),
                address = sender,
            )
        }
        return IncomingSmsResult(verdict = verdict, stored = stored, notified = notified)
    }
}
