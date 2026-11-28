package com.homa.sms.ui.rules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homa.sms.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.SenderMatchType

private data class RuleEditorRequest(val target: RuleTarget, val item: RuleItem? = null)

private enum class ImportMode { MERGE, REPLACE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterRulesScreen(
    onBack: () -> Unit,
    onOpenSandbox: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: RulesViewModel = viewModel()
    val config by viewModel.config.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var editor by remember { mutableStateOf<RuleEditorRequest?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<FilterConfig?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    val exportedMessage = stringResource(R.string.rules_exported)
    val exportFailedMessage = stringResource(R.string.rules_export_failed)
    val importFailedMessage = stringResource(R.string.rules_import_failed)
    val ruleCountMessage = stringResource(R.string.rules_reapplied)

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = viewModel.exportJson()
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray())
                    } ?: error("no output stream")
                }.isSuccess
            }
            notify(if (ok) exportedMessage else exportFailedMessage)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: error("no input stream")
                    viewModel.importJson(text)
                }
            }
            result.onSuccess { pendingImport = it }
                .onFailure { error ->
                    notify("$importFailedMessage: ${error.message.orEmpty()}")
                }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.filter_rules)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.more_options),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.test_filter)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSandbox()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_rules)) },
                            onClick = {
                                menuExpanded = false
                                exportLauncher.launch("homa-rules.json")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.import_rules)) },
                            onClick = {
                                menuExpanded = false
                                importLauncher.launch(
                                    arrayOf(
                                        "application/json",
                                        "text/plain",
                                        "application/octet-stream",
                                    )
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.reset_rules),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                confirmReset = true
                            },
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
                        onCheckedChange = viewModel::setBlockAllNamedSenders,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.rule_priority_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            RuleListCard(
                title = stringResource(R.string.whitelist_senders),
                summary = stringResource(R.string.whitelist_senders_hint),
                target = RuleTarget.WHITE_SENDER,
                items = config.itemsFor(RuleTarget.WHITE_SENDER),
                onAdd = { editor = RuleEditorRequest(RuleTarget.WHITE_SENDER) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.WHITE_SENDER, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.WHITE_SENDER, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.WHITE_SENDER, item.index, delta)
                },
            )

            RuleListCard(
                title = stringResource(R.string.blacklist_senders),
                summary = stringResource(R.string.blacklist_senders_hint),
                target = RuleTarget.BLACK_SENDER,
                items = config.itemsFor(RuleTarget.BLACK_SENDER),
                onAdd = { editor = RuleEditorRequest(RuleTarget.BLACK_SENDER) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.BLACK_SENDER, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.BLACK_SENDER, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.BLACK_SENDER, item.index, delta)
                },
            )

            RuleListCard(
                title = stringResource(R.string.whitelist_content),
                summary = stringResource(R.string.whitelist_content_hint),
                target = RuleTarget.WHITE_CONTENT,
                items = config.itemsFor(RuleTarget.WHITE_CONTENT),
                onAdd = { editor = RuleEditorRequest(RuleTarget.WHITE_CONTENT) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.WHITE_CONTENT, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.WHITE_CONTENT, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.WHITE_CONTENT, item.index, delta)
                },
            )

            RuleListCard(
                title = stringResource(R.string.blacklist_content),
                summary = stringResource(R.string.blacklist_content_hint),
                target = RuleTarget.BLACK_CONTENT,
                items = config.itemsFor(RuleTarget.BLACK_CONTENT),
                onAdd = { editor = RuleEditorRequest(RuleTarget.BLACK_CONTENT) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.BLACK_CONTENT, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.BLACK_CONTENT, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.BLACK_CONTENT, item.index, delta)
                },
            )

            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.rules_sandbox_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenSandbox) {
                Text(stringResource(R.string.open_filter_sandbox))
            }
        }
    }

    editor?.let { request ->
        val editing = request.item
        RuleEditorDialog(
            target = request.target,
            initial = editing,
            existing = config.itemsFor(request.target)
                .filterIndexed { index, _ -> index != editing?.index },
            onDismiss = { editor = null },
            onConfirm = { pattern, matchType ->
                if (editing == null) {
                    viewModel.addRule(request.target, pattern, matchType)
                } else {
                    viewModel.editRule(request.target, editing.index, pattern, matchType)
                }
                notify(ruleCountMessage)
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_rules_title)) },
            text = { Text(stringResource(R.string.reset_rules_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    viewModel.resetToDefaults()
                    notify(ruleCountMessage)
                }) {
                    Text(stringResource(R.string.reset_rules_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    pendingImport?.let { incoming ->
        ImportChoiceDialog(
            onDismiss = { pendingImport = null },
            onConfirm = { mode ->
                pendingImport = null
                when (mode) {
                    ImportMode.MERGE -> viewModel.mergeWith(incoming)
                    ImportMode.REPLACE -> viewModel.replaceWith(incoming)
                }
                notify(ruleCountMessage)
            },
        )
    }
}

@Composable
private fun RuleListCard(
    title: String,
    summary: String,
    target: RuleTarget,
    items: List<RuleItem>,
    onAdd: () -> Unit,
    onEdit: (RuleItem) -> Unit,
    onDelete: (RuleItem) -> Unit,
    onMove: (RuleItem, Int) -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onAdd) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(
                            if (target.isSender) R.string.add_sender else R.string.add_template,
                        ),
                    )
                }
            }
            if (items.isEmpty()) {
                Text(
                    "—",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items.forEach { item ->
                RuleRow(
                    item = item,
                    canMoveUp = item.index > 0,
                    canMoveDown = item.index < items.lastIndex,
                    onEdit = { onEdit(item) },
                    onDelete = { onDelete(item) },
                    onMove = { delta -> onMove(item, delta) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun RuleRow(
    item: RuleItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val matchType = item.matchType
    ListItem(
        headlineContent = { Text(item.text) },
        supportingContent = if (matchType != null) {
            { Text(matchTypeLabel(matchType)) }
        } else {
            null
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.more_options),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.move_up)) },
                        leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                        enabled = canMoveUp,
                        onClick = {
                            menuExpanded = false
                            onMove(-1)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.move_down)) },
                        leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                        enabled = canMoveDown,
                        onClick = {
                            menuExpanded = false
                            onMove(1)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun matchTypeLabel(type: SenderMatchType): String = senderMatchTypeLabel(type)

@Composable
private fun ImportChoiceDialog(
    onDismiss: () -> Unit,
    onConfirm: (ImportMode) -> Unit,
) {
    var mode by remember { mutableStateOf(ImportMode.MERGE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_rules_title)) },
        text = {
            Column {
                Text(stringResource(R.string.import_rules_body))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = mode == ImportMode.MERGE,
                        onClick = { mode = ImportMode.MERGE },
                    )
                    Text(stringResource(R.string.import_merge))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = mode == ImportMode.REPLACE,
                        onClick = { mode = ImportMode.REPLACE },
                    )
                    Text(stringResource(R.string.import_replace))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(mode) }) {
                Text(stringResource(R.string.import_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
