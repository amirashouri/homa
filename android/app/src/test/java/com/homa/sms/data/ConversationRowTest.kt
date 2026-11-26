package com.homa.sms.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationRowTest {

    @Test
    fun `unread count marks the conversation unread`() {
        assertTrue(effectiveUnread(unreadCount = 2, unreadOverride = null))
        assertFalse(effectiveUnread(unreadCount = 0, unreadOverride = null))
    }

    @Test
    fun `explicit override wins over provider read flags`() {
        assertTrue(effectiveUnread(unreadCount = 0, unreadOverride = true))
        assertFalse(effectiveUnread(unreadCount = 5, unreadOverride = false))
    }
}
