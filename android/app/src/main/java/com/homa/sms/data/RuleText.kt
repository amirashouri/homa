package com.homa.sms.data

import uniffi.homa_core.SenderMatchType

/**
 * Lightweight text comparison helpers for rule editing.
 *
 * This is deliberately a *comparison* normalizer, not a replacement for the
 * Rust normalizer that runs at evaluation time. It only needs to be stable
 * enough to spot duplicates the user typed with Arabic variants, Persian
 * digits or extra spaces.
 */
object RuleText {

    private const val TATWEEL = '\u0640'

    fun normalize(text: String): String {
        val out = StringBuilder(text.length)
        var pendingSpace = false
        for (raw in text) {
            val ch = when (raw) {
                'ي', 'ى' -> 'ی'
                'ك' -> 'ک'
                'ة', 'ۀ' -> 'ه'
                TATWEEL, '\u200c', '\u200d', '\u200e', '\u200f' -> continue
                else -> raw
            }
            when {
                ch in '۰'..'۹' -> out.append('0' + (ch - '۰'))
                ch in '٠'..'٩' -> out.append('0' + (ch - '٠'))
                ch.isWhitespace() -> pendingSpace = out.isNotEmpty()
                else -> {
                    if (pendingSpace) out.append(' ')
                    pendingSpace = false
                    out.append(ch.lowercaseChar())
                }
            }
        }
        return out.toString().trim()
    }

    /** True when a template has no literal at all, e.g. `*` or `**`. */
    fun isTooBroad(pattern: String): Boolean =
        normalize(pattern).none { it.isLetterOrDigit() }
}

enum class RuleValidation { OK, EMPTY, DUPLICATE, TOO_BROAD }

/** One existing entry used for duplicate detection. */
data class ExistingRule(val text: String, val matchType: SenderMatchType? = null)

object RuleValidator {

    /**
     * @param existing rules from the *same list* as the rule being edited. For
     *   an edit, exclude the entry currently under the editor.
     */
    fun validate(
        pattern: String,
        matchType: SenderMatchType?,
        existing: List<ExistingRule>,
    ): RuleValidation {
        val normalized = RuleText.normalize(pattern)
        if (normalized.isEmpty()) return RuleValidation.EMPTY
        if (RuleText.isTooBroad(pattern)) return RuleValidation.TOO_BROAD
        val duplicate = existing.any { rule ->
            RuleText.normalize(rule.text) == normalized && rule.matchType == matchType
        }
        return if (duplicate) RuleValidation.DUPLICATE else RuleValidation.OK
    }
}
