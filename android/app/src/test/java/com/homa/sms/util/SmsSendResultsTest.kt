package com.homa.sms.util

import com.homa.sms.util.SmsSendResults.Verdict
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * A multipart SMS reports every part separately, and a single failing part must
 * not turn a message the recipient received into "Not sent".
 */
class SmsSendResultsTest {

    @Before
    fun setUp() {
        // The tracker is process-wide; do not leak state between tests.
        MESSAGE_IDS.forEach(SmsSendResults::clear)
    }

    @Test
    fun `a failed part leaves the message pending until every part fails`() {
        SmsSendResults.begin(MESSAGE, partCount = 3)

        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 3, ok = false))
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 1, 3, ok = false))
        assertEquals(Verdict.FAILED, SmsSendResults.record(MESSAGE, 2, 3, ok = false))
    }

    @Test
    fun `one successful part resolves the message as sent`() {
        SmsSendResults.begin(MESSAGE, partCount = 3)

        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 3, ok = false))
        assertEquals(Verdict.SENT, SmsSendResults.record(MESSAGE, 1, 3, ok = true))
        // The remaining part can still report a failure, but the message went
        // out, so it must never come back as FAILED.
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 2, 3, ok = false))
    }

    @Test
    fun `a single part message reports its own failure`() {
        SmsSendResults.begin(MESSAGE, partCount = 1)

        assertEquals(Verdict.FAILED, SmsSendResults.record(MESSAGE, 0, 1, ok = false))
    }

    @Test
    fun `a single part success is sent`() {
        SmsSendResults.begin(MESSAGE, partCount = 1)

        assertEquals(Verdict.SENT, SmsSendResults.record(MESSAGE, 0, 1, ok = true))
    }

    @Test
    fun `a result without earlier state uses the broadcast part count`() {
        // The process can be restarted between parts; the count travels in the
        // broadcast so a lone failure is still inconclusive.
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 2, ok = false))
        assertEquals(Verdict.FAILED, SmsSendResults.record(MESSAGE, 1, 2, ok = false))
    }

    @Test
    fun `a repeated result for the same part does not fail early`() {
        SmsSendResults.begin(MESSAGE, partCount = 2)

        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 2, ok = false))
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 2, ok = false))
    }

    @Test
    fun `begin resets the previous attempt`() {
        SmsSendResults.begin(MESSAGE, partCount = 2)
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 2, ok = false))

        SmsSendResults.begin(MESSAGE, partCount = 2)
        assertEquals(Verdict.SENT, SmsSendResults.record(MESSAGE, 0, 2, ok = true))
    }

    @Test
    fun `a delivery report drops the tracked parts`() {
        SmsSendResults.begin(MESSAGE, partCount = 2)
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 0, 2, ok = false))

        SmsSendResults.clear(MESSAGE)

        // A late failure of the other part is not enough to fail the message.
        assertEquals(Verdict.PENDING, SmsSendResults.record(MESSAGE, 1, 2, ok = false))
    }

    private companion object {
        const val MESSAGE = 42L
        val MESSAGE_IDS = 1L..64L
    }
}
