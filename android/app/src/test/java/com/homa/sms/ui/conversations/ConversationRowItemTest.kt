package com.homa.sms.ui.conversations

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ConversationRowItemTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `row shows sender and snippet`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNodeWithText(NUMBER).assertExists()
        compose.onNodeWithText("سلام، این یک پیام آزمایشی است").assertExists()
    }

    @Test
    fun `selection mode exposes the selected state to accessibility`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    selected = true,
                    selectionMode = true,
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNode(hasStateDescription("Selected")).assertExists()
    }

    @Test
    fun `avatar monogram is not read as a stray word`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        // The address has no contact name, so the avatar falls back to "+".
        // It is decorative: the row already reads the sender name.
        compose.onNodeWithText("+").assertDoesNotExist()
        compose.onNodeWithText(NUMBER).assertExists()
    }

    @Test
    fun `unread state is announced with the row`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(unread = true),
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNodeWithText(NUMBER).assert(hasStateDescription("Unread"))
    }

    @Test
    fun `read conversations do not claim to be unread`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(unread = false),
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNode(hasStateDescription("Unread")).assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `swipe-only actions are available to TalkBack`() {
        var archived = 0
        var deleted = 0
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    onClick = {},
                    onLongClick = {},
                    onArchive = { archived++ },
                    onDelete = { deleted++ },
                )
            }
        }

        val row = compose.onNodeWithText(NUMBER)
        row.assert(hasCustomAction("Archive"))
        row.assert(hasCustomAction("Delete"))

        row.performCustomAccessibilityActionWithLabel("Archive")
        compose.waitForIdle()

        assertEquals(1, archived)
        assertEquals(0, deleted)
    }

    @Test
    fun `archive action is labelled unarchive in the archive screen`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    onClick = {},
                    onLongClick = {},
                    onUnarchive = {},
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText(NUMBER).assert(hasCustomAction("Unarchive"))
        compose.onNode(hasCustomAction("Archive")).assertDoesNotExist()
    }

    @Test
    fun `rows without swipe actions expose no accessibility actions`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ConversationRowItem(
                    conversation = conversation(),
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        // The overflow menu is absent too, so the row only opens the thread.
        compose.onNodeWithText(NUMBER).performClick()
        compose.onNode(hasCustomAction("Delete")).assertDoesNotExist()
    }

    @Test
    fun `row grows instead of clipping at 200 percent font scale`() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                HomaTheme(dynamicColor = false) {
                    ConversationRowItem(
                        conversation = conversation(),
                        onClick = {},
                        onLongClick = {},
                    )
                }
            }
        }

        // The row has a minimum height, not a fixed one: at twice the font
        // size it must grow past the two text lines instead of clipping them.
        compose.onNodeWithText(NUMBER).assertIsDisplayed().assertHeightIsAtLeast(96.dp)
        compose.onNodeWithText("سلام، این یک پیام آزمایشی است").assertExists()
    }

    private fun hasCustomAction(label: String) =
        SemanticsMatcher("has \"$label\" accessibility action") { node ->
            node.config.getOrNull(SemanticsActions.CustomActions)
                ?.any { it.label == label } == true
        }

    private fun conversation(unread: Boolean = true) = Conversation(
        address = NUMBER,
        snippet = "سلام، این یک پیام آزمایشی است",
        timestamp = 1_700_000_000_000L,
        unreadCount = if (unread) 1 else 0,
        isSpam = false,
        threadId = 7,
        unread = unread,
    )

    private companion object {
        const val NUMBER = "+989120000001"
    }
}
