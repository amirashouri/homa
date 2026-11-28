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
import androidx.compose.material3.MaterialTheme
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
import com.homa.sms.data.ExistingRule
import com.homa.sms.data.RuleValidation
import com.homa.sms.data.RuleValidator
import uniffi.homa_core.SenderMatchType

/**
 * Add or edit one rule (7.6.5). Validation is live: blank rules, duplicates
 * (after normalization) and wildcard-only templates disable the confirm action
 * and explain why.
 */
@Composable
internal fun RuleEditorDialog(
    target: RuleTarget,
    existing: List<RuleItem>,
    initial: RuleItem? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, SenderMatchType) -> Unit,
) {
    var pattern by remember(initial) { mutableStateOf(initial?.text.orEmpty()) }
    var matchType by remember(initial) {
        mutableStateOf(initial?.matchType ?: SenderMatchType.EXACT)
    }
    val isSender = target.isSender
    val editing = initial != null

    val validation = RuleValidator.validate(
        pattern = pattern,
        matchType = if (isSender) matchType else null,
        existing = existing.map {
            ExistingRule(it.text, if (isSender) it.matchType else null)
        },
    )
    val errorText = when (validation) {
        RuleValidation.OK, RuleValidation.EMPTY -> null
        RuleValidation.DUPLICATE -> stringResource(R.string.rule_error_duplicate)
        RuleValidation.TOO_BROAD -> stringResource(R.string.rule_error_too_broad)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    editing && isSender -> stringResource(R.string.edit_sender_rule)
                    editing -> stringResource(R.string.edit_keyword_rule)
                    isSender -> stringResource(R.string.add_sender)
                    else -> stringResource(R.string.add_template)
                },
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
                    isError = errorText != null,
                    supportingText = if (errorText != null) {
                        { Text(errorText, color = MaterialTheme.colorScheme.error) }
                    } else {
                        null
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
            TextButton(
                enabled = validation == RuleValidation.OK,
                onClick = {
                    onConfirm(pattern.trim(), matchType)
                    onDismiss()
                },
            ) {
                Text(
                    if (editing) stringResource(R.string.save) else stringResource(R.string.add),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
