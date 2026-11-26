package com.homa.sms

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.homa.sms.data.ConfigPaths
import com.homa.sms.data.MessageSync
import uniffi.homa_core.loadConfig
import uniffi.homa_core.saveConfig

class HomaApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ensureDefaultRules()
        MessageSync.start(this)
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

    /** On first launch, materialize Rust's default Persian rules into the JSON config. */
    private fun ensureDefaultRules() {
        val file = ConfigPaths.configFile(this)
        if (file.exists()) return
        runCatching {
            val path = file.absolutePath
            saveConfig(path, loadConfig(path))
        }
    }

    companion object {
        const val CHANNEL_ID = "homa_allowed_messages"
        const val MMS_CHANNEL_ID = "homa_mms"
    }
}
