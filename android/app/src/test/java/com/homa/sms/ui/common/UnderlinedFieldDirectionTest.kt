package com.homa.sms.ui.common

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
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
class UnderlinedFieldDirectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `persian query reads from the right`() {
        val layout = showQuery("علی رضا")

        assertSpansFieldWidth(layout)
        assertTrue("the query should start at the right edge", layout.startsAtRightEdge())
    }

    @Test
    fun `latin query reads from the left`() {
        val layout = showQuery("Ali Reza")

        assertSpansFieldWidth(layout)
        assertTrue(layout.startsAtLeftEdge())
    }

    // The field is as wide as the screen, so its paragraph has to be too.
    // Otherwise a short or empty draft collapses into a narrow block that sits at
    // the start of the row, which for a Persian keyboard leaves the caret in the
    // middle of the search bar instead of against its right edge.
    private fun assertSpansFieldWidth(layout: TextLayoutResult) {
        assertEquals(
            with(compose.density) { FieldWidth.toPx() },
            layout.size.width.toFloat(),
            1f,
        )
    }

    private fun showQuery(query: String): TextLayoutResult {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                UnderlinedTextField(
                    value = query,
                    onValueChange = {},
                    modifier = Modifier.width(FieldWidth),
                    placeholder = "Search contacts or enter a number",
                )
            }
        }
        return compose.onNodeWithText(query).textLayoutResult()
    }

    private companion object {
        val FieldWidth = 320.dp
    }
}
