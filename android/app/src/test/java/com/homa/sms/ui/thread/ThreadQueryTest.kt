package com.homa.sms.ui.thread

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression guard for 7.1.6: `threadId = 0` means the provider write failed,
 * so the screen must load by address instead of by id.
 */
class ThreadQueryTest {

    @Test
    fun `zero thread id always falls back to the address query`() {
        assertEquals(ThreadQuery.ADDRESS, threadQuery(threadId = 0L, query = ""))
        assertEquals(ThreadQuery.ADDRESS_SEARCH, threadQuery(threadId = 0L, query = "salam"))
        assertEquals(ThreadQuery.ADDRESS, threadQuery(threadId = -1L, query = ""))
    }

    @Test
    fun `real thread ids use thread queries`() {
        assertEquals(ThreadQuery.THREAD, threadQuery(threadId = 42L, query = ""))
        assertEquals(ThreadQuery.THREAD_SEARCH, threadQuery(threadId = 42L, query = "salam"))
    }
}
