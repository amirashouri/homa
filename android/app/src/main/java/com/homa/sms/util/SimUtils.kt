package com.homa.sms.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SimInfo(
    val subscriptionId: Int,
    val label: String,
)

object SimUtils {

    /**
     * Returns the active SIMs. The list is empty until READ_PHONE_STATE is
     * granted, in which case the composer simply hides the SIM selector and
     * sends with the system default subscription.
     */
    fun active(context: Context): List<SimInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java)
                ?: return emptyList()
            manager.activeSubscriptionInfoList.orEmpty()
                .sortedBy { it.simSlotIndex }
                .mapNotNull { it.toSimInfo() }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun defaultSubscriptionId(context: Context): Int? {
        val defaultId = try {
            SubscriptionManager.getDefaultSmsSubscriptionId()
        } catch (_: Exception) {
            SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        val sims = active(context)
        return sims.firstOrNull { it.subscriptionId == defaultId }?.subscriptionId
            ?: sims.firstOrNull()?.subscriptionId
    }

    fun labelFor(context: Context, subscriptionId: Int?): String? {
        if (subscriptionId == null || subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return null
        }
        return active(context).firstOrNull { it.subscriptionId == subscriptionId }?.label
    }

    private fun SubscriptionInfo.toSimInfo(): SimInfo? {
        if (subscriptionId < 0) return null
        val name = displayName?.toString()?.trim().orEmpty()
        val label = name.ifEmpty { "SIM ${simSlotIndex + 1}" }
        return SimInfo(subscriptionId = subscriptionId, label = label)
    }
}
