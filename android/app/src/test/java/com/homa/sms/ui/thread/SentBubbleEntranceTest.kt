package com.homa.sms.ui.thread

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class SentBubbleEntranceTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the bubble settles once and reports it`() {
        var finished = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SentBubbleEntrance(
                    animate = true,
                    onFinished = { finished += 1 },
                ) {
                    Text("hello")
                }
            }
        }

        // The bubble is part of the list from the first frame, even while it
        // is still transparent and rising.
        compose.onNodeWithText("hello").assertExists()

        compose.mainClock.advanceTimeBy(2_000)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(1, finished)
    }

    @Test
    fun `a bubble that was already visible does not replay the entrance`() {
        val animate = mutableStateOf(false)
        var finished = 0
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SentBubbleEntrance(
                    animate = animate.value,
                    onFinished = { finished += 1 },
                ) {
                    Text("hello")
                }
            }
        }

        compose.waitForIdle()
        assertEquals(0, finished)

        animate.value = true
        compose.waitForIdle()

        // The flag is consumed without restarting an animation, so the bubble
        // never flashes.
        assertEquals(1, finished)
        compose.onNodeWithText("hello").assertExists()
    }

    @Test
    fun `an old bubble is shown as-is`() {
        var finished = 0
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SentBubbleEntrance(
                    animate = false,
                    onFinished = { finished += 1 },
                ) {
                    Text("hello")
                }
            }
        }

        compose.onNodeWithText("hello").assertExists()
        compose.waitForIdle()
        assertEquals(0, finished)
    }
}
