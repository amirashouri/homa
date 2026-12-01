package com.homa.sms.ui.common

import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Material3 makes an action snackbar indefinite by default, which is how the
 * "Moved to spam" undo bar ended up staying on screen. [showUndoSnackbar] pins
 * it to the four second undo window.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class UndoSnackbarTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `an undo snackbar dismisses after the four second window`() {
        var result: SnackbarResult? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                val state = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                Scaffold(snackbarHost = { SnackbarHost(state) }) {
                    Button(
                        onClick = {
                            scope.launch {
                                result = state.showUndoSnackbar("Moved to spam", "Undo")
                            }
                        },
                    ) {
                        Text("move")
                    }
                }
            }
        }

        compose.onNodeWithText("move").performClick()
        compose.mainClock.advanceTimeBy(SHOW_MS)
        compose.onNodeWithText("Moved to spam").assertIsDisplayed()

        // Nothing else advances the clock: an indefinite snackbar stays forever.
        compose.mainClock.advanceTimeBy(UNDO_WINDOW_MS + 1_000)
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        compose.onNodeWithText("Moved to spam").assertDoesNotExist()
        assertEquals(SnackbarResult.Dismissed, result)
    }

    @Test
    fun `tapping the action reports that it was performed`() {
        var result: SnackbarResult? = null
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                val state = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                Scaffold(snackbarHost = { SnackbarHost(state) }) {
                    Button(
                        onClick = {
                            scope.launch {
                                result = state.showUndoSnackbar("Moved to spam", "Undo")
                            }
                        },
                    ) {
                        Text("move")
                    }
                }
            }
        }

        compose.onNodeWithText("move").performClick()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()

        assertEquals(SnackbarResult.ActionPerformed, result)
    }

    private companion object {
        /** Long enough for the snackbar to animate in. */
        const val SHOW_MS = 600L

        /** `SnackbarDuration.Short`, the deferred undo window. */
        const val UNDO_WINDOW_MS = 4_000L
    }
}
