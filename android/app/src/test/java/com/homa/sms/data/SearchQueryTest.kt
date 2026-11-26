package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {

    @Test
    fun `empty query matches everything`() {
        assertEquals("%", SearchQuery.likePattern(""))
        assertEquals("%", SearchQuery.likePattern("   "))
    }

    @Test
    fun `blank query returns null for conversation paging`() {
        assertNull(SearchQuery.likePatternOrNull(""))
        assertNull(SearchQuery.likePatternOrNull("   "))
        assertEquals("%banana%", SearchQuery.likePatternOrNull(" banana "))
    }

    @Test
    fun `plain query is wrapped in wildcards`() {
        assertEquals("%banana%", SearchQuery.likePattern("banana"))
    }

    @Test
    fun `query is trimmed`() {
        assertEquals("%banana%", SearchQuery.likePattern("  banana  "))
    }

    @Test
    fun `like wildcards are escaped`() {
        assertEquals("%50\\%\\%%", SearchQuery.likePattern("50%%"))
        assertEquals("%a\\_b%", SearchQuery.likePattern("a_b"))
    }

    @Test
    fun `backslash is escaped before percent`() {
        assertEquals("%a\\\\\\%b%", SearchQuery.likePattern("a\\%b"))
    }

    @Test
    fun `persian query is preserved`() {
        assertEquals("%تخفیف%", SearchQuery.likePattern("تخفیف"))
    }
}
