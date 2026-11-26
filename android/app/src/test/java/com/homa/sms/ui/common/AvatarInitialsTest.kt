package com.homa.sms.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarInitialsTest {

    @Test
    fun `two words produce two initials`() {
        assertEquals("AR", AvatarInitials.of("Ali Reza"))
        assertEquals("SD", AvatarInitials.of("Sara Dehghani"))
    }

    @Test
    fun `single word produces one initial`() {
        assertEquals("S", AvatarInitials.of("Snapp"))
    }

    @Test
    fun `persian names keep their letters`() {
        assertEquals("هم", AvatarInitials.of("هما محمدی"))
    }

    @Test
    fun `extra whitespace is ignored`() {
        assertEquals("AR", AvatarInitials.of("   Ali   Reza  "))
    }

    @Test
    fun `blank label falls back to a question mark`() {
        assertEquals("?", AvatarInitials.of("   "))
        assertEquals("?", AvatarInitials.of(""))
    }
}
