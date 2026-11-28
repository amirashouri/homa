package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.homa_core.SenderMatchType

class RuleTextTest {

    @Test
    fun `normalization folds persian and arabic variants`() {
        assertEquals("تخفیف", RuleText.normalize("تـخـفـیـف"))
        assertEquals("یک", RuleText.normalize("يك"))
        assertEquals("20 درصد", RuleText.normalize("۲۰   درصد"))
        assertEquals("1234", RuleText.normalize("١٢٣٤"))
        assertEquals("snapp", RuleText.normalize("Snapp"))
    }

    @Test
    fun `wildcard-only templates are too broad`() {
        assertTrue(RuleText.isTooBroad("*"))
        assertTrue(RuleText.isTooBroad(" * * "))
        assertTrue(!RuleText.isTooBroad("تخفیف * درصد"))
        assertTrue(!RuleText.isTooBroad("0912"))
    }

    @Test
    fun `blank and duplicate rules are rejected`() {
        assertEquals(
            RuleValidation.EMPTY,
            RuleValidator.validate("   ", null, emptyList()),
        )
        assertEquals(
            RuleValidation.TOO_BROAD,
            RuleValidator.validate("*", null, emptyList()),
        )
        assertEquals(
            RuleValidation.DUPLICATE,
            RuleValidator.validate(
                "تـخـفـیـف ویژه",
                null,
                listOf(ExistingRule("تخفیف ویژه")),
            ),
        )
        assertEquals(
            RuleValidation.OK,
            RuleValidator.validate(
                "تخفیف ویژه",
                null,
                listOf(ExistingRule("تخفیف ویژه", SenderMatchType.EXACT)),
            ),
        )
    }
}
