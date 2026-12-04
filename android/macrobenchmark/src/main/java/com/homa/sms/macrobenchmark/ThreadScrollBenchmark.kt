package com.homa.sms.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing while scrolling one conversation's messages.
 *
 * Needs the same seeded device as [InboxScrollBenchmark], plus a conversation
 * with enough messages to overflow its screen: the setup opens the top row of
 * the inbox, so a one-message thread scrolls nothing and `FrameTimingMetric`
 * fails with "Observed no renderthread slices".
 */
@RunWith(AndroidJUnit4::class)
class ThreadScrollBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollThread() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.DEFAULT,
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            prepareApp()
            startActivityAndWait()
            // Let the first provider import commit before a row is tapped.
            Thread.sleep(3_000)
            firstConversationRow().click()
            device.waitForIdle()
            // The thread pager loads its first page from Room after the tap.
            Thread.sleep(2_000)
        },
    ) {
        // Reverse-layout thread: an upward fling walks into older messages.
        repeat(4) {
            device.swipe(
                device.displayWidth / 2,
                (device.displayHeight * 0.75).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.3).toInt(),
                100,
            )
            device.waitForIdle()
        }
    }

    /**
     * The top conversation row. Conversation rows are the only clickable nodes
     * that span the display below the tabs — the top bar and row menus hold
     * narrow buttons — so this survives a different font scale or row height
     * better than a hard-coded tap point.
     */
    private fun MacrobenchmarkScope.firstConversationRow() =
        device.findObjects(By.clickable(true))
            .filter { it.visibleBounds.width() >= (device.displayWidth * 0.9f).toInt() }
            .filter { it.visibleBounds.top > (device.displayHeight * 0.15f).toInt() }
            .minByOrNull { it.visibleBounds.top }
            ?: error("No conversation row on screen; seed the inbox before benchmarking")
}
