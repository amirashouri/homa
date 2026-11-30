package com.homa.sms.util

/** Pure sender-shape helpers kept free of Android APIs so they can be unit tested. */
object SenderAddress {

    /**
     * A numeric sender is safe to send to `ContactsContract.PhoneLookup`.
     * Named senders such as "Snapp" or "Digikala" must never be looked up.
     */
    fun isNumeric(sender: String): Boolean =
        sender.any(Char::isDigit) && sender.none(Char::isLetter)

    /**
     * The stable part of a rotating shortcode, or null when an exact rule is
     * the only safe shape.
     *
     * Iranian bulk senders rotate the last digits of their shortcode
     * (`9830001234`, `9830005678`, …), so an exact rule only blocks one
     * rotation. For a numeric sender that looks like such a shortcode this
     * returns the prefix shared by every rotation (`983000`), which the caller
     * turns into a `StartsWith` rule.
     *
     * Nothing is offered for:
     * - named senders (`Snapp`), which have no shared numeric prefix;
     * - mobile and landline numbers (`0912…`, `021…`, `98912…`), where a
     *   prefix rule would block a whole operator or area code;
     * - short or shortcode senders (`1000`, `983000`) that do not rotate, or
     *   that are too short for the remaining prefix to stay specific.
     */
    fun similarPrefix(sender: String): String? {
        val digits = sender.trim()
        if (!digits.all(Char::isDigit)) return null
        // Phone numbers with a trunk prefix (`0912…`, `021…`) are never
        // rotating shortcodes.
        if (digits.startsWith('0')) return null
        if (digits.length < MIN_ROTATING_SHORTCODE_DIGITS) return null
        if (digits.length > MAX_SHORTCODE_DIGITS) return null
        // A 10-digit Iranian mobile without its leading zero (`912…`, `930…`)
        // has the same shape as a shortcode; never offer to block a whole
        // operator prefix for one person.
        if (digits.length == MOBILE_DIGITS &&
            digits[0] == '9' &&
            (digits[1] in '0'..'4' || digits[1] == '9')
        ) {
            return null
        }

        val prefix = digits.dropLast(ROTATING_SUFFIX_DIGITS)
        return if (prefix.length >= MIN_PREFIX_DIGITS) prefix else null
    }

    /** Last digits that bulk senders rotate from message to message. */
    private const val ROTATING_SUFFIX_DIGITS = 4

    /** Anything shorter would block far too many unrelated shortcodes. */
    private const val MIN_PREFIX_DIGITS = 5

    /** Iranian mobile numbers are ten digits once the leading zero is dropped. */
    private const val MOBILE_DIGITS = 10

    /** Shortest sender that can still keep a 5-digit prefix after the suffix. */
    private const val MIN_ROTATING_SHORTCODE_DIGITS = 9

    /** Longer senders are phone numbers (-ish), never rotating shortcodes. */
    private const val MAX_SHORTCODE_DIGITS = 11
}
