package com.homa.sms.ui.conversations

import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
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

    private fun conversation() = Conversation(
        address = NUMBER,
        snippet = "سلام، این یک پیام آزمایشی است",
        timestamp = 1_700_000_000_000L,
        unreadCount = 1,
        isSpam = false,
        threadId = 7,
        unread = true,
    )

    private companion object {
        const val NUMBER = "+989120000001"
    }
}
