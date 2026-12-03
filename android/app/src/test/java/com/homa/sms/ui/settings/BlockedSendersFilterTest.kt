package com.homa.sms.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule

class BlockedSendersFilterTest {

    private fun rule(id: String, pattern: String) =
        SenderRule(id, pattern, SenderMatchType.EXACT)

    private val blocked = listOf(
        rule("a", "+989121234567"),
        rule("b", "9830001234"),
        rule("c", "بانک ملت"),
    )

    @Test
    fun `blank query keeps every blocked sender`() {
        assertEquals(blocked, filterBlockedSenders(blocked, ""))
        assertEquals(blocked, filterBlockedSenders(blocked, "   "))
    }

    @Test
    fun `matches a substring of the stored pattern`() {
        assertEquals(listOf("b"), filterBlockedSenders(blocked, "3000").map { it.id })
        assertEquals(listOf("c"), filterBlockedSenders(blocked, "ملت").map { it.id })
    }

    @Test
    fun `persian digits find an ascii stored number`() {
        assertEquals(listOf("b"), filterBlockedSenders(blocked, "۹۸۳۰۰۰").map { it.id })
    }

    @Test
    fun `arabic variants are normalized too`() {
        val withArabic = listOf(rule("d", "بیمه"))
        assertEquals(listOf("d"), filterBlockedSenders(withArabic, "بيمه").map { it.id })
    }

    @Test
    fun `no match returns an empty list`() {
        assertEquals(emptyList<SenderRule>(), filterBlockedSenders(blocked, "nope"))
    }
}
