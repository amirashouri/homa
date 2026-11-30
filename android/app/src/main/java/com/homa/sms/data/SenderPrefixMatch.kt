package com.homa.sms.data

/**
 * A conversation whose sender starts with an offered prefix, used to preview
 * the effect of a `StartsWith` block rule before applying it.
 */
data class SenderPrefixMatch(
    val address: String,
    val threadId: Long,
)
