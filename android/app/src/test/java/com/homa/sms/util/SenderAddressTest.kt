package com.homa.sms.util

import org.junit.Assert.assertFalse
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
}
