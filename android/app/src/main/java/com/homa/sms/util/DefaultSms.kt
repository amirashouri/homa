package com.homa.sms.util

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.provider.Telephony

/**
 * Single source of truth for the default-SMS role. RoleManager exists on
 * API 29+; older devices fall back to `sms_default_application`.
 */
object DefaultSms {

    fun isDefault(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            return roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        }
        @Suppress("DEPRECATION")
        val current = Settings.Secure.getString(
            context.contentResolver,
            "sms_default_application",
        )
        return current == context.packageName
    }

    /** Null when the platform has no way to ask (very old or restricted OEMs). */
    fun requestIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
                ?.createRequestRoleIntent(RoleManager.ROLE_SMS)
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
        }
}
