package com.homa.sms.data

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveThreadTest {

    @After
    fun tearDown() {
        ActiveThread.clear()
    }

    @Test
    fun `only the open conversation counts as read`() {
        ActiveThread.enter("+989121234567")
        assertTrue(ActiveThread.isOpen("+989121234567"))
        assertFalse(ActiveThread.isOpen("+989129999999"))
    }

    @Test
    fun `a stale leave cannot clear the conversation that replaced it`() {
        // Pushing thread B can deliver thread A's pause after B has entered.
        ActiveThread.enter("+989121234567")
        ActiveThread.enter("+989120000000")
        ActiveThread.leave("+989121234567")
        assertTrue(ActiveThread.isOpen("+989120000000"))
    }

    @Test
    fun `leaving clears the open conversation`() {
        ActiveThread.enter("+989121234567")
        ActiveThread.leave("+989121234567")
        assertFalse(ActiveThread.isOpen("+989121234567"))
    }

    @Test
    fun `a blank address never registers`() {
        ActiveThread.enter("")
        assertFalse(ActiveThread.isOpen(""))
        assertFalse(ActiveThread.isOpen("+989121234567"))
    }
}
