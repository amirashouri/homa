package com.homa.sms.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the app's Baseline Profile on a connected device.
 *
 * Run with `./gradlew :app:generateBaselineProfile`. The profile is written to
 * `app/src/release/generated/baselineProfiles/` (`baseline-prof.txt` and
 * `startup-prof.txt`), which the release build packages so the first launch and
 * first fast scroll are not spent JIT-compiling the conversation list.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(packageName = "com.homa.sms", includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()

            val width = device.displayWidth
            val height = device.displayHeight

            // Let the default-SMS card finish its collapse animation.
            Thread.sleep(3_500)

            // Fast flings up the inbox and back down: the jankiest path.
            repeat(8) {
                device.swipe(
                    width / 2,
                    (height * 0.8).toInt(),
                    width / 2,
                    (height * 0.25).toInt(),
                    80,
                )
                device.waitForIdle()
            }
            repeat(4) {
                device.swipe(
                    width / 2,
                    (height * 0.25).toInt(),
                    width / 2,
                    (height * 0.8).toInt(),
                    80,
                )
                device.waitForIdle()
            }

            // Open the first conversation and scroll its messages.
            device.click(width / 2, (height * 0.36).toInt())
            device.waitForIdle()
            repeat(4) {
                device.swipe(
                    width / 2,
                    (height * 0.75).toInt(),
                    width / 2,
                    (height * 0.3).toInt(),
                    100,
                )
                device.waitForIdle()
            }
        }
    }
}
