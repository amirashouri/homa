package com.homa.sms.ui.rules

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class RuleEditorDialogTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `duplicate keyword shows an error and blocks saving`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                RuleEditorDialog(
                    target = RuleTarget.BLACK_CONTENT,
                    existing = listOf(RuleItem(index = 0, text = TEMPLATE)),
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput(TEMPLATE)

        compose.onNodeWithText("This rule already exists").assertExists()
        compose.onNodeWithText("Add").assertIsNotEnabled()
    }

    private companion object {
        const val TEMPLATE = "تخفیف * درصد"
    }
}
