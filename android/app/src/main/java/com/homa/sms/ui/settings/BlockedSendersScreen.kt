package com.homa.sms.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homa.sms.R
import com.homa.sms.data.RuleText
import com.homa.sms.ui.conversations.ImportProgressCard
import com.homa.sms.ui.conversations.SearchTopBar
import com.homa.sms.ui.rules.RuleEditorDialog
import com.homa.sms.ui.rules.RuleItem
import com.homa.sms.ui.rules.RuleTarget
import com.homa.sms.ui.rules.senderMatchTypeLabel
import kotlinx.coroutines.launch
import uniffi.homa_core.SenderRule

/**
 * App-local block list. Blocked senders can also be imported from Android's
 * device-wide blocked-number list, which is readable while Homa is the default
 * SMS app; messaging apps that keep a private list are out of reach.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedSendersScreen(onBack: () -> Unit) {
    val viewModel: BlockedSendersViewModel = viewModel()
    val blocked by viewModel.blocked.collectAsStateWithLifecycle()
    val system by viewModel.systemBlocklist.collectAsStateWithLifecycle()
    val importProgress by viewModel.systemImportProgress.collectAsStateWithLifecycle()
    val importOutcome by viewModel.systemImport.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showEditor by remember { mutableStateOf(false) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val visibleBlocked = remember(blocked, query) { filterBlockedSenders(blocked, query) }

    val unblockedMessage = stringResource(R.string.sender_unblocked)
    val blockedMessage = stringResource(R.string.sender_blocked)

    LaunchedEffect(importOutcome) {
        val outcome = importOutcome ?: return@LaunchedEffect
        viewModel.consumeSystemImport()
        val message = when {
            outcome.failed -> context.getString(R.string.import_system_blocks_failed)
            outcome.imported > 0 ->
                context.getString(R.string.import_system_blocks_done, outcome.imported)

            else -> context.getString(R.string.import_system_blocks_none)
        }
        snackbarHostState.showSnackbar(message)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (searchActive) {
                SearchTopBar(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = {},
                    onClose = {
                        searchActive = false
                        query = ""
                    },
                    placeholder = R.string.search_blocked_senders,
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.blocked_senders)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    },
                    actions = {
                        if (blocked.isNotEmpty()) {
                            IconButton(onClick = { searchActive = true }) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = stringResource(R.string.search),
                                )
                            }
                        }
                        IconButton(onClick = { showEditor = true }) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.block_number),
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            val progress = importProgress
            if (progress != null) {
                item(key = "system-blocklist-progress") {
                    ImportProgressCard(
                        progress = progress,
                        titleRes = R.string.import_system_blocks_progress_title,
                        readingRes = R.string.import_system_blocks_reading,
                        countRes = R.string.import_system_blocks_count,
                    )
                }
            } else if (!searchActive && system.available && system.importable > 0) {
                item(key = "system-blocklist") {
                    SystemBlocklistImportCard(
                        importable = system.importable,
                        importing = system.importing,
                        onImport = viewModel::importSystemBlocked,
                    )
                }
            }
            if (blocked.isEmpty()) {
                if (progress == null) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.no_blocked_senders),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                        )
                    }
                }
            } else {
                if (!searchActive) {
                    item(key = "summary") {
                        Text(
                            stringResource(R.string.blocked_senders_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                if (visibleBlocked.isEmpty()) {
                    item(key = "no-match") {
                        Text(
                            stringResource(R.string.no_blocked_senders_match),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                        )
                    }
                } else {
                    items(visibleBlocked, key = { it.id }) { rule ->
                        BlockedRow(
                            rule = rule,
                            onUnblock = {
                                viewModel.unblock(rule)
                                scope.launch { snackbarHostState.showSnackbar(unblockedMessage) }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (showEditor) {
        RuleEditorDialog(
            target = RuleTarget.BLACK_SENDER,
            existing = blocked.mapIndexed { index, rule ->
                RuleItem(index, rule.pattern, rule.matchType)
            },
            onDismiss = { showEditor = false },
            onConfirm = { pattern, _ ->
                viewModel.add(pattern)
                scope.launch { snackbarHostState.showSnackbar(blockedMessage) }
            },
        )
    }
}

/**
 * Filters the block list with the same comparison form the core uses, so a
 * Persian-digit or Arabic-variant query still finds the stored number.
 */
internal fun filterBlockedSenders(blocked: List<SenderRule>, query: String): List<SenderRule> {
    val needle = RuleText.normalize(query)
    if (needle.isEmpty()) return blocked
    return blocked.filter { RuleText.normalize(it.pattern).contains(needle) }
}

/**
 * Shown only while the device list still holds numbers Homa does not block, so
 * the action never offers an import that would change nothing.
 */
@Composable
private fun SystemBlocklistImportCard(
    importable: Int,
    importing: Boolean,
    onImport: () -> Unit,
) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.import_system_blocks_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.import_system_blocks_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            TextButton(
                onClick = onImport,
                enabled = !importing,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.import_system_blocks_action, importable))
            }
        }
    }
}

@Composable
private fun BlockedRow(rule: SenderRule, onUnblock: () -> Unit) {
    ListItem(
        content = { Text(rule.pattern) },
        supportingContent = { Text(senderMatchTypeLabel(rule.matchType)) },
        trailingContent = {
            TextButton(onClick = onUnblock) {
                Text(stringResource(R.string.unblock))
            }
        },
    )
}
