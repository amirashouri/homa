package com.homa.sms.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLinksTest {

    @Test
    fun `finds url email and phone`() {
        val body = "Visit https://homa.example/rules or mail support@homa.example, call 0912-345-6789"
        val links = MessageLinks.find(body)

        assertEquals(listOf(LinkKind.URL, LinkKind.EMAIL, LinkKind.PHONE), links.map { it.kind })
        assertEquals("https://homa.example/rules", links[0].text)
        assertEquals("support@homa.example", links[1].text)
        assertEquals("0912-345-6789", links[2].text)
    }

    @Test
    fun `link ranges point back to the body`() {
        val body = "کد را به 09123456789 بفرستید"
        val phone = MessageLinks.find(body).single()

        assertEquals("09123456789", body.substring(phone.start, phone.end))
    }

    @Test
    fun `adds scheme to www urls without one`() {
        val link = MessageLinks.find("www.homa.example").single()
        assertEquals(LinkKind.URL, link.kind)
        assertEquals("www.homa.example", link.text)
    }

    @Test
    fun `trims trailing punctuation from urls`() {
        val link = MessageLinks.find("See https://homa.example/rules.").single()
        assertEquals("https://homa.example/rules", link.text)
    }

    @Test
    fun `ignores short numeric codes`() {
        val links = MessageLinks.find("Your code is 12345")
        assertTrue(links.isEmpty())
    }

    @Test
    fun `does not treat a phone inside a url as a separate link`() {
        val links = MessageLinks.find("https://homa.example/09123456789")
        assertEquals(1, links.size)
        assertEquals(LinkKind.URL, links.single().kind)
    }
}
