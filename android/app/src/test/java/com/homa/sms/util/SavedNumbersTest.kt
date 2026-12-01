package com.homa.sms.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The contact index is only a candidate filter for a real phone lookup, so it
 * has to match at least as broadly as ContactsProvider: a saved number written
 * nationally, internationally or with separators must all be candidates.
 */
class SavedNumbersTest {

    private val contact = SavedNumbers.keysOf("+98 912 123 4567").toSet()

    @Test
    fun `a saved number matches every way it can be written`() {
        assertTrue(SavedNumbers.matches("+98 912 123 4567", contact))
        assertTrue(SavedNumbers.matches("+989121234567", contact))
        assertTrue(SavedNumbers.matches("989121234567", contact))
        assertTrue(SavedNumbers.matches("09121234567", contact))
        assertTrue(SavedNumbers.matches("9121234567", contact))
    }

    @Test
    fun `an unsaved number does not become a candidate`() {
        assertFalse(SavedNumbers.matches("09121112233", contact))
        assertFalse(SavedNumbers.matches("+46735228864", contact))
    }

    @Test
    fun `short saved numbers such as service numbers match only themselves`() {
        val keys = SavedNumbers.keysOf("110").toSet()
        assertTrue(SavedNumbers.matches("110", keys))
        assertFalse(SavedNumbers.matches("1100", keys))
    }

    @Test
    fun `a named sender has no number keys`() {
        assertTrue(SavedNumbers.keysOf("Snapp").isEmpty())
        assertFalse(SavedNumbers.matches("Snapp", contact))
    }
}
