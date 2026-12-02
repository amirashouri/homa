package com.homa.sms.data

import uniffi.homa_core.SenderMatchType

/** One blacklist entry derived from a device-wide blocked address. */
data class ImportedSenderRule(val pattern: String, val matchType: SenderMatchType)

/**
 * How the device-wide blocked-number list maps onto Homa's blacklist rules.
 * [rules] are the entries worth writing; the counters explain what was left out
 * so the UI can stay honest about a best-effort import.
 */
data class BlocklistImportPlan(
    val rules: List<ImportedSenderRule> = emptyList(),
    /** Already present in Homa's blacklist (after comparison normalization). */
    val alreadyBlocked: Int = 0,
    /** Saved contacts, which Homa always lets through. */
    val savedContacts: Int = 0,
    /** Empty, wildcard or otherwise unusable entries. */
    val unusable: Int = 0,
) {
    val importable: Int get() = rules.size
}

/**
 * Turns one blocked address into a rule.
 *
 * The provider stores whatever the blocking app wrote — usually the dialed
 * form (`09121234567`, `02188888888`), while an incoming SMS often reports the
 * international form (`+989121234567`). An exact rule on the stored string
 * would then never match. For numbers written with a country code or a leading
 * `0`, the rule therefore keeps only the national significant number and uses
 * `Contains`, which matches every dialing prefix without widening it to other
 * senders. Shortcodes and bare numbers stay exact.
 */
fun blockedNumberRule(raw: String): ImportedSenderRule? {
    val number = raw.trim()
    if (number.isEmpty()) return null
    // `*` is the only wildcard in the Rust matcher, and a rule with no literal
    // at all would match every sender.
    if (number.contains('*') || RuleText.isTooBroad(number)) return null
    // The provider can also hold addresses (email) rather than phone numbers.
    if (number.any(Char::isLetter)) return ImportedSenderRule(number, SenderMatchType.EXACT)

    val digits = number.filter(Char::isDigit)
    if (digits.length < 3) return null

    val national = when {
        digits.startsWith("0098") && digits.length > 6 -> digits.drop(4)
        digits.startsWith("98") && digits.length >= 12 -> digits.drop(2)
        digits.startsWith("0") && digits.length >= 9 -> digits.drop(1)
        else -> null
    }
    if (national != null) {
        return ImportedSenderRule(national, SenderMatchType.CONTAINS)
    }
    // Non-Iranian international numbers keep their `+` so they still match the
    // sender as reported, only losing visual separators.
    val pattern = if (number.startsWith("+")) "+$digits" else digits
    return ImportedSenderRule(pattern, SenderMatchType.EXACT)
}

/**
 * Builds the import plan. Pure so the filtering rules are unit tested without
 * the blocked-number provider; [onProgress] reports how many addresses have
 * been considered, because the contact lookup is the slow part.
 */
fun planBlocklistImport(
    numbers: Collection<String>,
    existingRules: Collection<ExistingRule>,
    isSavedContact: (String) -> Boolean,
    onProgress: (done: Int) -> Unit = {},
): BlocklistImportPlan {
    // A rule only prevents a second identical entry when it has the same
    // pattern *and* the same match type, just like the rule editor.
    val existing = existingRules.mapTo(HashSet()) {
        RuleText.normalize(it.text) to (it.matchType ?: SenderMatchType.EXACT)
    }
    val seen = HashSet<Pair<String, SenderMatchType>>()
    val rules = ArrayList<ImportedSenderRule>()
    var alreadyBlocked = 0
    var savedContacts = 0
    var unusable = 0

    for ((index, raw) in numbers.withIndex()) {
        val rule = blockedNumberRule(raw)
        val key = rule?.let { RuleText.normalize(it.pattern) to it.matchType }
        when {
            rule == null || key == null -> unusable++
            !seen.add(key) -> Unit
            key in existing -> alreadyBlocked++
            isSavedContact(raw.trim()) -> savedContacts++
            else -> rules += rule
        }
        onProgress(index + 1)
    }

    return BlocklistImportPlan(
        rules = rules,
        alreadyBlocked = alreadyBlocked,
        savedContacts = savedContacts,
        unusable = unusable,
    )
}
