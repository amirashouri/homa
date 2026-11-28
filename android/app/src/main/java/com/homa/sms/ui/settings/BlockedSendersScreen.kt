package com.homa.sms.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homa.sms.R
import com.homa.sms.ui.rules.RuleEditorDialog
import com.homa.sms.ui.rules.RuleItem
import com.homa.sms.ui.rules.RuleTarget
import com.homa.sms.ui.rules.senderMatchTypeLabel
import kotlinx.coroutines.launch
import uniffi.homa_core.SenderRule

/** App-local block list (7.6.4). System block lists need MODIFY_PHONE_STATE. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedSendersScreen(onBack: () -> Unit) {
    val viewModel: BlockedSendersViewModel = viewModel()
    val blocked by viewModel.blocked.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showEditor by remember { mutableStateOf(false) }

    val unblockedMessage = stringResource(R.string.sender_unblocked)
    val blockedMessage = stringResource(R.string.sender_blocked)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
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
                    IconButton(onClick = { showEditor = true }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.block_number),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (blocked.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.no_blocked_senders),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Text(
                            stringResource(R.string.blocked_senders_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    items(blocked, key = { it.id }) { rule ->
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

@Composable
private fun BlockedRow(rule: SenderRule, onUnblock: () -> Unit) {
    ListItem(
        headlineContent = { Text(rule.pattern) },
        supportingContent = { Text(senderMatchTypeLabel(rule.matchType)) },
        trailingContent = {
            TextButton(onClick = onUnblock) {
                Text(stringResource(R.string.unblock))
            }
        },
    )
}
