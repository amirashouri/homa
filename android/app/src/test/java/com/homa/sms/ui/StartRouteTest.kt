package com.homa.sms.ui

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Regression cover for the notification tap that opened an empty thread and
 * left the back arrow dead. Navigation Compose drops the arguments of a start
 * destination, so the route a notification asks for must be navigated to after
 * the graph exists: [RouteRequest] carries it, and [startRoute] builds it with
 * the sender address winning over the provider thread id.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class StartRouteTest {

    private fun route(
        address: String? = null,
        threadId: Long = -1L,
        addresses: List<String> = emptyList(),
        body: String? = null,
        shortcut: String? = null,
        compose: Boolean = false,
    ) = startRoute(
        initialAddress = address,
        initialThreadId = threadId,
        initialAddresses = addresses,
        initialBody = body,
        initialShortcut = shortcut,
        compose = compose,
    )

    @Test
    fun `notification opens the thread by address even when the thread id is known`() {
        assertEquals(
            "threadByAddress/09123456789",
            route(address = "09123456789", threadId = 42L),
        )
    }

    @Test
    fun `thread id is used only when no address is supplied`() {
        assertEquals("thread/42", route(threadId = 42L))
        assertEquals("thread/42?draft=hi", route(threadId = 42L, body = "hi"))
    }

    @Test
    fun `address is trimmed before it becomes a route`() {
        assertEquals("threadByAddress/Snapp", route(address = "  Snapp  "))
        assertEquals("threadByAddress/Snapp", route(addresses = listOf("Snapp", " Snapp ")))
    }

    @Test
    fun `draft is carried into the thread route`() {
        assertEquals(
            "threadByAddress/Snapp?draft=hello%20world",
            route(address = "Snapp", body = "hello world"),
        )
    }

    @Test
    fun `several recipients open the multi-recipient composer`() {
        assertEquals(
            "newMessage?body=&recipients=a%2Cb",
            route(addresses = listOf("a", "b")),
        )
    }

    @Test
    fun `a compose intent opens the composer even for one recipient`() {
        assertEquals(
            "newMessage?body=&recipients=09123456789",
            route(address = "09123456789", addresses = listOf("09123456789"), compose = true),
        )
        assertEquals(
            "newMessage?body=hi&recipients=09123456789%2CSnapp",
            route(addresses = listOf("09123456789", "Snapp"), body = "hi", compose = true),
        )
    }

    @Test
    fun `a compose intent without a recipient is still not a destination`() {
        assertEquals("conversations", route(compose = true))
    }

    @Test
    fun `a notification tap keeps opening the thread even with the compose flag off`() {
        assertEquals(
            "threadByAddress/09123456789",
            route(address = "09123456789", compose = false),
        )
    }

    @Test
    fun `the compose flag from the intent selects the composer`() {
        val request = RouteRequest.from(
            Intent()
                .putExtra("address", "09123456789")
                .putStringArrayListExtra("addresses", arrayListOf("09123456789"))
                .putExtra("compose", true)
        )
        assertEquals("newMessage?body=&recipients=09123456789", request?.route)
    }

    @Test
    fun `share intents without a recipient open the composer with the body`() {
        assertEquals("newMessage?body=hello", route(body = "hello"))
    }

    @Test
    fun `launcher shortcuts and plain launches keep their destinations`() {
        assertEquals("newMessage", route(shortcut = "new_message"))
        assertEquals("conversations", route())
    }

    @Test
    fun `after sending, the conversation that was written to opens`() {
        assertEquals("threadByAddress/09123456789", routeAfterSend(listOf("09123456789")))
        assertEquals("threadByAddress/Snapp", routeAfterSend(listOf(" Snapp ")))
    }

    @Test
    fun `a multi-recipient send has no single conversation to open`() {
        assertNull(routeAfterSend(listOf("09123456789", "Snapp")))
        assertNull(routeAfterSend(emptyList()))
        assertNull(routeAfterSend(listOf("   ")))
    }

    @Test
    fun `a plain launch is not a request`() {
        assertNull(RouteRequest.from(Intent()))
    }

    @Test
    fun `a notification becomes a request for the sender thread`() {
        val request = RouteRequest.from(
            Intent().putExtra("address", "09123456789").putExtra("threadId", 42L)
        )
        assertEquals("threadByAddress/09123456789", request?.route)
        assertFalse(request!!.openSpam)
    }

    @Test
    fun `an inbox shortcut is a request without a destination of its own`() {
        val request = RouteRequest.from(Intent().putExtra("homaShortcut", "open_spam"))
        assertEquals("conversations", request?.route)
        assertTrue(request!!.openSpam)
    }

    @Test
    fun `a compose intent becomes a request for the composer`() {
        val request = RouteRequest.from(
            Intent()
                .putStringArrayListExtra("addresses", arrayListOf("a", "b"))
                .putExtra("body", "hi")
        )
        assertEquals("newMessage?body=hi&recipients=a%2Cb", request?.route)
    }
}
