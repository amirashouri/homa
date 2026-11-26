package com.homa.sms

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.SmsManager

/** ROLE_SMS component 4: RESPOND_VIA_MESSAGE from headless reply notifications. */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val address = intent?.data?.schemeSpecificPart
        val body = intent?.getStringExtra(Intent.EXTRA_TEXT)

        if (!address.isNullOrBlank() && !body.isNullOrBlank()) {
            try {
                val manager = SmsManager.getDefault()
                val parts = manager.divideMessage(body)
                if (parts.size > 1) {
                    manager.sendMultipartTextMessage(address, null, parts, null, null)
                } else {
                    manager.sendTextMessage(address, null, body, null, null)
                }
            } catch (_: Exception) {
                // Invalid destination or no SMS permission.
            }
        }

        stopSelf(startId)
        return START_NOT_STICKY
    }
}
