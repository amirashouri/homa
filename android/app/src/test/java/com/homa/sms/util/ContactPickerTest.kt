package com.homa.sms.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactPickerTest {

    @Test
    fun `same number ignores spaces and dashes`() {
        assertTrue(ContactPicker.sameNumber("0912 345 6789", "0912-345-6789"))
        assertTrue(ContactPicker.sameNumber("+98 (912) 345-6789", "+989123456789"))
    }

    @Test
    fun `different numbers do not match`() {
        assertFalse(ContactPicker.sameNumber("09123456789", "09123456780"))
    }

    @Test
    fun `comparison key strips formatting`() {
        assertEquals("09123456789", ContactPicker.normalizeForCompare("0912 345 6789"))
    }
}
