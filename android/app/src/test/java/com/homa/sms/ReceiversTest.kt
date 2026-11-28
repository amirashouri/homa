package com.homa.sms

import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.util.SmsSender
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Receivers must ignore broadcasts they did not ask for (and especially must
 * not start a coroutine that touches the provider or Rust core for them).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ReceiversTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `sms receiver ignores non-deliver broadcasts`() {
        SmsReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        SmsReceiver().onReceive(context, Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION))
    }

    @Test
    fun `status receiver ignores results without a message id`() {
        SmsStatusReceiver().onReceive(
            context,
            Intent(SmsSender.ACTION_DELIVERED),
        )
        SmsStatusReceiver().onReceive(
            context,
            Intent(SmsSender.ACTION_SENT).putExtra(SmsSender.EXTRA_MESSAGE_ID, 0L),
        )
    }

    @Test
    fun `scheduled receiver ignores other alarms`() {
        ScheduledSmsReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        ScheduledSmsReceiver().onReceive(
            context,
            Intent(ScheduledSmsReceiver.ACTION_SEND_SCHEDULED),
        )
    }

    @Test
    fun `boot receiver ignores other broadcasts`() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
    }
}
