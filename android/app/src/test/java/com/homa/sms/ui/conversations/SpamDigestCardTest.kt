package com.homa.sms.ui.conversations

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.data.SpamSenderRow
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class SpamDigestCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows counts and sender actions`() {
        var opened: SpamSenderRow? = null
        var blocked: SpamSenderRow? = null
        val senders = listOf(
            SpamSenderRow(address = "+989120000001", count = 3, threadId = 1),
            SpamSenderRow(address = "Snapp", count = 1, threadId = 2),
        )

        compose.setContent {
            HomaTheme(dynamicColor = false) {
                SpamDigestCard(
                    blockedRecently = 4,
                    blockedTotal = 12,
                    topSenders = senders,
                    onOpenSender = { opened = it },
                    onBlockSender = { blocked = it },
                )
            }
        }

        compose.onNodeWithText("Spam blocked").assertExists()
        compose.onNodeWithText("Last 7 days").assertExists()
        compose.onNodeWithText("All time").assertExists()
        compose.onNodeWithText("4").assertExists()
        compose.onNodeWithText("12").assertExists()
        compose.onNodeWithText("Top senders").assertExists()
        compose.onNodeWithText("+989120000001").assertExists()
        compose.onNodeWithText("3 messages").assertExists()

        compose.onNodeWithText("+989120000001").performClick()
        assertEquals(senders[0], opened)

        // A long press records a blacklist rule for the sender.
        compose.onNodeWithText("Snapp").performTouchInput { longClick() }
        assertEquals(senders[1], blocked)
    }
}
