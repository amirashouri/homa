package com.homa.sms.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class FormattersTest {

    private val us = Locale.US
    private val fa = Locale.forLanguageTag("fa-IR")

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, 0, 0)
        }.timeInMillis

    @Test
    fun `today produces today section`() {
        val now = millis(2026, 11, 26, 18)
        assertEquals(DaySection.Today, Formatters.daySection(millis(2026, 11, 26, 8), now, us))
    }

    @Test
    fun `yesterday produces yesterday section`() {
        val now = millis(2026, 11, 26, 18)
        assertEquals(
            DaySection.Yesterday,
            Formatters.daySection(millis(2026, 11, 25, 23), now, us),
        )
    }

    @Test
    fun `older date produces a labelled section`() {
        val now = millis(2026, 11, 26, 18)
        val section = Formatters.daySection(millis(2026, 11, 20, 10), now, us)
        assertTrue(section is DaySection.DateLabel)
        assertEquals("20 Nov", (section as DaySection.DateLabel).text)
    }

    @Test
    fun `same day ignores the time`() {
        assertTrue(Formatters.isSameDay(millis(2026, 11, 26, 0), millis(2026, 11, 26, 23)))
        assertTrue(!Formatters.isSameDay(millis(2026, 11, 26, 23), millis(2026, 11, 27, 0)))
    }

    @Test
    fun `list date shows time for today and date otherwise`() {
        val now = millis(2026, 11, 26, 18)
        assertEquals("15:30", Formatters.listDate(millis(2026, 11, 26, 15) + 30 * 60_000, now, us))
        assertEquals("24 Nov", Formatters.listDate(millis(2026, 11, 24, 9), now, us))
    }

    @Test
    fun `persian dates use the jalali calendar and persian digits`() {
        val now = millis(2026, 11, 26, 18)
        assertEquals("۵ آذر", Formatters.dateText(millis(2026, 11, 26, 9), now, fa))
        assertEquals("۴ آذر", Formatters.dateText(millis(2026, 11, 25, 9), now, fa))
    }

    @Test
    fun `persian date adds the year when it differs`() {
        val now = millis(2026, 11, 26, 18)
        assertEquals("۵ آذر ۱۴۰۴", Formatters.dateText(millis(2025, 11, 26, 9), now, fa))
    }

    @Test
    fun `full date time includes date and time`() {
        val timestamp = millis(2026, 11, 26, 15) + 30 * 60_000
        assertEquals("2026/11/26 15:30", Formatters.fullDateTime(timestamp, us))
        assertEquals("۱۴۰۵/۹/۵ ۱۵:۳۰", Formatters.fullDateTime(timestamp, fa))
    }

    @Test
    fun `persian digit conversion keeps other characters`() {
        assertEquals("۱۲۳ abc", Formatters.toPersianDigits("123 abc"))
    }
}
