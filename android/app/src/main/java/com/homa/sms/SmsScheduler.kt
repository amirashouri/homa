package com.homa.sms

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.homa.sms.data.MessageRepository

/** Alarm-backed scheduled sends. Delivery can be delayed by Doze/inexact alarms. */
object SmsScheduler {

    const val EXTRA_SCHEDULED_ID = "scheduledId"

    // Lint cannot see the canScheduleExactAlarms() guard through the branch
    // below; the call is permission-safe either way because the guard falls
    // back to an inexact alarm and the catch handles a late revocation.
    @SuppressLint("MissingPermission")
    fun schedule(context: Context, id: Long, atMillis: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = alarmIntent(context, id)
        val triggerAt = atMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        try {
            // Exact alarms need SCHEDULE_EXACT_ALARM from Android 12; without
            // the grant we fall back to an inexact alarm instead of failing.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                manager.canScheduleExactAlarms()
            ) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent,
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent,
                )
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, id: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(alarmIntent(context, id))
    }

    /** Delivers or reschedules every stored item; used at boot. */
    suspend fun restoreAll(context: Context) {
        val repository = MessageRepository(context)
        val now = System.currentTimeMillis()
        for (item in repository.allScheduled()) {
            if (item.scheduledAt <= now) {
                deliver(context, repository, item.id)
            } else {
                schedule(context, item.id, item.scheduledAt)
            }
        }
    }

    suspend fun deliver(context: Context, id: Long) {
        deliver(context, MessageRepository(context), id)
    }

    private suspend fun deliver(
        context: Context,
        repository: MessageRepository,
        id: Long,
    ) {
        val item = repository.scheduled(id) ?: return
        if (item.scheduledAt > System.currentTimeMillis() + 5_000L) {
            schedule(context, id, item.scheduledAt)
            return
        }
        repository.deleteScheduled(id)
        try {
            repository.send(item.address, item.body, item.subscriptionId)
        } catch (t: Throwable) {
            Log.w(TAG, "Scheduled send failed", t)
        }
    }

    private fun alarmIntent(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = ScheduledSmsReceiver.ACTION_SEND_SCHEDULED
            putExtra(EXTRA_SCHEDULED_ID, id)
        }
        return PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val TAG = "SmsScheduler"
}
