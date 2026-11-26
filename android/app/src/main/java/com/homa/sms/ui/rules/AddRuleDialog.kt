package com.homa.sms.ui.rules

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import uniffi.homa_core.SenderMatchType

@Composable
internal fun AddRuleDialog(
    target: AddTarget,
    onDismiss: () -> Unit,
    onConfirm: (String, SenderMatchType) -> Unit,
) {
    var pattern by remember { mutableStateOf("") }
    var matchType by remember { mutableStateOf(SenderMatchType.EXACT) }
    val isSender = target == AddTarget.WHITE_SENDER || target == AddTarget.BLACK_SENDER

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isSender) stringResource(R.string.add_sender)
                else stringResource(R.string.add_template),
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = {
                        Text(
                            if (isSender) stringResource(R.string.sender_pattern)
                            else stringResource(R.string.template_hint),
                        )
                    },
                    singleLine = true,
                )
                if (isSender) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            SenderMatchType.EXACT,
                            SenderMatchType.CONTAINS,
                            SenderMatchType.STARTS_WITH,
                        ).forEach { type ->
                            FilterChip(
                                selected = matchType == type,
                                onClick = { matchType = type },
                                label = {
                                    Text(
                                        when (type) {
                                            SenderMatchType.EXACT -> stringResource(R.string.exact)
                                            SenderMatchType.CONTAINS -> stringResource(R.string.contains)
                                            SenderMatchType.STARTS_WITH -> stringResource(R.string.starts_with)
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (pattern.isNotBlank()) {
                    onConfirm(pattern.trim(), matchType)
                    onDismiss()
                }
            }) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
