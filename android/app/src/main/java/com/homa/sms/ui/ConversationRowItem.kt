package com.homa.sms.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One conversation in any list: inbox, spam or archive.
 *
 * Swiping start→end archives (or unarchives in the archive screen) and
 * end→start deletes, both with the row snapping back so the screen can show an
 * undo snackbar. Long-press starts multi-select.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ConversationRowItem(
    conversation: Conversation,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onArchive: (() -> Unit)? = null,
    onUnarchive: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onNotSpam: (() -> Unit)? = null,
    onBlock: (() -> Unit)? = null,
    onUnarchiveButton: (() -> Unit)? = null,
    onMarkRead: (() -> Unit)? = null,
    onMarkUnread: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val label = ContactUtils.displayName(context, conversation.address) ?: conversation.address

    val archiveAction = onArchive ?: onUnarchive
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> archiveAction?.invoke()
                SwipeToDismissBoxValue.EndToStart -> onDelete?.invoke()
                else -> Unit
            }
            // Never leave the row dismissed: the action shows an undo snackbar.
            false
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = archiveAction != null,
        enableDismissFromEndToStart = onDelete != null,
        backgroundContent = {
            val start = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (start) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.errorContainer
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    if (start) {
                        if (onUnarchive != null) Icons.Default.Unarchive else Icons.Default.Archive
                    } else {
                        Icons.Default.Delete
                    },
                    contentDescription = null,
                    tint = if (start) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                )
            }
        },
    ) {
        ListItem(
            headlineContent = {
                Text(
                    label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (conversation.unread) FontWeight.Bold else FontWeight.Normal,
                )
            },
            supportingContent = {
                Text(
                    conversation.snippet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (conversation.unread) FontWeight.Medium else FontWeight.Normal,
                )
            },
            leadingContent = {
                if (selectionMode) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                } else {
                    ContactAvatar(address = conversation.address, label = label)
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            Formatters.listDate(conversation.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (conversation.pinned) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            if (conversation.muted) {
                                Icon(
                                    Icons.Default.NotificationsOff,
                                    contentDescription = stringResource(R.string.muted),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            if (conversation.unread) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                    if (onNotSpam != null || onBlock != null || onMarkRead != null ||
                        onMarkUnread != null || onTogglePin != null || onToggleMute != null
                    ) {
                        ConversationActionsMenu(
                            conversation = conversation,
                            onMarkRead = onMarkRead,
                            onMarkUnread = onMarkUnread,
                            onTogglePin = onTogglePin,
                            onToggleMute = onToggleMute,
                            onNotSpam = onNotSpam,
                            onBlock = onBlock,
                        )
                    }
                    if (onUnarchiveButton != null) {
                        IconButton(onClick = onUnarchiveButton) {
                            Icon(
                                Icons.Default.Unarchive,
                                contentDescription = stringResource(R.string.unarchive),
                            )
                        }
                    }
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                }
            ),
            modifier = Modifier.combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        )
    }
}

@Composable
private fun ConversationActionsMenu(
    conversation: Conversation,
    onMarkRead: (() -> Unit)?,
    onMarkUnread: (() -> Unit)?,
    onTogglePin: (() -> Unit)?,
    onToggleMute: (() -> Unit)?,
    onNotSpam: (() -> Unit)?,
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

@Composable
fun ContactAvatar(
    address: String,
    label: String,
    size: Dp = 44.dp,
) {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(initialValue = null, address) {
        value = withContext(Dispatchers.IO) {
            ContactUtils.photo(context, address)?.asImageBitmap()
        }
    }
    val image = photo

    val palette = listOf(
        Color(0xFF2E6B5E),
        Color(0xFF4F6D9E),
        Color(0xFF9A5C7A),
        Color(0xFF8A6A3C),
        Color(0xFF5A6B4F),
    )
    val fallbackColor = palette[(label.hashCode() and Int.MAX_VALUE) % palette.size]

    Box(
        modifier = Modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            androidx.compose.foundation.Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(fallbackColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    AvatarInitials.of(label),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
fun daySectionLabel(timestamp: Long): String =
    when (val section = Formatters.daySection(timestamp)) {
        DaySection.Today -> stringResource(R.string.date_today)
        DaySection.Yesterday -> stringResource(R.string.date_yesterday)
        is DaySection.DateLabel -> section.text
    }

@Composable
fun DayHeader(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
