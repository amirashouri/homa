package com.homa.sms.util

import android.content.Context
import android.content.SharedPreferences
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.UnreadMessageHeader

/**
 * Which messages the user has already been shown.
 *
 * Swiping a message notification away is the user saying "seen". Android
 * expects an app not to put the same messages back in front of the user, so the
 * group summary counts and lists only messages newer than the newest dismissal:
 * dismissing a conversation acknowledges that conversation up to its newest
 * message, dismissing the summary acknowledges every conversation. A dismissed
 * conversation comes back with its next message, because that message is newer
 * than the dismissal.
 *
 * The messages stay unread: the inbox and the widget keep showing them, and
 * this only keeps them out of notifications.
 *
 * Stored in SharedPreferences like drafts and appearance settings. The payload
 * is a handful of timestamps, and losing it only means an old message is listed
 * in the summary once more.
 */
object NotificationAcks {

    /** Key covering every conversation, used when the group summary is dismissed. */
    const val ALL = "*"

    private const val PREFS_NAME = "homa_notification_acks"

    /** Entries kept before the oldest are dropped; one per dismissed conversation. */
    const val MAX_ENTRIES = 500

    /**
     * Folds one dismissal into the map. A null [address] is the group summary,
     * which acknowledges everything. An acknowledgement never moves backwards:
     * an old dismissal must not hide messages that arrived after it.
     */
    fun withDismissal(acks: Map<String, Long>, address: String?, upTo: Long): Map<String, Long> {
        val key = address ?: ALL
        if (upTo <= (acks[key] ?: 0L)) return acks
        return acks + (key to upTo)
    }

    /** True when a message at [timestamp] was already dismissed for [address]. */
    fun isAcknowledged(acks: Map<String, Long>, address: String, timestamp: Long): Boolean {
        val upTo = maxOf(acks[address] ?: 0L, acks[ALL] ?: 0L)
        return timestamp <= upTo
    }

    /** The messages still worth telling the user about, in the order given. */
    fun unacknowledged(
        messages: List<MessageEntity>,
        acks: Map<String, Long>,
    ): List<MessageEntity> = messages.filterNot { isAcknowledged(acks, it.address, it.timestamp) }

    /**
     * The same filter over the summary's light-weight headers, so deciding what
     * to show does not require loading every unread body.
     */
    fun unacknowledgedHeaders(
        headers: List<UnreadMessageHeader>,
        acks: Map<String, Long>,
    ): List<UnreadMessageHeader> =
        headers.filterNot { isAcknowledged(acks, it.address, it.timestamp) }

    fun all(context: Context): Map<String, Long> {
        val prefs = prefs(context)
        return prefs.all.mapNotNull { (key, value) ->
            (value as? Long)?.let { timestamp -> key to timestamp }
        }.toMap()
    }

    /**
     * Drops the oldest entries so the prefs file cannot grow without bound.
     * Kept separate from the write path so the rule is testable on the JVM.
     */
    fun prune(acks: Map<String, Long>): Map<String, Long> =
        if (acks.size <= MAX_ENTRIES) {
            acks
        } else {
            acks.entries
                .sortedByDescending { it.value }
                .take(MAX_ENTRIES)
                .associate { it.key to it.value }
        }

    /**
     * Records a dismissal of one conversation, or of everything when [address]
     * is null.
     *
     * Serialized because Android delivers the summary and its children's delete
     * intents together when the group is dismissed, and the whole map is
     * rewritten. The write is committed instead of posted so the record is on
     * disk by the time the receiver returns: a broadcast receiver can be killed
     * as soon as `onReceive` finishes.
     */
    @Synchronized
    fun acknowledge(context: Context, address: String?, upTo: Long) {
        val prefs = prefs(context)
        val kept = prune(withDismissal(all(context), address, upTo))
        prefs.edit().clear().apply {
            kept.forEach { (key, timestamp) -> putLong(key, timestamp) }
        }.commit()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
