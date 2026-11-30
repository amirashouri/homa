package com.homa.sms.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderAddressTest {

    @Test
    fun `numeric senders can be looked up`() {
        assertTrue(SenderAddress.isNumeric("+989121234567"))
        assertTrue(SenderAddress.isNumeric("12345"))
    }

    @Test
    fun `alphabetic senders are never looked up`() {
        assertFalse(SenderAddress.isNumeric("Snapp"))
        assertFalse(SenderAddress.isNumeric("دیجی‌کالا"))
    }

    @Test
    fun `mixed alphanumeric senders are rejected`() {
        assertFalse(SenderAddress.isNumeric("1000Snapp"))
    }

    @Test
    fun `empty sender is rejected`() {
        assertFalse(SenderAddress.isNumeric(""))
    }

    @Test
    fun `rotating shortcodes share a stable prefix`() {
        // Ad senders rotate the last four digits from message to message.
        assertEquals("983000", SenderAddress.similarPrefix("9830001234"))
        assertEquals("983000", SenderAddress.similarPrefix("9830005678"))
        assertEquals("98300", SenderAddress.similarPrefix("983001234"))
        assertEquals("9830001", SenderAddress.similarPrefix("98300012345"))
        assertEquals("983000", SenderAddress.similarPrefix(" 9830001234 "))
    }

    @Test
    fun `phone numbers never get a prefix rule`() {
        // Blocking an operator or area prefix would hide unrelated people.
        assertNull(SenderAddress.similarPrefix("09123456789"))
        assertNull(SenderAddress.similarPrefix("02188888888"))
        assertNull(SenderAddress.similarPrefix("+989123456789"))
        assertNull(SenderAddress.similarPrefix("989123456789"))
        // Same numbers saved without their leading zero or country code.
        assertNull(SenderAddress.similarPrefix("9123456789"))
        assertNull(SenderAddress.similarPrefix("9301234567"))
        assertNull(SenderAddress.similarPrefix("9912345678"))
    }

    @Test
    fun `named and short senders keep exact rules only`() {
        assertNull(SenderAddress.similarPrefix("Snapp"))
        assertNull(SenderAddress.similarPrefix("983000"))
        assertNull(SenderAddress.similarPrefix("1000"))
        assertNull(SenderAddress.similarPrefix(""))
        // Eight digits leave only a four-digit prefix, far too broad.
        assertNull(SenderAddress.similarPrefix("98300012"))
    }
}
