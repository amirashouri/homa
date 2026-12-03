package com.homa.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.NotificationAcks
import com.homa.sms.util.Notifications
import com.homa.sms.util.SensitiveClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles inline reply, OTP copy, mark-read and dismissal from message
 * notifications.
 *
 * A dismissal is not a read: it records that the user has seen those messages,
 * so the summary stops repeating them until a newer message arrives.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Notifications.ACTION_COPY_CODE) {
            val code = intent.getStringExtra(Notifications.EXTRA_CODE) ?: return
            SensitiveClipboard.copy(context, code, label = "code")
            Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
            return
        }
        val address = intent.getStringExtra(Notifications.EXTRA_ADDRESS)
        if (action == Notifications.ACTION_DISMISSED) {
            val upTo = intent.getLongExtra(Notifications.EXTRA_UP_TO, System.currentTimeMillis())
            // Record the acknowledgement synchronously: it is one small
            // preferences write, and the process may be killed as soon as
            // onReceive returns. Only the summary rebuild needs a coroutine.
            try {
                NotificationAcks.acknowledge(context, address, upTo)
            } catch (t: Throwable) {
                Log.w(TAG, "Could not record the dismissed notification", t)
                return
            }
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            scope.launch {
                try {
                    Notifications.refreshSummary(appContext)
                } catch (t: Throwable) {
                    Log.w(TAG, "Could not refresh the notification summary", t)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        if (address == null) return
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
