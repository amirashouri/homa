package com.homa.sms.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.ScheduledMessageEntity
import com.homa.sms.ui.common.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledMessagesSheet(
    items: List<ScheduledMessageEntity>,
    onDismiss: () -> Unit,
    onCancel: (ScheduledMessageEntity) -> Unit,
    onEdit: (ScheduledMessageEntity) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.no_scheduled_messages),
                    modifier = Modifier.padding(24.dp),
                )
            }
            items.forEach { item ->
                ListItem(
                    leadingContent = { Icon(Icons.Default.Schedule, contentDescription = null) },
                    trailingContent = {
                        IconButton(onClick = { onCancel(item) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.cancel_schedule),
                            )
                        }
                    },
                    modifier = Modifier.clickable { onEdit(item) },
                ) {
                    Column {
                        Text(Formatters.fullDateTime(item.scheduledAt))
                        Text(
                            item.body,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.edit_schedule_hint),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}
