package com.homa.sms.ui.rules

import uniffi.homa_core.FilterConfig
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.RuleMatchKind

/**
 * A rule that the core reported as the deciding step, located in one of the
 * four editable lists so the UI can offer edit/delete without navigating away.
 */
data class EditableRule(
    val target: RuleTarget,
    val item: RuleItem,
    /** Every other rule in the same list, for duplicate validation. */
    val existing: List<RuleItem>,
)

/**
 * Maps an [FilterExplanation] back to the list entry that produced it.
 *
 * The core only returns ids for content/sender rules; `BlockAllNamedSenders`
 * and `Fallback` have no editable rule, so they return null.
 */
fun FilterConfig.findRule(explanation: FilterExplanation): EditableRule? {
    val ruleId = explanation.ruleId ?: return null
    val target = when (explanation.kind) {
        RuleMatchKind.WHITELIST_SENDER -> RuleTarget.WHITE_SENDER
        RuleMatchKind.BLACKLIST_SENDER -> RuleTarget.BLACK_SENDER
        RuleMatchKind.WHITELIST_CONTENT -> RuleTarget.WHITE_CONTENT
        RuleMatchKind.BLACKLIST_CONTENT -> RuleTarget.BLACK_CONTENT
        RuleMatchKind.BLOCK_ALL_NAMED_SENDERS,
        RuleMatchKind.FALLBACK,
        -> return null
    }
    val items = itemsFor(target)
    val item = items.firstOrNull { ruleIdAt(target, it.index) == ruleId } ?: return null
    return EditableRule(
        target = target,
        item = item,
        existing = items.filterIndexed { index, _ -> index != item.index },
    )
}

private fun FilterConfig.ruleIdAt(target: RuleTarget, index: Int): String? = when (target) {
    RuleTarget.WHITE_SENDER -> whitelistSenders.getOrNull(index)?.id
    RuleTarget.BLACK_SENDER -> blacklistSenders.getOrNull(index)?.id
    RuleTarget.WHITE_CONTENT -> whitelistContent.getOrNull(index)?.id
    RuleTarget.BLACK_CONTENT -> blacklistContent.getOrNull(index)?.id
}
