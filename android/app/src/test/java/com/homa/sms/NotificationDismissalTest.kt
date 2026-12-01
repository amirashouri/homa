package com.homa.sms

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.util.NotificationAcks
import com.homa.sms.util.Notifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Swiping a message notification away is an acknowledgement, not a read.
 *
 * The delete intents built by [Notifications] are explicit broadcasts, so this
 * drives the same receiver the system would and checks what it persisted. The
 * stored map is asserted per sender because [NotificationAcks.isAcknowledged]
 * also consults the summary's "everything" entry.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class NotificationDismissalTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `dismissing a conversation acknowledges only that sender`() {
        NotificationActionReceiver().onReceive(
            context,
            dismissed(address = "09120000001", upTo = 1_500),
        )

        val acks = NotificationAcks.all(context)
        assertEquals(1_500L, acks["09120000001"])
        assertNull(acks["09120000002"])
    }

    @Test
    fun `dismissing the summary acknowledges everything`() {
        NotificationActionReceiver().onReceive(
            context,
            dismissed(address = null, upTo = 5_000),
        )

        assertEquals(5_000L, NotificationAcks.all(context)[NotificationAcks.ALL])
    }

    @Test
    fun `an older dismissal does not lower an acknowledgement`() {
        NotificationActionReceiver().onReceive(
            context,
            dismissed(address = "09120000003", upTo = 3_000),
        )
        NotificationActionReceiver().onReceive(
            context,
            dismissed(address = "09120000003", upTo = 2_000),
        )

        assertEquals(3_000L, NotificationAcks.all(context)["09120000003"])
    }

    private fun dismissed(address: String?, upTo: Long) =
        Intent(context, NotificationActionReceiver::class.java).apply {
            action = Notifications.ACTION_DISMISSED
            putExtra(Notifications.EXTRA_UP_TO, upTo)
            if (address != null) putExtra(Notifications.EXTRA_ADDRESS, address)
        }
}
