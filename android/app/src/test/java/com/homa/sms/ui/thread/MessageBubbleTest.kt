package com.homa.sms.ui.thread

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageStatus
import com.homa.sms.ui.startsAtRightEdge
import com.homa.sms.ui.textLayoutResult
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class MessageBubbleTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `failed outgoing status is labelled and opens details`() {
        var statusClicked = false
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                MessageBubble(
                    message = MessageEntity(
                        id = 1,
                        threadId = 3,
                        address = "+989120000001",
                        body = "پیام آزمایشی",
                        timestamp = 1_700_000_000_000L,
                        isSpam = false,
                        incoming = false,
                        status = MessageStatus.FAILED,
                    ),
                    showTimestamp = true,
                    highlightedQuery = "",
                    selected = false,
                    onClick = {},
                    onLongClick = {},
                    onStatusClick = { statusClicked = true },
                )
            }
        }

        compose.onNodeWithContentDescription("Not sent").assertExists()
        compose.onNodeWithContentDescription("Not sent").performClick()
        assertTrue(statusClicked)
    }

    @Test
    fun `persian body reads from the right inside its bubble`() {
        val body = "به‌افتخار اولین و همیشگی‌ترین همراه زندگی شما هستیم"
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                MessageBubble(
                    message = MessageEntity(
                        id = 2,
                        threadId = 3,
                        address = "+989120000002",
                        body = body,
                        timestamp = 1_700_000_000_000L,
                        isSpam = false,
                        incoming = true,
                    ),
                    showTimestamp = true,
                    highlightedQuery = "",
                    selected = false,
                    onClick = {},
                    onLongClick = {},
                    onStatusClick = {},
                )
            }
        }

        assertTrue(compose.onNodeWithText(body).textLayoutResult().startsAtRightEdge())
    }
}
