package com.homa.sms.ui.thread

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiPickerSheet(
    onDismiss: () -> Unit,
    onEmoji: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            factory = { context ->
                EmojiPickerView(context).apply {
                    emojiGridColumns = 8
                    setOnEmojiPickedListener { item -> onEmoji(item.emoji) }
                }
            },
        )
    }
}
