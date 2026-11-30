package com.homa.sms.ui.thread

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.RuleMatchKind

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class SpamExplanationCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `blocked card shows the matched rule and offers all actions`() {
        var edits = 0
        var deletes = 0
        var notSpam = 0
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SpamExplanationCard(
                    state = SpamExplanationState(
                        FilterExplanation(
                            FilterVerdict.JUNK,
                            RuleMatchKind.BLACKLIST_CONTENT,
                            "c1",
                            "تخفیف * درصد",
                        ),
                    ),
                    onEditRule = { edits++ },
                    onDeleteRule = { deletes++ },
                    onNotSpam = { notSpam++ },
                )
            }
        }

        compose.onNodeWithText("Blocked by your rules").assertExists()
        compose.onNodeWithText("«تخفیف * درصد»").assertExists()

        compose.onNodeWithText("Edit rule").performClick()
        compose.onNodeWithText("Delete rule").performClick()
        compose.onNodeWithText("Not spam").performClick()

        assertEquals(1, edits)
        assertEquals(1, deletes)
        assertEquals(1, notSpam)
    }

    @Test
    fun `saved contacts never claim a rule blocked them`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SpamExplanationCard(
                    state = SpamExplanationState(explanation = null, savedContact = true),
                    onEditRule = {},
                    onDeleteRule = {},
                    onNotSpam = {},
                )
            }
        }

        compose.onNodeWithText("In Spam").assertExists()
        compose.onNodeWithText("saved contacts always pass", substring = true).assertExists()
        // There is no rule to edit or delete for a contact override.
        compose.onNodeWithText("Edit rule").assertDoesNotExist()
        compose.onNodeWithText("Delete rule").assertDoesNotExist()
    }

    @Test
    fun `title is a heading so TalkBack can jump to the explanation`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SpamExplanationCard(
                    state = blockedExplanation(),
                    onEditRule = {},
                    onDeleteRule = {},
                    onNotSpam = {},
                )
            }
        }

        compose.onNodeWithText("Blocked by your rules").assert(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        )
    }

    @Test
    fun `card stays readable and all actions stay reachable at 200 percent font scale`() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                HomaTheme(dynamicColor = false) {
                    SpamExplanationCard(
                        state = blockedExplanation(),
                        onEditRule = {},
                        onDeleteRule = {},
                        onNotSpam = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Blocked by your rules").assertIsDisplayed()
        compose.onNodeWithText("«تخفیف * درصد»").assertIsDisplayed()
        // The action row wraps instead of clipping the last button.
        compose.onNodeWithText("Edit rule").assertIsDisplayed()
        compose.onNodeWithText("Delete rule").assertIsDisplayed()
        compose.onNodeWithText("Not spam").assertIsDisplayed()
    }

    private fun blockedExplanation() = SpamExplanationState(
        FilterExplanation(
            FilterVerdict.JUNK,
            RuleMatchKind.BLACKLIST_CONTENT,
            "c1",
            "تخفیف * درصد",
        ),
    )
}
