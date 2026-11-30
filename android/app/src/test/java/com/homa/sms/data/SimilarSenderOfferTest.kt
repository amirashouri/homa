package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimilarSenderOfferTest {

    @Test
    fun `no other conversations means no offer`() {
        assertNull(similarSenderOffer("983000", emptyList()))
    }

    @Test
    fun `offer counts every match and previews the first three`() {
        val matches = (1..5).map { index ->
            SenderPrefixMatch(address = "983000123$index", threadId = index.toLong())
        }

        val offer = similarSenderOffer("983000", matches)!!

        assertEquals("983000", offer.prefix)
        assertEquals(5, offer.otherConversations)
        assertEquals(listOf("9830001231", "9830001232", "9830001233"), offer.examples)
    }
}
