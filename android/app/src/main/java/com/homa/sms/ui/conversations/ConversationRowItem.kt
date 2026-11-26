package com.homa.sms.ui.conversations

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.ui.common.ContactAvatar
import com.homa.sms.ui.common.Formatters
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.launch

/**
 * One conversation in any list: inbox, spam or archive.
 *
 * Swiping start→end archives (or unarchives in the archive screen) and
 * end→start deletes. The row resets immediately so the screen can show an undo
 * snackbar instead of hiding data optimistically.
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
    val scope = rememberCoroutineScope()
    val archiveAction = onArchive ?: onUnarchive

    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = archiveAction != null,
        enableDismissFromEndToStart = onDelete != null,
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> archiveAction?.invoke()
                SwipeToDismissBoxValue.EndToStart -> onDelete?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { dismissState.reset() }
        },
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
                    SelectionIndicator(selected = selected)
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
        ) {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (conversation.unread) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun SelectionIndicator(selected: Boolean) {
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
}
