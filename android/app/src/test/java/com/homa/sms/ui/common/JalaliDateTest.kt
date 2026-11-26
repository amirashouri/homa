package com.homa.sms.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class JalaliDateTest {

    @Test
    fun `nowruz maps to the first day of Farvardin`() {
        assertEquals(JalaliDate.Date(1405, 1, 1), JalaliDate.fromGregorian(2026, 3, 21))
        assertEquals(JalaliDate.Date(1404, 1, 1), JalaliDate.fromGregorian(2025, 3, 21))
    }

    @Test
    fun `date before nowruz belongs to the previous Jalali year`() {
        assertEquals(JalaliDate.Date(1404, 12, 29), JalaliDate.fromGregorian(2026, 3, 20))
        assertEquals(JalaliDate.Date(1403, 12, 30), JalaliDate.fromGregorian(2025, 3, 20))
        assertEquals(JalaliDate.Date(1404, 10, 11), JalaliDate.fromGregorian(2026, 1, 1))
    }

    @Test
    fun `autumn date converts correctly`() {
        assertEquals(JalaliDate.Date(1405, 9, 5), JalaliDate.fromGregorian(2026, 11, 26))
        assertEquals(JalaliDate.Date(1405, 9, 4), JalaliDate.fromGregorian(2026, 11, 25))
    }

    @Test
    fun `historical date converts correctly`() {
        assertEquals(JalaliDate.Date(1378, 10, 11), JalaliDate.fromGregorian(2000, 1, 1))
    }

    @Test
    fun `all twelve month names exist`() {
        assertEquals(12, JalaliDate.monthNames.size)
        assertEquals("فروردین", JalaliDate.monthNames.first())
        assertEquals("اسفند", JalaliDate.monthNames.last())
    }
}
