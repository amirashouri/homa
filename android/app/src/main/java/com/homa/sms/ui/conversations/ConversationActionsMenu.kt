package com.homa.sms.ui.conversations

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Report
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.homa.sms.R

@Composable
fun ConversationActionsMenu(
    conversation: Conversation,
    onMarkRead: (() -> Unit)?,
    onMarkUnread: (() -> Unit)?,
    onTogglePin: (() -> Unit)?,
    onToggleMute: (() -> Unit)?,
    onNotSpam: (() -> Unit)?,
    onMarkAsSpam: (() -> Unit)?,
    onBlock: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.conversation_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (onMarkRead != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_read)) },
                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onMarkRead()
                    },
                )
            }
            if (onMarkUnread != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_unread)) },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onMarkUnread()
                    },
                )
            }
            if (onTogglePin != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (conversation.pinned) R.string.unpin else R.string.pin
                            )
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onTogglePin()
                    },
                )
            }
            if (onToggleMute != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (conversation.muted) R.string.unmute else R.string.mute
                            )
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onToggleMute()
                    },
                )
            }
            if (onNotSpam != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.not_spam)) },
                    leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onNotSpam()
                    },
                )
            }
            if (onMarkAsSpam != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_as_spam)) },
                    leadingIcon = { Icon(Icons.Default.Report, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onMarkAsSpam()
                    },
                )
            }
            if (onBlock != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.block_sender)) },
                    leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onBlock()
                    },
                )
            }
        }
    }
}
