package com.homa.sms

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.homa.sms.data.MessageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** ROLE_SMS component 4: RESPOND_VIA_MESSAGE from headless reply notifications. */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val targets = intent?.data?.schemeSpecificPart
            ?.substringBefore('?')
            ?.split(',', ';')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val body = intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent?.getStringExtra("sms_body")

        if (targets.isNotEmpty() && !body.isNullOrBlank()) {
            val appContext = applicationContext
            scope.launch {
                try {
                    val repository = MessageRepository(appContext)
                    targets.forEach { address ->
                        repository.send(address, body)
                    }
                } finally {
                    stopSelf(startId)
                }
            }
        } else {
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
