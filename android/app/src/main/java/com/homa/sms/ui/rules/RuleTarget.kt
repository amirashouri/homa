package com.homa.sms.ui.rules

import uniffi.homa_core.ContentRule
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

/** The four editable rule lists of a [FilterConfig]. */
enum class RuleTarget {
    WHITE_SENDER,
    BLACK_SENDER,
    WHITE_CONTENT,
    BLACK_CONTENT;

    val isSender: Boolean
        get() = this == WHITE_SENDER || this == BLACK_SENDER

    val isWhitelist: Boolean
        get() = this == WHITE_SENDER || this == WHITE_CONTENT
}

/** One row in the rules editor, with its position in the underlying list. */
data class RuleItem(
    val index: Int,
    val text: String,
    val matchType: SenderMatchType? = null,
    /** Stable rule id from the core, used as a list key across reorders. */
    val id: String = "",
)

fun FilterConfig.itemsFor(target: RuleTarget): List<RuleItem> = when (target) {
    RuleTarget.WHITE_SENDER -> whitelistSenders.mapIndexed { index, rule ->
        RuleItem(index, rule.pattern, rule.matchType, rule.id)
    }
    RuleTarget.BLACK_SENDER -> blacklistSenders.mapIndexed { index, rule ->
        RuleItem(index, rule.pattern, rule.matchType, rule.id)
    }
    RuleTarget.WHITE_CONTENT -> whitelistContent.mapIndexed { index, rule ->
        RuleItem(index, rule.template, id = rule.id)
    }
    RuleTarget.BLACK_CONTENT -> blacklistContent.mapIndexed { index, rule ->
        RuleItem(index, rule.template, id = rule.id)
    }
}

fun FilterConfig.addRule(
    target: RuleTarget,
    pattern: String,
    matchType: SenderMatchType = SenderMatchType.EXACT,
): FilterConfig {
    val text = pattern.trim()
    return when (target) {
        RuleTarget.WHITE_SENDER -> copy(
            whitelistSenders = whitelistSenders + SenderRule(
                UUID.randomUUID().toString(), text, matchType,
            ),
        )
        RuleTarget.BLACK_SENDER -> copy(
            blacklistSenders = blacklistSenders + SenderRule(
                UUID.randomUUID().toString(), text, matchType,
            ),
        )
        RuleTarget.WHITE_CONTENT -> copy(
            whitelistContent = whitelistContent + ContentRule(
                UUID.randomUUID().toString(), text,
            ),
        )
        RuleTarget.BLACK_CONTENT -> copy(
            blacklistContent = blacklistContent + ContentRule(
                UUID.randomUUID().toString(), text,
            ),
        )
    }
}

fun FilterConfig.updateRule(
    target: RuleTarget,
    index: Int,
    pattern: String,
    matchType: SenderMatchType = SenderMatchType.EXACT,
): FilterConfig {
    val text = pattern.trim()
    return when (target) {
        RuleTarget.WHITE_SENDER -> copy(
            whitelistSenders = whitelistSenders.mapIndexed { i, rule ->
                if (i == index) rule.copy(pattern = text, matchType = matchType) else rule
            },
        )
        RuleTarget.BLACK_SENDER -> copy(
            blacklistSenders = blacklistSenders.mapIndexed { i, rule ->
                if (i == index) rule.copy(pattern = text, matchType = matchType) else rule
            },
        )
        RuleTarget.WHITE_CONTENT -> copy(
            whitelistContent = whitelistContent.mapIndexed { i, rule ->
                if (i == index) rule.copy(template = text) else rule
            },
        )
        RuleTarget.BLACK_CONTENT -> copy(
            blacklistContent = blacklistContent.mapIndexed { i, rule ->
                if (i == index) rule.copy(template = text) else rule
            },
        )
    }
}

fun FilterConfig.deleteRule(target: RuleTarget, index: Int): FilterConfig = when (target) {
    RuleTarget.WHITE_SENDER -> copy(
        whitelistSenders = whitelistSenders.filterIndexed { i, _ -> i != index },
    )
    RuleTarget.BLACK_SENDER -> copy(
        blacklistSenders = blacklistSenders.filterIndexed { i, _ -> i != index },
    )
    RuleTarget.WHITE_CONTENT -> copy(
        whitelistContent = whitelistContent.filterIndexed { i, _ -> i != index },
    )
    RuleTarget.BLACK_CONTENT -> copy(
        blacklistContent = blacklistContent.filterIndexed { i, _ -> i != index },
    )
}

/** Moves a rule up (-1) or down (+1). Order is priority within its list. */
fun FilterConfig.moveRule(target: RuleTarget, index: Int, delta: Int): FilterConfig {
    val items = itemsFor(target)
    val to = index + delta
    if (index !in items.indices || to !in items.indices) return this
    return when (target) {
        RuleTarget.WHITE_SENDER -> {
            val list = whitelistSenders.toMutableList().apply { add(to, removeAt(index)) }
            copy(whitelistSenders = list)
        }
        RuleTarget.BLACK_SENDER -> {
            val list = blacklistSenders.toMutableList().apply { add(to, removeAt(index)) }
            copy(blacklistSenders = list)
        }
        RuleTarget.WHITE_CONTENT -> {
            val list = whitelistContent.toMutableList().apply { add(to, removeAt(index)) }
            copy(whitelistContent = list)
        }
        RuleTarget.BLACK_CONTENT -> {
            val list = blacklistContent.toMutableList().apply { add(to, removeAt(index)) }
            copy(blacklistContent = list)
        }
    }
}
