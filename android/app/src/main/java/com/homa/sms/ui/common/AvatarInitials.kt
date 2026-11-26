package com.homa.sms.ui.common

/** Initials shown in the avatar when a sender has no contact photo. */
object AvatarInitials {

    fun of(label: String): String {
        val words = label.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        if (words.size == 1) {
            return words[0].first().uppercaseChar().toString()
        }
        return buildString {
            append(words[0].first().uppercaseChar())
            append(words[1].first().uppercaseChar())
        }
    }
}
