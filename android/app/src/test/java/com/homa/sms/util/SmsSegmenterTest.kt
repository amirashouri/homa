package com.homa.sms.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsSegmenterTest {

    @Test
    fun `empty body has no segments`() {
        val analysis = SmsSegmenter.analyze("")
        assertEquals(0, analysis.segments)
        assertEquals(SmsEncoding.GSM7, analysis.encoding)
        assertEquals(160, analysis.remaining)
    }

    @Test
    fun `gsm body fits one segment at 160`() {
        val analysis = SmsSegmenter.analyze("a".repeat(160))
        assertEquals(SmsEncoding.GSM7, analysis.encoding)
        assertEquals(1, analysis.segments)
        assertEquals(0, analysis.remaining)
    }

    @Test
    fun `gsm body over 160 becomes multipart`() {
        val analysis = SmsSegmenter.analyze("a".repeat(161))
        assertEquals(SmsEncoding.GSM7, analysis.encoding)
        assertEquals(2, analysis.segments)
        assertEquals(306 - 161, analysis.remaining)
    }

    @Test
    fun `gsm extension characters count twice`() {
        assertEquals(2, SmsSegmenter.analyze("€").length)
        assertEquals(3, SmsSegmenter.analyze("a€").length)
    }

    @Test
    fun `persian uses ucs2 and 70 units per segment`() {
        val single = SmsSegmenter.analyze("س".repeat(70))
        assertEquals(SmsEncoding.UCS2, single.encoding)
        assertEquals(1, single.segments)

        val multipart = SmsSegmenter.analyze("س".repeat(71))
        assertEquals(2, multipart.segments)
        assertEquals(134 - 71, multipart.remaining)
    }
}
