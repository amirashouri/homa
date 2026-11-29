package com.homa.sms.ui.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.homa_core.ContentRule
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.RuleMatchKind
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule

class RuleMatchesTest {

    private val blackSender = SenderRule("s1", "983000", SenderMatchType.STARTS_WITH)
    private val whiteSender = SenderRule("s2", "Melli Bank", SenderMatchType.EXACT)
    private val blackContent = ContentRule("c1", "تخفیف * درصد")
    private val whiteContent = ContentRule("c2", "رمز")

    private val config = FilterConfig(
        blockAllNamedSenders = false,
        whitelistSenders = listOf(whiteSender),
        whitelistContent = listOf(whiteContent),
        blacklistSenders = listOf(blackSender),
        blacklistContent = listOf(blackContent),
    )

    @Test
    fun `blacklisted sender maps back to its rule`() {
        val found = config.findRule(explanation(RuleMatchKind.BLACKLIST_SENDER, "s1"))

        assertEquals(RuleTarget.BLACK_SENDER, found?.target)
        assertEquals("983000", found?.item?.text)
        assertEquals(SenderMatchType.STARTS_WITH, found?.item?.matchType)
        assertEquals(0, found?.item?.index)
    }

    @Test
    fun `blacklisted content maps back to its template`() {
        val found = config.findRule(explanation(RuleMatchKind.BLACKLIST_CONTENT, "c1"))

        assertEquals(RuleTarget.BLACK_CONTENT, found?.target)
        assertEquals("تخفیف * درصد", found?.item?.text)
        assertNull(found?.item?.matchType)
    }

    @Test
    fun `whitelist rules use the whitelist lists`() {
        assertEquals(
            RuleTarget.WHITE_SENDER,
            config.findRule(explanation(RuleMatchKind.WHITELIST_SENDER, "s2"))?.target,
        )
        assertEquals(
            RuleTarget.WHITE_CONTENT,
            config.findRule(explanation(RuleMatchKind.WHITELIST_CONTENT, "c2"))?.target,
        )
    }

    @Test
    fun `named sender and fallback steps have no editable rule`() {
        assertNull(config.findRule(explanation(RuleMatchKind.BLOCK_ALL_NAMED_SENDERS, null)))
        assertNull(config.findRule(explanation(RuleMatchKind.FALLBACK, null)))
    }

    @Test
    fun `an unknown rule id is ignored`() {
        assertNull(config.findRule(explanation(RuleMatchKind.BLACKLIST_CONTENT, "missing")))
    }

    @Test
    fun `existing excludes the rule being edited`() {
        val twoRules = config.copy(
            blacklistContent = listOf(
                blackContent,
                ContentRule("c3", "حراج"),
            ),
        )

        val found = twoRules.findRule(explanation(RuleMatchKind.BLACKLIST_CONTENT, "c1"))

        assertEquals(1, found?.existing?.size)
        assertEquals("حراج", found?.existing?.single()?.text)
    }

    private fun explanation(kind: RuleMatchKind, ruleId: String?) = FilterExplanation(
        verdict = FilterVerdict.JUNK,
        kind = kind,
        ruleId = ruleId,
        ruleText = "text",
    )
}
