package com.homa.sms.util

import android.Manifest
import android.content.Context
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * Contact names are cached per sender for the life of the process. Adding a
 * contact used to leave the cached "no such contact" answer in place, so a
 * conversation row kept showing the phone number until the app restarted. A
 * contacts change must drop those entries.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ContactUtilsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var contacts: FakeContactsProvider

    @Before
    fun setUp() {
        shadowOf(context as android.app.Application)
            .grantPermissions(Manifest.permission.READ_CONTACTS)
        contacts = FakeContactsProvider()
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, contacts)
    }

    @Test
    fun `a name cached as missing is re-read after contacts change`() {
        val sender = "+15550000001"
        assertNull(ContactUtils.displayName(context, sender))

        contacts.displayName = "New Contact"
        ContactUtils.refresh()

        assertEquals("New Contact", ContactUtils.displayName(context, sender))
    }

    @Test
    fun `a renamed contact replaces the cached name`() {
        val sender = "+15550000002"
        contacts.displayName = "Old Name"
        assertEquals("Old Name", ContactUtils.displayName(context, sender))

        contacts.displayName = "New Name"
        ContactUtils.refresh()

        assertEquals("New Name", ContactUtils.displayName(context, sender))
    }

    @Test
    fun `refresh wakes observers`() {
        val before = ContactUtils.contactChanges.value

        ContactUtils.refresh()

        assertTrue(ContactUtils.contactChanges.value > before)
    }

    @Test
    fun `permission state only refreshes when it flips`() {
        // Prime the known state, then bump once for the change to granted.
        ContactUtils.refreshIfContactsPermissionChanged(context)
        val primed = ContactUtils.contactChanges.value

        ContactUtils.refreshIfContactsPermissionChanged(context)

        assertEquals(primed, ContactUtils.contactChanges.value)
    }
}
