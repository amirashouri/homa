package com.homa.sms.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homa.sms.R
import uniffi.homa_core.ContentRule
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

private enum class AddTarget { WHITE_SENDER, BLACK_SENDER, WHITE_CONTENT, BLACK_CONTENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterRulesScreen(onBack: () -> Unit) {
    val viewModel: RulesViewModel = viewModel()
    val config by viewModel.config.collectAsState()
    var addTarget by remember { mutableStateOf<AddTarget?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.filter_rules)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.block_named))
                        Text(
                            stringResource(R.string.block_named_summary),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = config.blockAllNamedSenders,
                        onCheckedChange = { checked ->
                            viewModel.update { it.copy(blockAllNamedSenders = checked) }
                        },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            RuleListCard(
                title = stringResource(R.string.whitelist_senders),
                entries = config.whitelistSenders.map { "${it.pattern} (${it.matchType.name})" },
                onAdd = { addTarget = AddTarget.WHITE_SENDER },
                onDelete = { index ->
                    viewModel.update {
                        it.copy(whitelistSenders = it.whitelistSenders.filterIndexed { i, _ -> i != index })
                    }
                },
            )

            RuleListCard(
                title = stringResource(R.string.blacklist_senders),
                entries = config.blacklistSenders.map { "${it.pattern} (${it.matchType.name})" },
                onAdd = { addTarget = AddTarget.BLACK_SENDER },
                onDelete = { index ->
                    viewModel.update {
                        it.copy(blacklistSenders = it.blacklistSenders.filterIndexed { i, _ -> i != index })
                    }
                },
            )

            RuleListCard(
                title = stringResource(R.string.whitelist_content),
                entries = config.whitelistContent.map { it.template },
                onAdd = { addTarget = AddTarget.WHITE_CONTENT },
                onDelete = { index ->
                    viewModel.update {
                        it.copy(whitelistContent = it.whitelistContent.filterIndexed { i, _ -> i != index })
                    }
                },
            )

            RuleListCard(
                title = stringResource(R.string.blacklist_content),
                entries = config.blacklistContent.map { it.template },
                onAdd = { addTarget = AddTarget.BLACK_CONTENT },
                onDelete = { index ->
                    viewModel.update {
                        it.copy(blacklistContent = it.blacklistContent.filterIndexed { i, _ -> i != index })
                    }
                },
            )
        }
    }

    addTarget?.let { target ->
        AddRuleDialog(
            target = target,
            onDismiss = { addTarget = null },
            onConfirm = { pattern, matchType ->
                viewModel.update { current ->
                    when (target) {
                        AddTarget.WHITE_SENDER -> current.copy(
                            whitelistSenders = current.whitelistSenders + SenderRule(
                                UUID.randomUUID().toString(), pattern, matchType,
                            ),
                        )
                        AddTarget.BLACK_SENDER -> current.copy(
                            blacklistSenders = current.blacklistSenders + SenderRule(
                                UUID.randomUUID().toString(), pattern, matchType,
                            ),
                        )
                        AddTarget.WHITE_CONTENT -> current.copy(
                            whitelistContent = current.whitelistContent + ContentRule(
                                UUID.randomUUID().toString(), pattern,
                            ),
                        )
                        AddTarget.BLACK_CONTENT -> current.copy(
                            blacklistContent = current.blacklistContent + ContentRule(
                                UUID.randomUUID().toString(), pattern,
                            ),
                        )
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleListCard(
    title: String,
    entries: List<String>,
    onAdd: () -> Unit,
    onDelete: (Int) -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = title)
                }
            }
            if (entries.isEmpty()) {
                Text(
                    "—",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            entries.forEachIndexed { index, entry ->
                ListItem(
                    headlineContent = { Text(entry) },
                    trailingContent = {
                        IconButton(onClick = { onDelete(index) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete),
                            )
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRuleDialog(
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
                        listOf(SenderMatchType.EXACT, SenderMatchType.CONTAINS, SenderMatchType.STARTS_WITH)
                            .forEach { type ->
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
