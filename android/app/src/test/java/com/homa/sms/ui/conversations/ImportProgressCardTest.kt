package com.homa.sms.ui.conversations

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.homa.sms.R
import com.homa.sms.data.ImportProgress
import com.homa.sms.ui.theme.HomaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class ImportProgressCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `shows how many of the device's messages have been imported`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ImportProgressCard(ImportProgress(total = 1200, done = 400))
            }
        }

        compose.onNodeWithText("Importing messages").assertExists()
        // Counts are grouped with the locale's separator.
        compose.onNodeWithText("400 of 1,200 messages").assertExists()
    }

    @Test
    fun `says it is still reading before the count is known`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ImportProgressCard(ImportProgress(total = 0, done = 0))
            }
        }

        compose.onNodeWithText("Importing messages").assertExists()
        compose.onNodeWithText("Reading the messages already on this device…").assertExists()
    }

    @Test
    fun `blocked senders import reuses the card with its own wording`() {
        compose.setContent {
            HomaTheme(dynamicColor = false) {
                ImportProgressCard(
                    progress = ImportProgress(total = 40, done = 20),
                    titleRes = R.string.import_system_blocks_progress_title,
                    readingRes = R.string.import_system_blocks_reading,
                    countRes = R.string.import_system_blocks_count,
                )
            }
        }

        compose.onNodeWithText("Importing blocked numbers").assertExists()
        compose.onNodeWithText("20 of 40 numbers").assertExists()
    }
}
