package com.homa.sms.util

/**
 * Matching a message sender against the numbers saved in contacts.
 *
 * ContactsContract answers a phone lookup one number at a time, and a lookup
 * costs ~12 ms on a real device. A history import has hundreds of distinct
 * senders, so the whole contact list is indexed once and matched in memory
 * instead of running a lookup per sender.
 *
 * Numbers are compared on their digits only: the full number, the last ten
 * digits (country code dropped) and the last seven, the length ContactsProvider
 * itself matches on. The index is only a candidate filter: a match is confirmed
 * with a real phone lookup, because the raw contact table also holds numbers
 * (synced accounts, hidden groups) that ContactsProvider's lookup does not
 * treat as contacts. Missing a candidate would change verdicts, so matching is
 * deliberately at least as loose as the platform's.
 */
object SavedNumbers {

    /** ContactsProvider's own minimum match length. */
    private const val MATCH_DIGITS = 7

    /** Digits kept after a country code is dropped. */
    private const val NATIONAL_DIGITS = 10

    /** Keys a stored or incoming number can match on. */
    fun keysOf(number: String): List<String> {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return emptyList()
        val keys = ArrayList<String>(3)
        keys += digits
        if (digits.length > NATIONAL_DIGITS) keys += digits.takeLast(NATIONAL_DIGITS)
        if (digits.length >= MATCH_DIGITS) keys += digits.takeLast(MATCH_DIGITS)
        return keys
    }

    /** True when [sender] matches one of the indexed contact [keys]. */
    fun matches(sender: String, keys: Set<String>): Boolean {
        if (keys.isEmpty()) return false
        return keysOf(sender).any { it in keys }
    }
}
