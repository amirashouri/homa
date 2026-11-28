package com.homa.sms.data

/** Auto-delete policy shared by the settings screen and the startup prune. */
object RetentionPolicy {

    const val KEEP_FOREVER = 0

    /** Days offered in the settings UI. */
    val options = listOf(KEEP_FOREVER, 30, 90, 180, 365)

    /** Epoch-millis cutoff, or null when messages are kept forever. */
    fun cutoff(now: Long, days: Int): Long? =
        if (days <= 0) null else now - days.toLong() * 86_400_000L
}
