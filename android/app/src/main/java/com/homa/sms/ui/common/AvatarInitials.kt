package com.homa.sms.ui.common

/** Initials shown in the avatar when a sender has no contact photo. */
object AvatarInitials {

    /**
     * First letters of the first two words, scanned in one pass. This runs for
     * every photo-less avatar on every recomposition, so it stays allocation
     * and regex free (a `split(Regex(...))` here compiled a pattern per call).
     */
    fun of(label: String): String {
        val initials = StringBuilder(2)
        var inWord = false
        for (char in label) {
            if (char.isWhitespace()) {
                inWord = false
                continue
            }
            if (!inWord) {
                initials.append(char.uppercaseChar())
                if (initials.length == 2) break
                inWord = true
            }
        }
        return if (initials.isEmpty()) "?" else initials.toString()
    }
}
