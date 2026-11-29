package com.homa.sms.ui.thread

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageStatus
import com.homa.sms.ui.startsAtRightEdge
import com.homa.sms.ui.textLayoutResult
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `sent message stays on the right in a right-to-left layout`() {
        val body = "پیام آزمایشی"
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HomaTheme(dynamicColor = false) {
                    MessageBubble(
                        message = MessageEntity(
                            id = 3,
                            threadId = 3,
                            address = "+989120000003",
                            body = body,
                            timestamp = 1_700_000_000_000L,
                            isSpam = false,
                            incoming = false,
                            status = MessageStatus.SENT,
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
        }

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val message = compose.onNodeWithText(body).getUnclippedBoundsInRoot()
        // The mirrored layout must not move the user's own bubble to the left.
        assertTrue(root.right - message.right < 20.dp)
    }

    @Test
    fun `short persian sent body sits against the bubble's right edge`() {
        val body = "سلام"
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                MessageBubble(
                    message = MessageEntity(
                        id = 4,
                        threadId = 3,
                        address = "+989120000004",
                        body = body,
                        timestamp = 1_700_000_000_000L,
                        isSpam = false,
                        incoming = false,
                        status = MessageStatus.SENT,
                    ),
                    showTimestamp = true,
                    highlightedQuery = "",
                    selected = false,
                    // Wider than the short body, so only alignment puts the text
                    // at the bubble's trailing edge instead of its leading one.
                    simLabel = "SIM 1 primary line",
                    onClick = {},
                    onLongClick = {},
                    onStatusClick = {},
                )
            }
        }

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val message = compose.onNodeWithText(body).getUnclippedBoundsInRoot()
        // 12dp bubble padding is the only gap; without the fix the text started
        // at the bubble's left edge, far from the timestamp below it.
        assertTrue(root.right - message.right < 20.dp)
    }

    @Test
    fun `highlighted sent text swaps to the container pair`() {
        val body = "پیام آزمایشی"
        var onTertiaryContainer: Color? = null
        var tertiaryContainer: Color? = null
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                onTertiaryContainer = MaterialTheme.colorScheme.onTertiaryContainer
                tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
                MessageBubble(
                    message = MessageEntity(
                        id = 5,
                        threadId = 3,
                        address = "+989120000005",
                        body = body,
                        timestamp = 1_700_000_000_000L,
                        isSpam = false,
                        incoming = false,
                        status = MessageStatus.SENT,
                    ),
                    showTimestamp = true,
                    highlightedQuery = "آزمایشی",
                    selected = false,
                    onClick = {},
                    onLongClick = {},
                    onStatusClick = {},
                )
            }
        }

        val annotated = compose.onNodeWithText(body).textLayoutResult().layoutInput.text
        val start = body.indexOf("آزمایشی")
        val span = annotated.spanStyles.single {
            it.start == start && it.end == start + "آزمایشی".length
        }
        // White onPrimary text over the light container was unreadable before;
        // the span now carries its own paired foreground colour.
        assertEquals(onTertiaryContainer, span.item.color)
        assertEquals(tertiaryContainer, span.item.background)
    }

    @Test
    fun `paragraph direction follows the first strong character`() {
        assertTrue(isRtlParagraph("پیام آزمایشی"))
        assertTrue(isRtlParagraph("۱۲۳ سلام"))
        assertFalse(isRtlParagraph("Hello"))
        assertFalse(isRtlParagraph("123 hello"))
        assertFalse(isRtlParagraph("۱۲۳"))
    }
}
