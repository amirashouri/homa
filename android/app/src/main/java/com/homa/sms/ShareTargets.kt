package com.homa.sms

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.app.Person
import com.homa.sms.data.HomaDatabase
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Publishes the app's recent conversations as Android "Sharing Shortcuts", so
 * the system share sheet shows a direct row for each frequent contact. The
 * targets are plain-text shares; the address travels in [ShareTargetActivity].
 */
object ShareTargets {

    /** Keep a slot free under the platform's five-dynamic-shortcut budget. */
    private const val MAX_TARGETS = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Fire-and-forget refresh used from startup and after a sync. */
    fun requestPublish(context: Context) {
        val appContext = context.applicationContext
        scope.launch { runCatching { publish(appContext) } }
    }

    suspend fun publish(context: Context) {
        if (ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) <= 0) return

        val addresses = HomaDatabase.get(context)
            .messageDao()
            .recentConversationAddresses(MAX_TARGETS)

        // Direct-share targets are derived state: drop the previous set so a
        // contact that fell out of the recent list stops appearing.
        runCatching { ShortcutManagerCompat.removeAllDynamicShortcuts(context) }

        for (address in addresses) {
            val label = ContactUtils.displayName(context, address) ?: address
            if (label.isBlank()) continue
            val intent = Intent(context, ShareTargetActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(ShareTargetActivity.EXTRA_ADDRESS, address)
            }
            val shortcut = ShortcutInfoCompat.Builder(context, "share:$address")
                .setShortLabel(label.take(40))
                .setLongLabel(label.take(120))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_share_person))
                .setIntent(intent)
                .setLongLived(true)
                .setCategories(setOf(ShareTargetActivity.SHARE_CATEGORY))
                .setPerson(
                    Person.Builder()
                        .setName(label)
                        .setKey(address)
                        .build()
                )
                .build()
            runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
        }
    }
}
