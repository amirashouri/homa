package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.homa_core.SenderMatchType

class SystemBlocklistImportTest {

    @Test
    fun `national number becomes a contains rule so every dialing prefix matches`() {
        assertEquals(
            ImportedSenderRule("9121234567", SenderMatchType.CONTAINS),
            blockedNumberRule("+989121234567"),
        )
        assertEquals(
            ImportedSenderRule("9121234567", SenderMatchType.CONTAINS),
            blockedNumberRule("00989121234567"),
        )
        assertEquals(
            ImportedSenderRule("9121234567", SenderMatchType.CONTAINS),
            blockedNumberRule("09121234567"),
        )
        assertEquals(
            ImportedSenderRule("9121234567", SenderMatchType.CONTAINS),
            blockedNumberRule("0912 123 4567"),
        )
    }

    @Test
    fun `landline keeps its area code`() {
        assertEquals(
            ImportedSenderRule("2188888888", SenderMatchType.CONTAINS),
            blockedNumberRule("021-8888 8888"),
        )
    }

    @Test
    fun `shortcode stays exact`() {
        assertEquals(
            ImportedSenderRule("9830001234", SenderMatchType.EXACT),
            blockedNumberRule("9830001234"),
        )
    }

    @Test
    fun `non Iranian international number keeps the plus sign`() {
        assertEquals(
            ImportedSenderRule("+15551234567", SenderMatchType.EXACT),
            blockedNumberRule("+1 (555) 123-4567"),
        )
    }

    @Test
    fun `named addresses are imported verbatim`() {
        assertEquals(
            ImportedSenderRule("spam@example.com", SenderMatchType.EXACT),
            blockedNumberRule(" spam@example.com "),
        )
    }

    @Test
    fun `wildcard and empty entries are rejected`() {
        assertNull(blockedNumberRule(""))
        assertNull(blockedNumberRule("   "))
        assertNull(blockedNumberRule("*"))
        assertNull(blockedNumberRule("0912*"))
    }

    @Test
    fun `plan skips saved contacts and rules that already exist`() {
        val existing = listOf(ExistingRule("9830001234", SenderMatchType.EXACT))
        val plan = planBlocklistImport(
            numbers = listOf("+989121234567", "09121234567", "9830001234", "09350000000"),
            existingRules = existing,
            isSavedContact = { it == "09350000000" },
        )

        assertEquals(listOf(ImportedSenderRule("9121234567", SenderMatchType.CONTAINS)), plan.rules)
        assertEquals(1, plan.alreadyBlocked)
        assertEquals(1, plan.savedContacts)
    }

    @Test
    fun `the same number in two formats is imported once`() {
        val plan = planBlocklistImport(
            numbers = listOf("+989121234567", "09121234567", "00989121234567"),
            existingRules = emptyList(),
            isSavedContact = { false },
        )

        assertEquals(1, plan.importable)
    }

    @Test
    fun `a contains rule is not treated as a duplicate of an exact rule`() {
        val plan = planBlocklistImport(
            numbers = listOf("09121234567"),
            existingRules = listOf(ExistingRule("9121234567", SenderMatchType.EXACT)),
            isSavedContact = { false },
        )

        assertTrue(plan.rules.single().matchType == SenderMatchType.CONTAINS)
    }

    @Test
    fun `progress reports every considered address`() {
        val seen = mutableListOf<Int>()
        planBlocklistImport(
            numbers = listOf("09121234567", "*", "9830001234"),
            existingRules = emptyList(),
            isSavedContact = { false },
            onProgress = { seen += it },
        )

        assertEquals(listOf(1, 2, 3), seen)
    }

    @Test
    fun `unusable entries are counted instead of silently dropped`() {
        val plan = planBlocklistImport(
            numbers = listOf("", "*", "09121234567"),
            existingRules = emptyList(),
            isSavedContact = { false },
        )

        assertEquals(2, plan.unusable)
        assertEquals(1, plan.importable)
    }
}
