package com.homa.sms

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * `sms:`/`smsto:` URIs are opaque, so asking them for a query parameter throws
 * and crashed the compose activity before it could forward the recipient. A
 * "send message" tap from the call log then only opened the app.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ComposeSmsActivityTest {

    private fun started(uri: String, action: String = Intent.ACTION_SENDTO): Intent {
        val activity = Robolectric.buildActivity(
            ComposeSmsActivity::class.java,
            Intent(action, Uri.parse(uri)),
        ).setup().get()
        return shadowOf(activity).nextStartedActivity
    }

    @Test
    fun `a call log compose intent forwards the number to the thread`() {
        val next = started("smsto:09121234567")
        assertEquals(MainActivity::class.java.name, next.component?.className)
        assertEquals("09121234567", next.getStringExtra("address"))
        // The host opens the compose page, not the recipient's thread.
        assertEquals(true, next.getBooleanExtra("compose", false))
        assertEquals(listOf("09121234567"), next.getStringArrayListExtra("addresses"))
        assertNull(next.getStringExtra("body"))
    }

    @Test
    fun `an opaque body parameter becomes the draft`() {
        val next = started("smsto:09121234567?body=hi%20there")
        assertEquals("09121234567", next.getStringExtra("address"))
        assertEquals("hi there", next.getStringExtra("body"))
    }

    @Test
    fun `a hierarchical uri carries the number in its authority`() {
        val next = started("sms://09129999999?body=hello")
        assertEquals("09129999999", next.getStringExtra("address"))
        assertEquals("hello", next.getStringExtra("body"))
    }

    @Test
    fun `comma separated recipients open the multi-recipient composer`() {
        val next = started("smsto:09121234567,09120000000")
        assertEquals(listOf("09121234567", "09120000000"), next.getStringArrayListExtra("addresses"))
    }
}
