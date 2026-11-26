package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Handles inline reply and mark-read actions from message notifications. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val address = intent.getStringExtra(Notifications.EXTRA_ADDRESS) ?: return
        val action = intent.action ?: return
        if (action != Notifications.ACTION_REPLY && action != Notifications.ACTION_MARK_READ) {
            return
        }

        val reply = if (action == Notifications.ACTION_REPLY) {
            RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(Notifications.KEY_REPLY)
                ?.toString()
                ?.trim()
        } else {
            null
        }
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        scope.launch {
            val repository = MessageRepository(appContext)
            try {
                if (!reply.isNullOrEmpty()) {
                    repository.send(address, reply)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Inline reply failed", t)
            } finally {
                try {
                    repository.markRead(address)
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not mark replied thread read", t)
                }
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "NotificationAction"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
