package com.homa.sms.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.homa.sms.MainActivity
import com.homa.sms.R
import com.homa.sms.data.HomaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Optional home-screen widget with the inbox unread count. It only reads the
 * local Room mirror; it never touches the network.
 */
class UnreadWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                UnreadWidget.update(context, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onEnabled(context: Context) {
        UnreadWidget.requestUpdate(context)
    }
}

object UnreadWidget {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { runCatching { update(appContext) } }
    }

    suspend fun update(context: Context, appWidgetIds: IntArray? = null) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = appWidgetIds ?: manager.getAppWidgetIds(
            ComponentName(context, UnreadWidgetProvider::class.java)
        )
        if (ids.isEmpty()) return

        val unread = HomaDatabase.get(context).messageDao().unreadInboxCount()
        val views = RemoteViews(context.packageName, R.layout.widget_unread).apply {
            setTextViewText(R.id.widget_count, unread.toString())
            setViewVisibility(
                R.id.widget_count,
                if (unread > 0) android.view.View.VISIBLE else android.view.View.GONE,
            )
            setTextViewText(
                R.id.widget_label,
                context.getString(
                    if (unread > 0) R.string.widget_label else R.string.widget_all_read
                ),
            )
            // RemoteViews cannot read app:tint, so tint the icon in code; the
            // color resource resolves light/dark for the current configuration.
            setInt(R.id.widget_icon, "setColorFilter", context.getColor(R.color.widget_accent))
            setOnClickPendingIntent(R.id.widget_root, openApp(context))
        }
        manager.updateAppWidget(ids, views)
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
