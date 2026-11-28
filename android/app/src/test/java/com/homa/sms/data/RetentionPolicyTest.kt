package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetentionPolicyTest {

    @Test
    fun `zero days keeps messages forever`() {
        assertNull(RetentionPolicy.cutoff(now = 1_000_000_000L, days = 0))
        assertNull(RetentionPolicy.cutoff(now = 1_000_000_000L, days = -5))
    }

    @Test
    fun `cutoff moves back by whole days`() {
        val now = 10L * 86_400_000L
        assertEquals(now - 30L * 86_400_000L, RetentionPolicy.cutoff(now, 30))
        assertEquals(now - 365L * 86_400_000L, RetentionPolicy.cutoff(now, 365))
    }

    @Test
    fun `options include forever and common windows`() {
        assertEquals(0, RetentionPolicy.options.first())
        assertEquals(listOf(0, 30, 90, 180, 365), RetentionPolicy.options)
    }
}
