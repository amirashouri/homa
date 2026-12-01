package com.homa.sms.data

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Room DAO behaviour on the JVM via Robolectric. These tests cover the 7.1.6
 * regression (a failed provider write must not merge senders) and the list
 * queries relied on by the conversation screen.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class MessageDaoTest {

    private lateinit var db: HomaDatabase
    private lateinit var dao: MessageDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, HomaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.messageDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `address paging isolates senders after a failed provider write`() = runBlocking {
        // threadId = 0 is what insertReceived stores when the provider write
        // fails; two unrelated senders can both have it.
        dao.insert(message(address = NUMBER_A, threadId = 0, body = "a1", timestamp = 1))
        dao.insert(message(address = NUMBER_A, threadId = 0, body = "a2", timestamp = 2))
        dao.insert(message(address = NUMBER_B, threadId = 0, body = "b1", timestamp = 3))

        val page = load(dao.pagingThreadByAddress(NUMBER_A))

        assertEquals(listOf("a2", "a1"), page.map { it.body })
        assertTrue(page.all { it.address == NUMBER_A })
    }

    @Test
    fun `conversation paging groups by address and filters spam`() = runBlocking {
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "one", timestamp = 10))
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "two", timestamp = 20, spam = true))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "three", timestamp = 30))

        val inbox = load(dao.pagingConversations(isSpam = false, archived = 0, query = null))
        val spam = load(dao.pagingConversations(isSpam = true, archived = 0, query = null))

        assertEquals(listOf(NUMBER_B, NUMBER_A), inbox.map { it.address })
        assertEquals("one", inbox.first { it.address == NUMBER_A }.snippet)
        assertEquals(listOf(NUMBER_A), spam.map { it.address })
    }

    @Test
    fun `setting spam updates every message of the sender`() = runBlocking {
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "one", timestamp = 1))
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "two", timestamp = 2))

        dao.setSpamForAddress(NUMBER_A, true)

        assertEquals(2, dao.allMessages().count { it.address == NUMBER_A && it.isSpam })
        assertEquals(1, dao.observeIsSpam(NUMBER_A).first())
    }

    @Test
    fun `direct share targets are recent non-spam conversations`() = runBlocking {
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "a", timestamp = 10))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "b", timestamp = 30))
        dao.insert(message(address = NUMBER_C, threadId = 3, body = "c", timestamp = 40, spam = true))

        val recent = dao.recentConversationAddresses(limit = 2)

        assertEquals(listOf(NUMBER_B, NUMBER_A), recent)
    }

    @Test
    fun `latest failed message ignores sent and incoming rows`() = runBlocking {
        dao.insert(
            message(
                address = NUMBER_A,
                threadId = 1,
                body = "ok",
                timestamp = 10,
                incoming = false,
                status = MessageStatus.SENT,
            )
        )
        dao.insert(
            message(
                address = NUMBER_A,
                threadId = 1,
                body = "bad",
                timestamp = 20,
                incoming = false,
                status = MessageStatus.FAILED,
            )
        )

        assertEquals("bad", dao.observeLatestFailed(NUMBER_A).first()?.body)
    }

    @Test
    fun `spam digest counts only received spam`() = runBlocking {
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "old", timestamp = 10, spam = true))
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "new", timestamp = 100, spam = true))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "inbox", timestamp = 100))
        dao.insert(
            message(
                address = NUMBER_C,
                threadId = 3,
                body = "our reply",
                timestamp = 100,
                spam = true,
                incoming = false,
            )
        )

        assertEquals(1, dao.observeSpamBlockedSince(since = 50).first())
        assertEquals(2, dao.observeSpamBlockedTotal().first())
    }

    @Test
    fun `top spam senders are grouped and ordered by message count`() = runBlocking {
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "a1", timestamp = 10, spam = true))
        dao.insert(message(address = NUMBER_A, threadId = 1, body = "a2", timestamp = 20, spam = true))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "b1", timestamp = 30, spam = true))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "b2", timestamp = 40, spam = true))
        dao.insert(message(address = NUMBER_B, threadId = 2, body = "b3", timestamp = 50, spam = true))
        dao.insert(message(address = NUMBER_C, threadId = 3, body = "inbox", timestamp = 60))

        val top = dao.observeTopSpamSenders(limit = 5).first()

        assertEquals(listOf(NUMBER_B, NUMBER_A), top.map { it.address })
        assertEquals(listOf(3, 2), top.map { it.count })
        assertEquals(2L, top.first { it.address == NUMBER_B }.threadId)
        assertEquals(listOf(NUMBER_B), dao.observeTopSpamSenders(limit = 1).first().map { it.address })
    }

    @Test
    fun `similar sender prefixes group conversations by address`() = runBlocking {
        dao.insert(message(address = "9830001234", threadId = 5, body = "one", timestamp = 10))
        dao.insert(message(address = "9830001234", threadId = 5, body = "two", timestamp = 20))
        dao.insert(message(address = "9830005678", threadId = 6, body = "three", timestamp = 30))
        dao.insert(message(address = "9831119999", threadId = 7, body = "other", timestamp = 40))
        dao.insert(message(address = NUMBER_A, threadId = 8, body = "mobile", timestamp = 50))

        val matches = dao.addressesWithPrefix("983000")

        assertEquals(listOf("9830001234", "9830005678"), matches.map { it.address })
        assertEquals(listOf(5L, 6L), matches.map { it.threadId })
    }

    @Test
    fun `optimistic sent never overwrites a result that arrived first`() = runBlocking {
        val failed = dao.insert(
            message(
                address = NUMBER_A,
                threadId = 1,
                body = "not sent",
                timestamp = 10,
                incoming = false,
                status = MessageStatus.FAILED,
            )
        )

        // The send call returns after the radio already reported the failure.
        dao.markSent(failed)

        assertEquals(MessageStatus.FAILED, dao.findById(failed)?.status)
    }

    @Test
    fun `a sent part repairs a failed row but a delivery report stays final`() = runBlocking {
        val failed = dao.insert(
            message(
                address = NUMBER_A,
                threadId = 1,
                body = "part went out",
                timestamp = 10,
                incoming = false,
                status = MessageStatus.FAILED,
            )
        )
        val delivered = dao.insert(
            message(
                address = NUMBER_B,
                threadId = 2,
                body = "arrived",
                timestamp = 20,
                incoming = false,
                status = MessageStatus.DELIVERED,
            )
        )

        dao.confirmSent(failed)
        dao.confirmSent(delivered)
        dao.markFailed(delivered, errorCode = 1)

        assertEquals(MessageStatus.SENT, dao.findById(failed)?.status)
        assertEquals(MessageStatus.DELIVERED, dao.findById(delivered)?.status)
    }

    @Test
    fun `a delivery report upgrades a failed message`() = runBlocking {
        val id = dao.insert(
            message(
                address = NUMBER_A,
                threadId = 1,
                body = "late delivery",
                timestamp = 10,
                incoming = false,
                status = MessageStatus.FAILED,
            )
        )

        dao.markDelivered(id)

        assertEquals(MessageStatus.DELIVERED, dao.findById(id)?.status)
    }

    private fun message(
        address: String,
        threadId: Long,
        body: String,
        timestamp: Long,
        spam: Boolean = false,
        incoming: Boolean = true,
        status: String = MessageStatus.RECEIVED,
    ) = MessageEntity(
        threadId = threadId,
        address = address,
        body = body,
        timestamp = timestamp,
        isSpam = spam,
        incoming = incoming,
        read = true,
        status = status,
    )

    private suspend fun <T : Any> load(source: PagingSource<Int, T>): List<T> {
        val result = source.load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = 100,
                placeholdersEnabled = false,
            )
        )
        return (result as PagingSource.LoadResult.Page).data
    }

    private companion object {
        const val NUMBER_A = "+989120000001"
        const val NUMBER_B = "+989120000002"
        const val NUMBER_C = "+989120000003"
    }
}
