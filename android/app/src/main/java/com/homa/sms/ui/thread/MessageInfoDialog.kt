package com.homa.sms.ui.thread

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.util.SmsAnalysis
import com.homa.sms.util.SmsEncoding

@Composable
fun MessageInfoDialog(
    analysis: SmsAnalysis,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.message_info)) },
        text = {
            Column {
                InfoLine(
                    stringResource(R.string.encoding),
                    stringResource(
                        if (analysis.encoding == SmsEncoding.GSM7) R.string.encoding_gsm7
                        else R.string.encoding_ucs2
                    ),
                )
                InfoLine(stringResource(R.string.characters), analysis.length.toString())
                InfoLine(stringResource(R.string.segments), analysis.segments.toString())
                InfoLine(stringResource(R.string.remaining), analysis.remaining.toString())
                Text(
                    stringResource(R.string.mms_not_available_sms),
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Text(
        "$label: $value",
        modifier = Modifier.padding(vertical = 2.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}
