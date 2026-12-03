package com.homa.sms.ui.conversations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationSearchScopeTest {

    @Test
    fun `inbox search widens to spam when asked`() {
        assertNull(conversationSpamScope(isSpam = false, includeSpamInSearch = true, search = "بانک"))
    }

    @Test
    fun `inbox stays inbox without the option or without a query`() {
        assertEquals(
            false,
            conversationSpamScope(isSpam = false, includeSpamInSearch = false, search = "بانک"),
        )
        assertEquals(
            false,
            conversationSpamScope(isSpam = false, includeSpamInSearch = true, search = "   "),
        )
    }

    @Test
    fun `spam and archive lists are never widened`() {
        assertEquals(true, conversationSpamScope(isSpam = true, includeSpamInSearch = true, search = "x"))
        assertNull(conversationSpamScope(isSpam = null, includeSpamInSearch = true, search = "x"))
    }
}
