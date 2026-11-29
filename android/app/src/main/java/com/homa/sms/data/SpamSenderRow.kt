package com.homa.sms.data

/**
 * One row of the Spam tab digest: a sender and how many received messages of
 * theirs the rules (or the user) put in Spam. [threadId] is carried so the card
 * can open the conversation even when the sender has a failed provider write.
 */
data class SpamSenderRow(
    val address: String,
    val count: Int,
    val threadId: Long,
)
