package com.homa.sms.ui.conversations

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.ui.common.ContactAvatar
import com.homa.sms.ui.common.Formatters
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    onMarkAsSpam: (() -> Unit)? = null,
    onBlock: (() -> Unit)? = null,
    onUnarchiveButton: (() -> Unit)? = null,
    onMarkRead: (() -> Unit)? = null,
    onMarkUnread: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val openLabel = stringResource(R.string.open_conversation)
    val selectLabel = stringResource(R.string.select_conversation)
    val selectedLabel = stringResource(R.string.conversation_selected)
    val notSelectedLabel = stringResource(R.string.conversation_not_selected)
    val unreadLabel = stringResource(R.string.unread)
    val pinnedLabel = stringResource(R.string.pinned)
    val archiveActionLabel = stringResource(
        if (onArchive != null) R.string.archive else R.string.unarchive
    )
    val deleteActionLabel = stringResource(R.string.delete)
    var label by remember(conversation.address) {
        mutableStateOf(
            ContactUtils.cachedDisplayName(conversation.address) ?: conversation.address
        )
    }

    LaunchedEffect(conversation.address) {
        if (ContactUtils.cachedDisplayName(conversation.address) == null) {
            delay(150)
            val name = withContext(Dispatchers.IO) {
                ContactUtils.displayName(context, conversation.address)
            }
            if (name != null) {
                label = name
            }
        }
    }
    val scope = rememberCoroutineScope()
    val archiveAction = onArchive ?: onUnarchive

    Column {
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
            val direction = dismissState.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val start = direction == SwipeToDismissBoxValue.StartToEnd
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
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 60.dp else 72.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surface
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onClickLabel = if (selectionMode) selectLabel else openLabel,
                    onLongClickLabel = if (selectionMode) null else selectLabel,
                )
                .semantics {
                    if (selectionMode) {
                        stateDescription = if (selected) selectedLabel else notSelectedLabel
                    } else if (conversation.unread) {
                        // The dot below is visual only; TalkBack needs the state
                        // as text, announced with the row.
                        stateDescription = unreadLabel
                    }
                    // Swiping is touch-only and unavailable to TalkBack, so the
                    // same archive/delete actions are exposed in the
                    // accessibility action menu.
                    val swipeActions = buildList {
                        archiveAction?.let { action ->
                            add(
                                CustomAccessibilityAction(archiveActionLabel) {
                                    action()
                                    true
                                }
                            )
                        }
                        onDelete?.let { action ->
                            add(
                                CustomAccessibilityAction(deleteActionLabel) {
                                    action()
                                    true
                                }
                            )
                        }
                    }
                    if (swipeActions.isNotEmpty()) {
                        customActions = swipeActions
                    }
                }
                .padding(
                    horizontal = 16.dp,
                    vertical = if (compact) 6.dp else 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                SelectionIndicator(selected = selected)
            } else {
                ContactAvatar(
                    address = conversation.address,
                    label = label,
                )
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (conversation.unread) FontWeight.Bold else FontWeight.Normal,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    conversation.snippet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (conversation.unread) FontWeight.Medium else FontWeight.Normal,
                )
            }

            Spacer(Modifier.width(8.dp))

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
                            contentDescription = pinnedLabel,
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

            if (onNotSpam != null || onMarkAsSpam != null || onBlock != null ||
                onMarkRead != null || onMarkUnread != null || onTogglePin != null ||
                onToggleMute != null
            ) {
                ConversationActionsMenu(
                    conversation = conversation,
                    onMarkRead = onMarkRead,
                    onMarkUnread = onMarkUnread,
                    onTogglePin = onTogglePin,
                    onToggleMute = onToggleMute,
                    onNotSpam = onNotSpam,
                    onMarkAsSpam = onMarkAsSpam,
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
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
