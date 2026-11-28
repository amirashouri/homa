package com.homa.sms.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class KeyboardLanguageTest {

    @Test
    fun `persian subtypes follow right to left`() {
        assertEquals(true, KeyboardLanguage.isRtlLanguage("fa"))
        assertEquals(true, KeyboardLanguage.isRtlLanguage("fa-IR"))
        assertEquals(true, KeyboardLanguage.isRtlLanguage("fa_IR"))
    }

    @Test
    fun `other right to left keyboards too`() {
        assertEquals(true, KeyboardLanguage.isRtlLanguage("ar"))
        assertEquals(true, KeyboardLanguage.isRtlLanguage("he"))
        assertEquals(true, KeyboardLanguage.isRtlLanguage("ur-PK"))
    }

    @Test
    fun `latin keyboards stay left to right`() {
        assertEquals(false, KeyboardLanguage.isRtlLanguage("en"))
        assertEquals(false, KeyboardLanguage.isRtlLanguage("en-GB"))
        assertEquals(false, KeyboardLanguage.isRtlLanguage(" AZ "))
    }

    @Test
    fun `missing language is unknown`() {
        assertNull(KeyboardLanguage.isRtlLanguage(null))
        assertNull(KeyboardLanguage.isRtlLanguage(""))
        assertNull(KeyboardLanguage.isRtlLanguage("   "))
        assertNull(KeyboardLanguage.isRtlLanguage("-_"))
    }
}
