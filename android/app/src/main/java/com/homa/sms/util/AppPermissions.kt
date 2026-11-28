package com.homa.sms.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Permission groups shown by the onboarding screen (7.6.3). */
enum class PermissionGroup(val required: Boolean) {
    SMS(true),
    CONTACTS(false),
    NOTIFICATIONS(true),
    PHONE_STATE(false),
}

object AppPermissions {

    /** Runtime permissions requested together for SMS access. */
    val smsPermissions = listOf(
        Manifest.permission.READ_SMS,
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.SEND_SMS,
    )

    fun groupPermissions(group: PermissionGroup): List<String> = when (group) {
        PermissionGroup.SMS -> smsPermissions
        PermissionGroup.CONTACTS -> listOf(Manifest.permission.READ_CONTACTS)
        PermissionGroup.NOTIFICATIONS -> listOf(Manifest.permission.POST_NOTIFICATIONS)
        PermissionGroup.PHONE_STATE -> listOf(Manifest.permission.READ_PHONE_STATE)
    }

    fun isGranted(context: Context, group: PermissionGroup): Boolean = when (group) {
        PermissionGroup.NOTIFICATIONS ->
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        PermissionGroup.SMS, PermissionGroup.CONTACTS, PermissionGroup.PHONE_STATE ->
            groupPermissions(group).all { permission ->
                ContextCompat.checkSelfPermission(context, permission) ==
                    PackageManager.PERMISSION_GRANTED
            }
    }

    fun missingRequired(context: Context): List<PermissionGroup> =
        PermissionGroup.entries.filter { it.required && !isGranted(context, it) }

    /** POST_NOTIFICATIONS only exists from API 33; older devices use app-wide settings. */
    fun notificationsPermissionRequestable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}
