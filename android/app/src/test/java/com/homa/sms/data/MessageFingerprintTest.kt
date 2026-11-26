package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessageFingerprintTest {

    @Test
    fun `fingerprint format is in or out plus address timestamp body`() {
        assertEquals(
            "in|+98912|1700000000000|سلام",
            MessageFingerprint.of("+98912", "سلام", 1_700_000_000_000, incoming = true),
        )
        assertEquals(
            "out|+98912|1700000000000|سلام",
            MessageFingerprint.of("+98912", "سلام", 1_700_000_000_000, incoming = false),
        )
    }

    @Test
    fun `direction is part of the identity`() {
        assertNotEquals(
            MessageFingerprint.of("123", "body", 1, incoming = true),
            MessageFingerprint.of("123", "body", 1, incoming = false),
        )
    }

    @Test
    fun `address and timestamp distinguish messages`() {
        assertNotEquals(
            MessageFingerprint.of("123", "body", 1, incoming = true),
            MessageFingerprint.of("456", "body", 1, incoming = true),
        )
        assertNotEquals(
            MessageFingerprint.of("123", "body", 1, incoming = true),
            MessageFingerprint.of("123", "body", 2, incoming = true),
        )
    }
}
