package com.homa.sms.ui.rules

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.homa_core.ContentRule
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule

class RuleTargetTest {

    private fun config() = FilterConfig(
        blockAllNamedSenders = false,
        whitelistSenders = listOf(
            SenderRule("a", "Alpha", SenderMatchType.EXACT),
            SenderRule("b", "Beta", SenderMatchType.CONTAINS),
        ),
        whitelistContent = listOf(ContentRule("c", "رمز")),
        blacklistSenders = emptyList(),
        blacklistContent = listOf(ContentRule("d", "تخفیف")),
    )

    @Test
    fun `items expose index text and match type`() {
        val items = config().itemsFor(RuleTarget.WHITE_SENDER)
        assertEquals(listOf("Alpha", "Beta"), items.map { it.text })
        assertEquals(
            listOf(SenderMatchType.EXACT, SenderMatchType.CONTAINS),
            items.map { it.matchType },
        )
        assertEquals(listOf("رمز"), config().itemsFor(RuleTarget.WHITE_CONTENT).map { it.text })
        // The stable id is what the lazy rules list keys rows by across reorders.
        assertEquals(listOf("a", "b"), items.map { it.id })
        assertEquals(listOf("c"), config().itemsFor(RuleTarget.WHITE_CONTENT).map { it.id })
    }

    @Test
    fun `add appends and trims`() {
        val updated = config().addRule(RuleTarget.BLACK_SENDER, "  +98912  ")
        assertEquals(listOf("+98912"), updated.blacklistSenders.map { it.pattern })
        assertEquals(SenderMatchType.EXACT, updated.blacklistSenders.single().matchType)
    }

    @Test
    fun `update changes only the target entry`() {
        val updated = config().updateRule(RuleTarget.WHITE_SENDER, 1, "Gamma", SenderMatchType.STARTS_WITH)
        assertEquals("Alpha", updated.whitelistSenders[0].pattern)
        assertEquals("Gamma", updated.whitelistSenders[1].pattern)
        assertEquals(SenderMatchType.STARTS_WITH, updated.whitelistSenders[1].matchType)
    }

    @Test
    fun `move reorders and clamps at the edges`() {
        val down = config().moveRule(RuleTarget.WHITE_SENDER, 0, 1)
        assertEquals(listOf("Beta", "Alpha"), down.whitelistSenders.map { it.pattern })

        val blockedMove = config().moveRule(RuleTarget.WHITE_SENDER, 0, -1)
        assertEquals(listOf("Alpha", "Beta"), blockedMove.whitelistSenders.map { it.pattern })

        val outOfBounds = config().moveRule(RuleTarget.WHITE_CONTENT, 5, 1)
        assertEquals(config(), outOfBounds)
    }

    @Test
    fun `delete removes by index`() {
        val updated = config().deleteRule(RuleTarget.WHITE_SENDER, 0)
        assertEquals(listOf("Beta"), updated.whitelistSenders.map { it.pattern })
        val contentCleared = config().deleteRule(RuleTarget.BLACK_CONTENT, 0)
        assertEquals(emptyList<ContentRule>(), contentCleared.blacklistContent)
    }
}
