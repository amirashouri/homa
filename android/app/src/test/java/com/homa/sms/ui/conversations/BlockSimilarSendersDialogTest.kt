package com.homa.sms.ui.conversations

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.data.SimilarSenderOffer
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class BlockSimilarSendersDialogTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `dialog previews the prefix, the count and example senders`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                BlockSimilarSendersDialog(
                    offer = offer(),
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }

        compose.onNodeWithText("Block similar senders?").assertExists()
        compose.onNodeWithText("4 more conversations start with 983000", substring = true)
            .assertExists()
        compose.onNodeWithText("9830001234").assertExists()
        compose.onNodeWithText("9830005678").assertExists()
        compose.onNodeWithText("OTP", substring = true).assertExists()
    }

    @Test
    fun `confirm and cancel invoke their callbacks`() {
        var confirmed = 0
        var dismissed = 0
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                BlockSimilarSendersDialog(
                    offer = offer(),
                    onDismiss = { dismissed++ },
                    onConfirm = { confirmed++ },
                )
            }
        }

        compose.onNodeWithText("Block similar").performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    private fun offer() = SimilarSenderOffer(
        prefix = "983000",
        otherConversations = 4,
        examples = listOf("9830001234", "9830005678"),
    )
}
