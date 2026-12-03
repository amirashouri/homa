package com.homa.sms.ui.thread

import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.homa.sms.R

/**
 * Emoji grid docked below the composer, in the slot the software keyboard uses,
 * the way the Android Messages app presents it. The draft stays visible above
 * the grid, and a picked emoji is appended to it so several can be added in a
 * row.
 *
 * [EmojiPickerView] is the same grid the system messaging app uses, but it is a
 * plain platform `View`: its header icons, category titles and ripples come
 * from `?android:attr/...`, not from the Compose [MaterialTheme]. The host
 * activity runs the light `Theme.Homa` platform theme even while the app is in
 * dark mode, so without the [ContextThemeWrapper] below the grid drew dark grey
 * icons and near-invisible section titles on a dark panel. The two overlay
 * themes mirror `HomaLightColors` / `HomaDarkColors`.
 */
@Composable
fun EmojiPickerPanel(
    onEmoji: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The AndroidView factory runs once, so it must not capture a stale
    // listener from the composition that created it.
    val currentOnEmoji by rememberUpdatedState(onEmoji)
    val context = LocalContext.current
    // The platform theme can't follow the Compose scheme on its own: the user
    // may force light or dark in Settings regardless of the system value.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pickerContext = remember(context, dark) {
        ContextThemeWrapper(
            context,
            if (dark) {
                R.style.Theme_Homa_EmojiPicker_Dark
            } else {
                R.style.Theme_Homa_EmojiPicker
            },
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        // Flat, keyboard-coloured panel rather than an elevated card.
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        AndroidView(
            // A small side inset keeps the first and last emoji of a row off
            // the screen edge, like the Messages grid.
            modifier = Modifier
                .fillMaxWidth()
                .height(PANEL_HEIGHT)
                .padding(horizontal = 4.dp),
            factory = {
                EmojiPickerView(pickerContext).apply {
                    // Nine columns is the library default and the density the
                    // Messages grid uses; eight made every emoji oversized on
                    // an ordinary phone.
                    emojiGridColumns = 9
                    setOnEmojiPickedListener { item -> currentOnEmoji(item.emoji) }
                }
            },
        )
    }
}

/**
 * A little shorter than a typical keyboard, so a couple of messages and the
 * draft stay visible above the grid on a small phone. The last row is clipped
 * on purpose by the grid, which is the hint that it scrolls.
 */
private val PANEL_HEIGHT = 296.dp
