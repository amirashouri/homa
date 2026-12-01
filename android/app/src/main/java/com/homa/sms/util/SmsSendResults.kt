package com.homa.sms.util

import java.util.concurrent.ConcurrentHashMap

/**
 * Collects the per-part sent results of one outgoing SMS.
 *
 * [android.telephony.SmsManager.sendMultipartTextMessage] reports every part
 * with its own PendingIntent, and a part can fail while the rest of the message
 * goes out: Persian bodies are UCS-2, so a message is divided every 70
 * characters, and carriers regularly report an error for one part even though
 * the recipient receives the message. Marking the whole row FAILED on the first
 * bad part is what showed "Not sent" for messages that had already arrived (and
 * then offered a retry that re-sent every part as a duplicate).
 *
 * The state lives in memory: results arrive seconds after the send, in the same
 * process as [SmsSender]. If the process dies, the state is gone and an
 * isolated failure is treated as inconclusive rather than a false failure.
 */
internal object SmsSendResults {

    /** What the caller should do with the message row after a part result. */
    enum class Verdict {
        /** At least one part went out; the row must not be marked FAILED. */
        SENT,

        /** Every part failed, so the message really did not leave the device. */
        FAILED,

        /** Parts are still reporting; leave the row alone. */
        PENDING,
    }

    private data class Progress(
        val partCount: Int,
        var sentParts: Int = 0,
        val failedParts: MutableSet<Int> = mutableSetOf(),
    )

    private val progress = ConcurrentHashMap<Long, Progress>()

    /** Resets the state of a previous attempt; called just before dispatching. */
    fun begin(messageId: Long, partCount: Int) {
        // A send whose parts never report would otherwise pin an entry for the
        // rest of the process; drop everything rather than grow forever.
        if (progress.size > MAX_TRACKED) progress.clear()
        progress[messageId] = Progress(partCount.coerceAtLeast(1))
    }

    /**
     * Records one part's result. [partCount] is carried by the broadcast so a
     * result that outlives the process still knows how many parts to expect.
     */
    fun record(messageId: Long, partIndex: Int, partCount: Int, ok: Boolean): Verdict {
        val state = progress.compute(messageId) { _, current ->
            (current ?: Progress(partCount.coerceAtLeast(1))).also { part ->
                if (ok) part.sentParts++ else part.failedParts += partIndex
            }
        } ?: return Verdict.PENDING
        val verdict = when {
            state.sentParts > 0 -> Verdict.SENT
            state.failedParts.size >= state.partCount -> Verdict.FAILED
            else -> Verdict.PENDING
        }
        if (verdict != Verdict.PENDING) progress.remove(messageId)
        return verdict
    }

    /** A delivery report is final for the message; drop any tracked parts. */
    fun clear(messageId: Long) {
        progress.remove(messageId)
    }

    /** Upper bound on tracked messages; see [begin]. */
    private const val MAX_TRACKED = 256
}
