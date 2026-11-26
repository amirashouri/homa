package com.homa.sms.ui.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageStatus
import com.homa.sms.ui.common.Formatters

@Composable
fun MessageDetailsDialog(
    message: MessageEntity,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.message_details)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                DetailRow(stringResource(R.string.direction), directionLabel(message.incoming))
                if (message.incoming) {
                    DetailRow(stringResource(R.string.from), message.address)
                } else {
                    DetailRow(stringResource(R.string.to), message.address)
                }
                DetailRow(stringResource(R.string.date), Formatters.fullDateTime(message.timestamp))
                DetailRow(stringResource(R.string.status), statusLabel(message.status))
                message.subscriptionId?.let { id ->
                    DetailRow(stringResource(R.string.sim_slot), (id + 1).toString())
                }
                message.errorCode?.let { code ->
                    DetailRow(stringResource(R.string.error_code), code.toString())
                }
                if (message.starred) {
                    DetailRow(stringResource(R.string.starred), "★")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
        dismissButton = if (message.status == MessageStatus.FAILED) {
            {
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.retry))
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun directionLabel(incoming: Boolean): String =
    stringResource(if (incoming) R.string.incoming else R.string.outgoing)

@Composable
fun statusLabel(status: String): String = when (status) {
    MessageStatus.PENDING -> stringResource(R.string.message_sending)
    MessageStatus.SENT -> stringResource(R.string.message_sent)
    MessageStatus.DELIVERED -> stringResource(R.string.message_delivered)
    MessageStatus.FAILED -> stringResource(R.string.message_failed)
    MessageStatus.RECEIVED -> stringResource(R.string.message_received)
    else -> status
}
