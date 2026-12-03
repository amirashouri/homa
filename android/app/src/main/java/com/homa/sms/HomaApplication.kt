package com.homa.sms

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.util.Log
import com.homa.sms.data.ConfigPaths
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.MessageSync
import com.homa.sms.data.SettingsStore
import com.homa.sms.util.ContactUtils
import com.homa.sms.widget.UnreadWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.loadConfig
import uniffi.homa_core.saveConfig
import java.io.File

class HomaApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ContactUtils.startObservingContacts(this)
        ensureDefaultRules()
        MessageSync.start(this)
        enforceRetention()
        // Keep the share sheet and home-screen widget current even when the
        // startup sync takes the fast path.
        ShareTargets.requestPublish(this)
        UnreadWidget.requestUpdate(this)
    }

    /** Applies the local auto-delete policy (7.6.9) on every cold start. */
    private fun enforceRetention() {
        val days = SettingsStore.get(this).settings.value.retentionDays
        if (days <= 0) return
        appScope.launch {
            runCatching { MessageRepository(this@HomaApplication).pruneByRetention(days) }
                .onFailure { Log.w(TAG, "Retention prune failed", it) }
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = getString(R.string.channel_description) }
        val mmsChannel = NotificationChannel(
            MMS_CHANNEL_ID,
            getString(R.string.mms_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.mms_channel_description) }
        manager.createNotificationChannels(listOf(channel, mmsChannel))
    }

    /**
     * Materializes Rust's default Persian rules on first launch, repairs an
     * unreadable file, and upgrades an untouched previous default so improved
     * shipped rules reach existing installs. A customized config is never
     * modified.
     *
     * Only the first launch (no rules file yet) runs synchronously, because the
     * sync that follows must classify against the shipped rules. Every later
     * start only needs the legacy-default upgrade check, which parses the file,
     * so it runs on [appScope] instead of blocking the first frame.
     */
    private fun ensureDefaultRules() {
        if (ConfigPaths.configFile(this).exists()) {
            appScope.launch { materializeDefaultRules() }
            return
        }
        materializeDefaultRules()
    }

    private fun materializeDefaultRules() {
        val file = ConfigPaths.configFile(this)
        val path = file.absolutePath

        val loaded = if (file.exists()) runCatching { loadConfig(path) }.getOrNull() else null
        if (loaded == null && file.exists()) {
            // A rules file that exists but cannot be parsed makes every
            // evaluation fail, which fails open and silently disables
            // filtering. Keep a copy for the user and start from defaults.
            Log.w(TAG, "Rules file is unreadable; restoring defaults")
            runCatching { file.renameTo(File(file.parentFile, "${file.name}.corrupt")) }
        }

        val defaults = runCatching { loadConfig(defaultsPath) }.getOrNull() ?: return
        val shouldWrite = loaded == null || isLegacyDefault(loaded)
        if (!shouldWrite) return

        runCatching { saveConfig(path, defaults) }
            .onFailure { Log.e(TAG, "Could not write default rules to $path", it) }
    }

    /** A path that never exists, so the Rust core hands back its defaults. */
    private val defaultsPath: String
        get() = File(filesDir, "homa_rules.defaults.json").absolutePath

    /**
     * The rules file still matches the previously shipped default, i.e. the
     * user has not customized it. Only then is replacing it safe.
     */
    private fun isLegacyDefault(config: FilterConfig): Boolean =
        !config.blockAllNamedSenders &&
            config.whitelistSenders.isEmpty() &&
            config.blacklistSenders.isEmpty() &&
            config.whitelistContent.map { it.template } == LEGACY_WHITELIST &&
            config.blacklistContent.map { it.template } == LEGACY_BLACKLIST

    companion object {
        private const val TAG = "HomaApplication"
        const val CHANNEL_ID = "homa_allowed_messages"
        const val MMS_CHANNEL_ID = "homa_mms"

        private val LEGACY_WHITELIST = listOf("رمز", "کد تایید", "تراکنش")
        private val LEGACY_BLACKLIST = listOf("لغو 11", "لغو11", "تخفیف * درصد")
    }
}
