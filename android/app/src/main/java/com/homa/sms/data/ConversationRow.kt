package com.homa.sms.data

/**
 * Projection used by the paged conversation list. Thread flags are 0/1 because
 * the list query aggregates them with MAX(); [unreadOverride] is nullable.
 */
data class ConversationRow(
    val address: String,
    val snippet: String?,
    val timestamp: Long,
    val unreadCount: Int,
    val threadId: Long,
    val isSpam: Int = 0,
    val pinned: Int = 0,
    val archived: Int = 0,
    val muted: Int = 0,
    val blocked: Int = 0,
    val unreadOverride: Int? = null,
)

/**
 * Whether a row should be shown as unread. An explicit "mark unread" override
 * wins over the provider's read flags; otherwise the unread message count does.
 */
fun effectiveUnread(unreadCount: Int, unreadOverride: Boolean?): Boolean =
    unreadOverride ?: (unreadCount > 0)
