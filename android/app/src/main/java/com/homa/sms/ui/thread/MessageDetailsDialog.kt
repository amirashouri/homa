package com.homa.sms.ui.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageStatus
import com.homa.sms.ui.common.Formatters
import com.homa.sms.ui.rules.ruleMatchKindLabel
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.FilterVerdict

/**
 * Why the filter decided what it did for one message.
 *
 * [savedContact] short-circuits the verdict: contacts are allowed before the
 * Rust engine runs, so an [explanation] would describe a rule that never applied.
 */
data class MessageExplanation(
    val messageId: Long,
    val explanation: FilterExplanation?,
    val savedContact: Boolean = false,
)

@Composable
fun MessageDetailsDialog(
    message: MessageEntity,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    explanation: MessageExplanation? = null,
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
                // Only incoming messages are filtered, and the explanation is
                // looked up asynchronously: it appears once the core answers.
                val filterState = explanation?.takeIf { it.messageId == message.id }
                if (message.incoming && filterState != null) {
                    val decision = filterState.explanation
                    when {
                        filterState.savedContact -> DetailRow(
                            stringResource(R.string.filter_decision),
                            stringResource(R.string.filter_saved_contact),
                        )

                        decision == null -> Unit

                        else -> {
                            val verdict = stringResource(
                                if (decision.verdict == FilterVerdict.JUNK) {
                                    R.string.filter_blocked
                                } else {
                                    R.string.filter_allowed
                                },
                                ruleMatchKindLabel(decision.kind),
                            )
                            DetailRow(stringResource(R.string.filter_decision), verdict)
                            decision.ruleText?.let { rule ->
                                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(
                                        stringResource(R.string.filter_matched_rule),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "«$rule»",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDirection = TextDirection.Content,
                                            textAlign = if (isRtlParagraph(rule)) {
                                                TextAlign.Right
                                            } else {
                                                TextAlign.Left
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                    }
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
