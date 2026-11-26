package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Alarm target for a scheduled message. */
class ScheduledSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_SCHEDULED) return
        val id = intent.getLongExtra(SmsScheduler.EXTRA_SCHEDULED_ID, -1L)
        if (id <= 0) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        scope.launch {
            try {
                SmsScheduler.deliver(appContext, id)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not deliver scheduled message", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SEND_SCHEDULED = "com.homa.sms.action.SEND_SCHEDULED"
        private const val TAG = "ScheduledSmsReceiver"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
