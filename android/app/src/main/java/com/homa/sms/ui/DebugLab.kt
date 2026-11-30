package com.homa.sms.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Entry point to the debug-only SMS test lab.
 *
 * The lab itself lives in the `debug` source set, which `main` cannot
 * reference. Probing for the component keeps the shared UI compiling for both
 * variants: [intent] returns null in release builds, where the activity does not
 * exist, and the top bars then simply omit the action.
 */
object DebugLab {

    /** Screen-reader label for the top-bar action. Developer-facing, so English. */
    const val LABEL = "SMS test lab"

    private const val ACTIVITY = "com.homa.sms.debug.SmsTestLabActivity"

    /** Explicit launch intent for the lab, or null when it is not installed. */
    fun intent(context: Context): Intent? = runCatching {
        val component = ComponentName(context.packageName, ACTIVITY)
        context.packageManager.getActivityInfo(component, 0)
        Intent().setComponent(component)
    }.getOrNull()
}
