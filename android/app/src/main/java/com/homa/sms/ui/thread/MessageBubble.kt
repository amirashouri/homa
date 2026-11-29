package com.homa.sms.ui.thread

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageStatus
import com.homa.sms.ui.common.Formatters

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: MessageEntity,
    showTimestamp: Boolean,
    highlightedQuery: String,
    selected: Boolean,
    simLabel: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStatusClick: () -> Unit,
) {
    val outgoing = !message.incoming
    val bubbleColor = if (outgoing) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = if (outgoing) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val shape = RoundedCornerShape(16.dp)
    val timeText = remember(message.timestamp) { Formatters.time(message.timestamp) }
    // Persian bodies line up on the visual right and English ones on the visual
    // left, whatever the app's layout direction is. Without this a multilingual
    // message in an English UI was laid out right-to-left but aligned left.
    val bodyRtl = remember(message.body) { isRtlParagraph(message.body) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        // Sent messages stay on the visual right and received ones on the
        // visual left in every layout direction. Arrangement.End would flip
        // them in a mirrored Persian layout, putting the user's own messages
        // on the left.
        horizontalArrangement = if (outgoing) {
            Arrangement.Absolute.Right
        } else {
            Arrangement.Absolute.Left
        },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(bubbleColor)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, shape)
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = stringResource(R.string.message_actions),
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = if (bodyRtl) {
                AbsoluteAlignment.Right
            } else {
                AbsoluteAlignment.Left
            },
        ) {
            if (message.isSpam) {
                Text(
                    stringResource(R.string.spam_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = messageText(
                    body = message.body,
                    highlight = highlightedQuery,
                    textColor = textColor,
                    incoming = message.incoming,
                ),
                color = textColor,
                style = MaterialTheme.typography.bodyMedium.copy(
                    // A Persian message reads right to left inside its bubble even
                    // when the app itself is in English; the bubble keeps its side.
                    textDirection = TextDirection.Content,
                    // `TextDirection` orders the glyphs; alignment is separate and
                    // defaults to the layout direction, which left a Persian bubble
                    // ragged on the right in an English UI.
                    textAlign = if (bodyRtl) TextAlign.Right else TextAlign.Left,
                ),
            )
            Row(
                modifier = Modifier.align(AbsoluteAlignment.Right),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (message.starred) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = stringResource(R.string.starred),
                        modifier = Modifier.size(14.dp),
                        tint = textColor.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (outgoing) {
                    StatusIcon(
                        status = message.status,
                        tint = if (message.status == MessageStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            textColor.copy(alpha = 0.75f)
                        },
                        onClick = onStatusClick,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (simLabel != null) {
                    Text(
                        simLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.7f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (showTimestamp) {
                    Text(
                        timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(status: String, tint: Color, onClick: () -> Unit) {
    val (icon, description) = when (status) {
        MessageStatus.PENDING ->
            Icons.Default.Schedule to R.string.message_sending
        MessageStatus.SENT ->
            Icons.Default.Check to R.string.message_sent
        MessageStatus.DELIVERED ->
            Icons.Default.DoneAll to R.string.message_delivered
        MessageStatus.FAILED ->
            Icons.Default.ErrorOutline to R.string.message_failed
        else -> return
    }
    // The icon is 14dp so it stays quiet next to the timestamp, but the touch
    // target expands to the Material 48dp minimum and is labelled for TalkBack.
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                onClickLabel = stringResource(R.string.message_status),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = stringResource(description),
            modifier = Modifier.size(14.dp),
            tint = tint,
        )
    }
}

/**
 * Whether the paragraph's first strong character is right-to-left.
 *
 * This mirrors the platform's paragraph-direction resolution for
 * [TextDirection.Content]: digits, emoji and punctuation are neutral, so a
 * message that opens with them still follows its first real letter. Latin
 * text (including URLs) counts as left-to-right.
 */
internal fun isRtlParagraph(text: String): Boolean {
    for (char in text) {
        when (Character.getDirectionality(char)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
        }
    }
    return false
}
