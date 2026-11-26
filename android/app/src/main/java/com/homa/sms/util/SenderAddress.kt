package com.homa.sms.util

/** Pure sender-shape helpers kept free of Android APIs so they can be unit tested. */
object SenderAddress {

    /**
     * A numeric sender is safe to send to `ContactsContract.PhoneLookup`.
     * Named senders such as "Snapp" or "Digikala" must never be looked up.
     */
    fun isNumeric(sender: String): Boolean =
        sender.any(Char::isDigit) && sender.none(Char::isLetter)
}
