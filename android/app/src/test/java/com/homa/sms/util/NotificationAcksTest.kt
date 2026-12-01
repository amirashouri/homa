package com.homa.sms.util

import com.homa.sms.data.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dismissing a notification acknowledges what it showed, without reading it:
 * the summary stops counting those messages, and a newer message brings the
 * conversation back.
 */
class NotificationAcksTest {

    @Test
    fun `a dismissed conversation is acknowledged up to its newest message`() {
        val acks = NotificationAcks.withDismissal(emptyMap(), "09121234567", 1_000)
        assertTrue(NotificationAcks.isAcknowledged(acks, "09121234567", 1_000))
        assertTrue(NotificationAcks.isAcknowledged(acks, "09121234567", 900))
        assertFalse(NotificationAcks.isAcknowledged(acks, "09121234567", 1_001))
    }

    @Test
    fun `a dismissal does not acknowledge another conversation`() {
        val acks = NotificationAcks.withDismissal(emptyMap(), "09121234567", 1_000)
        assertFalse(NotificationAcks.isAcknowledged(acks, "09351112233", 1_000))
    }

    @Test
    fun `dismissing the summary acknowledges every conversation`() {
        val acks = NotificationAcks.withDismissal(emptyMap(), address = null, upTo = 5_000)
        assertTrue(NotificationAcks.isAcknowledged(acks, "09121234567", 5_000))
        assertTrue(NotificationAcks.isAcknowledged(acks, "9830001234", 4_999))
        assertFalse(NotificationAcks.isAcknowledged(acks, "09121234567", 5_001))
    }

    @Test
    fun `an older dismissal does not lower the acknowledgement`() {
        val once = NotificationAcks.withDismissal(emptyMap(), "09121234567", 2_000)
        val twice = NotificationAcks.withDismissal(once, "09121234567", 1_000)
        assertEquals(once, twice)
        assertTrue(NotificationAcks.isAcknowledged(twice, "09121234567", 1_500))
        assertFalse(NotificationAcks.isAcknowledged(twice, "09121234567", 2_001))
    }

    @Test
    fun `only unacknowledged messages are left for the summary`() {
        val messages = listOf(
            message(address = "09121234567", timestamp = 3_000),
            message(address = "09121234567", timestamp = 2_000),
            message(address = "09351112233", timestamp = 1_000),
        )
        val acks = NotificationAcks.withDismissal(emptyMap(), "09121234567", 2_500)
        assertEquals(
            listOf(3_000L, 1_000L),
            NotificationAcks.unacknowledged(messages, acks).map { it.timestamp },
        )
    }

    @Test
    fun `pruning keeps the newest acknowledgements`() {
        val count = NotificationAcks.MAX_ENTRIES + 25
        val acks = (1..count).associate { "sender$it" to it.toLong() }
        val pruned = NotificationAcks.prune(acks)
        assertEquals(NotificationAcks.MAX_ENTRIES, pruned.size)
        assertTrue(pruned.containsKey("sender$count"))
        assertFalse(pruned.containsKey("sender1"))
    }

    @Test
    fun `a small set of acknowledgements is kept as it is`() {
        val acks = mapOf("09121234567" to 1_000L, NotificationAcks.ALL to 2_000L)
        assertEquals(acks, NotificationAcks.prune(acks))
    }

    private fun message(address: String, timestamp: Long) = MessageEntity(
        threadId = 1,
        address = address,
        body = "body",
        timestamp = timestamp,
        isSpam = false,
        read = false,
    )
}
