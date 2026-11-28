package com.homa.sms.ui.common

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.style.TextDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.startsAtLeftEdge
import com.homa.sms.ui.startsAtRightEdge
import com.homa.sms.ui.textLayoutResult
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ComposerDirectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `persian draft reads from the right`() {
        val draft = "تخفیف ویژه فقط تا پایان امشب برای شما"

        showDraft(draft)

        assertTrue(
            "the draft should start at the right edge",
            compose.onNodeWithText(draft).textLayoutResult().startsAtRightEdge(),
        )
    }

    @Test
    fun `latin draft reads from the left`() {
        val draft = "Your code is 1234"

        showDraft(draft)

        assertTrue(compose.onNodeWithText(draft).textLayoutResult().startsAtLeftEdge())
    }

    @Test
    fun `empty field follows the keyboard language`() {
        assertEquals(TextDirection.ContentOrRtl, inputTextDirection(keyboardIsRtl = true))
        assertEquals(TextDirection.ContentOrLtr, inputTextDirection(keyboardIsRtl = false))
        assertEquals(TextDirection.Content, inputTextDirection(keyboardIsRtl = null))
    }

    private fun showDraft(draft: String) {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                MessageComposerField(
                    value = draft,
                    onValueChange = {},
                    onSend = {},
                    sendEnabled = true,
                    placeholder = "Text message",
                )
            }
        }
    }
}
