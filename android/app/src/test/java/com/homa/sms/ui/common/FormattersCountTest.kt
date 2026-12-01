package com.homa.sms.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Import totals are five figures on a real device, so they need grouping. */
class FormattersCountTest {

    @Test
    fun `counts are grouped for the locale`() {
        assertEquals("12", Formatters.count(12, Locale.US))
        assertEquals("8,970", Formatters.count(8970, Locale.US))
    }

    @Test
    fun `persian counts use persian digits`() {
        val text = Formatters.count(8970, Locale.forLanguageTag("fa-IR"))
        assertFalse("no ASCII digits: $text", text.any { it in '0'..'9' })
        assertTrue("starts with a Persian eight: $text", text.startsWith('۸'))
        assertTrue(
            "thousands are separated: $text",
            text.any { it == '٬' || it == ',' || it == '.' },
        )
    }
}
