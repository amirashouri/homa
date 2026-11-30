package com.homa.sms.ui.conversations

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.homa.sms.R
import com.homa.sms.ui.DebugLab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationTopBar(
    isSpamTab: Boolean,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenArchive: () -> Unit,
    onDeleteAll: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTestLab: (() -> Unit)? = null,
) {
    TopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
        actions = {
            onOpenTestLab?.let { openLab ->
                IconButton(onClick = openLab) {
                    Icon(Icons.Default.Science, contentDescription = DebugLab.LABEL)
                }
            }
            IconButton(onClick = onSearch) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = stringResource(R.string.search),
                )
            }
            IconButton(onClick = { onMenuExpandedChange(true) }) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more_options),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_all_read)) },
                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onMarkAllRead()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.archived)) },
                    leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenArchive()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isSpamTab) stringResource(R.string.delete_all_spam)
                            else stringResource(R.string.delete_all_conversations)
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onDeleteAll()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.filter_rules)) },
                    leadingIcon = { Icon(Icons.Default.FilterAlt, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenRules()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings)) },
                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onOpenSettings()
                    },
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    isSpamTab: Boolean,
    onClose: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onArchive: () -> Unit,
    onMute: () -> Unit,
    onBlock: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMore by remember { mutableStateOf(false) }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
            }
        },
        title = { Text(stringResource(R.string.selected_count, count)) },
        actions = {
            IconButton(onClick = onMarkRead) {
                Icon(Icons.Default.DoneAll, contentDescription = stringResource(R.string.mark_read))
            }
            IconButton(onClick = onArchive) {
                Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.archive))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
            }
            IconButton(onClick = { showMore = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_unread)) },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMarkUnread()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mute)) },
                    leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMute()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.block_sender)) },
                    leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onBlock()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isSpamTab) stringResource(R.string.move_to_inbox)
                            else stringResource(R.string.move_to_spam)
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.MoveToInbox, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMove()
                    },
                )
            }
        },
    )
}
