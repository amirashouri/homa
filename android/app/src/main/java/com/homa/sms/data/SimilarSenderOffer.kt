package com.homa.sms.data

/**
 * A suggestion shown after an exact sender block: every stored conversation
 * whose sender shares [prefix] can be blocked at once with a `StartsWith` rule.
 *
 * Only offered when at least one *other* conversation matches, so the dialog
 * never asks the user to confirm something that would change nothing.
 */
data class SimilarSenderOffer(
    /** The `StartsWith` pattern, for example `983000`. */
    val prefix: String,
    /** Matching conversations other than the one that was just blocked. */
    val otherConversations: Int,
    /** A few matching addresses, so the dialog previews what will change. */
    val examples: List<String>,
)

/** Builds the offer for [prefix], or null when [others] is empty. */
fun similarSenderOffer(prefix: String, others: List<SenderPrefixMatch>): SimilarSenderOffer? =
    if (others.isEmpty()) {
        null
    } else {
        SimilarSenderOffer(
            prefix = prefix,
            otherConversations = others.size,
            examples = others.take(EXAMPLE_LIMIT).map { it.address },
        )
    }

/** More addresses than this are summarised as a count in the dialog. */
private const val EXAMPLE_LIMIT = 3
