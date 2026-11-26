package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {

    @Test
    fun `blank queries are ignored`() {
        val existing = listOf("bank")
        assertEquals(existing, SearchHistory.merge(existing, "  "))
    }

    @Test
    fun `new query goes first`() {
        assertEquals(listOf("otp", "bank"), SearchHistory.merge(listOf("bank"), "otp"))
    }

    @Test
    fun `duplicate query moves to the front without repeating`() {
        assertEquals(
            listOf("BANK", "otp"),
            SearchHistory.merge(listOf("otp", "bank"), "BANK"),
        )
    }

    @Test
    fun `queries are trimmed`() {
        assertEquals(listOf("bank"), SearchHistory.merge(emptyList(), "  bank  "))
    }

    @Test
    fun `history is capped`() {
        val existing = (1..20).map { "q$it" }
        assertEquals(SearchHistory.MAX, SearchHistory.merge(existing, "new").size)
    }
}
