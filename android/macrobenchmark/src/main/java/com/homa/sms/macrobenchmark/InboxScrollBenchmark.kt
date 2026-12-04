package com.homa.sms.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing while flinging the conversation list, the jankiest screen.
 *
 * Requires a seeded device: an empty inbox has nothing to scroll, and a list
 * that fits on one screen renders no new frames at all — `FrameTimingMetric`
 * then fails with "Observed no renderthread slices". Seed one with the debug
 * build's Homa SMS Lab, or on an emulator with
 * `adb emu sms send 9830001234 "..."` a few dozen times. Seeded bodies must be
 * messages the filter *allows* (an OTP, a personal message): a body matching a
 * blacklist template like "تخفیف" is filed under Spam and leaves the inbox
 * empty.
 */
@RunWith(AndroidJUnit4::class)
class InboxScrollBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollInbox() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.DEFAULT,
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            prepareApp()
            startActivityAndWait()
            // Let the first provider import commit; the fling must land on a
            // populated list rather than the import card.
            Thread.sleep(3_000)
        },
    ) {
        repeat(4) {
            device.swipe(
                device.displayWidth / 2,
                (device.displayHeight * 0.8).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.25).toInt(),
                60,
            )
            device.waitForIdle()
        }
    }
}
