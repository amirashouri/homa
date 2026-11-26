package com.homa.sms.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.ui.common.ContactAvatar

@Composable
fun ThreadOverflowMenu(
    expanded: Boolean,
    muted: Boolean,
    blocked: Boolean,
    isSpam: Boolean,
    scheduledCount: Int,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onContact: () -> Unit,
    onPeople: () -> Unit,
    onScheduled: () -> Unit,
    onNotificationSettings: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleBlock: () -> Unit,
    onArchive: () -> Unit,
    onMarkUnread: () -> Unit,
    onToggleSpam: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuItem(Icons.Default.Call, stringResource(R.string.call), onCall)
        MenuItem(Icons.Default.PersonAdd, stringResource(R.string.add_or_edit_contact), onContact)
        MenuItem(Icons.Default.People, stringResource(R.string.people_options), onPeople)
        MenuItem(
            Icons.Default.Schedule,
            if (scheduledCount > 0) {
                stringResource(R.string.scheduled_messages_count, scheduledCount)
            } else {
                stringResource(R.string.scheduled_messages)
            },
            onScheduled,
        )
        MenuItem(
            if (muted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
            stringResource(if (muted) R.string.unmute else R.string.mute),
            onToggleMute,
        )
        MenuItem(
            Icons.Default.Notifications,
            stringResource(R.string.notification_settings),
            onNotificationSettings,
        )
        MenuItem(
            if (blocked) Icons.Default.LockOpen else Icons.Default.Block,
            stringResource(if (blocked) R.string.unblock_sender else R.string.block_sender),
            onToggleBlock,
        )
        MenuItem(
            if (isSpam) Icons.Default.MoveToInbox else Icons.Default.Report,
            stringResource(if (isSpam) R.string.not_spam else R.string.move_to_spam),
            onToggleSpam,
        )
        MenuItem(Icons.Default.Archive, stringResource(R.string.archive), onArchive)
        MenuItem(Icons.Default.MarkEmailUnread, stringResource(R.string.mark_unread), onMarkUnread)
        MenuItem(Icons.Default.Delete, stringResource(R.string.delete), onDelete)
    }
}

@Composable
private fun MenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleOptionsSheet(
    address: String,
    label: String,
    muted: Boolean,
    blocked: Boolean,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onContact: () -> Unit,
    onMessage: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleBlock: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ContactAvatar(address = address, label = label, size = 56.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (label != address) {
                    Text(
                        address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider()
        PeopleAction(Icons.Default.Call, stringResource(R.string.call), onCall)
        PeopleAction(
            Icons.Default.Block,
            stringResource(if (blocked) R.string.unblock_sender else R.string.block_sender),
            onToggleBlock,
        )
        PeopleAction(
            if (muted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
            stringResource(if (muted) R.string.unmute else R.string.mute),
            onToggleMute,
        )
        PeopleAction(
            Icons.Default.PersonAdd,
            stringResource(R.string.add_or_edit_contact),
            onContact,
        )
        PeopleAction(Icons.AutoMirrored.Filled.Send, stringResource(R.string.message), onMessage)
    }
}

@Composable
private fun PeopleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(label)
    }
}
