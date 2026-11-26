package com.homa.sms.data

/**
 * Stable identity for an SMS, used to drop retried PDUs and to match a message
 * imported from the Telephony provider against one Homa already stored.
 *
 * The exact format is duplicated in `HomaDatabase.MIGRATION_1_2`; changing it
 * requires a migration that recomputes existing fingerprints.
 */
object MessageFingerprint {
    fun of(address: String, body: String, timestamp: Long, incoming: Boolean): String =
        "${if (incoming) "in" else "out"}|$address|$timestamp|$body"
}
