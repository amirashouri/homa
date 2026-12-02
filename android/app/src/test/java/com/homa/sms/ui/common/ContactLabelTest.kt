package com.homa.sms.ui.common

import android.Manifest
import android.content.Context
import android.provider.ContactsContract
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.FakeContactsProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * The conversation row rendered the sender address until the process died when
 * a contact was added after the number had been cached as unknown.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ContactLabelTest {

    @get:Rule
    val compose = createComposeRule()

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
    fun `label picks up a contact added while it is on screen`() {
        val sender = "+15550000020"
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                Text(rememberContactLabel(sender))
            }
        }
        compose.onNodeWithText(sender).assertExists()

        contacts.displayName = "Saved Contact"
        ContactUtils.refresh()

        compose.waitUntil(timeoutMillis = 2_000) {
            compose.onAllNodesWithText("Saved Contact").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `label returns to the number when the contact is deleted`() {
        val sender = "+15550000021"
        contacts.displayName = "Saved Contact"
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                Text(rememberContactLabel(sender))
            }
        }
        compose.waitUntil(timeoutMillis = 2_000) {
            compose.onAllNodesWithText("Saved Contact").fetchSemanticsNodes().isNotEmpty()
        }

        contacts.displayName = null
        ContactUtils.refresh()

        compose.waitUntil(timeoutMillis = 2_000) {
            compose.onAllNodesWithText(sender).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
