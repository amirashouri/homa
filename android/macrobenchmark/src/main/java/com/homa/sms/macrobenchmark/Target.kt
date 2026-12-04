package com.homa.sms.macrobenchmark

import androidx.benchmark.macro.MacrobenchmarkScope

/** The app under test; shared by every benchmark in this module. */
internal const val TARGET_PACKAGE = "com.homa.sms"

/**
 * Makes a fresh benchmark install usable: the test uninstalls the app when it
 * finishes, so every run starts without the SMS role or any runtime permission.
 * Without the role the app cannot read the telephony provider and the scroll
 * benchmarks measure an empty inbox; without the notification permission the
 * conversations screen shows its permission card at the top of the list, which
 * moves the rows and puts [ThreadScrollBenchmark]'s row lookup at risk.
 *
 * Best effort: an OEM may refuse either grant, and a device with no SMS history
 * stays empty regardless.
 */
internal fun MacrobenchmarkScope.prepareApp() {
    device.executeShellCommand("cmd role add-role-holder android.app.role.SMS $TARGET_PACKAGE")
    // Only exists on Android 13+, where it fails harmlessly on older devices.
    device.executeShellCommand("pm grant $TARGET_PACKAGE android.permission.POST_NOTIFICATIONS")
}
