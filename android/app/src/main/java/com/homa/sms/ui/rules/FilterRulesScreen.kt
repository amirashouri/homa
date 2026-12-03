package com.homa.sms.ui.rules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.homa.sms.R
import com.homa.sms.ui.common.SectionHeader
import com.homa.sms.ui.common.showUndoSnackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.SenderMatchType

private data class RuleEditorRequest(val target: RuleTarget, val item: RuleItem? = null)

private enum class ImportMode { MERGE, REPLACE }

/** Rows shown per section before the "Show all" control. */
private const val RULE_PREVIEW_COUNT = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterRulesScreen(
    onBack: () -> Unit,
    onOpenSandbox: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: RulesViewModel = viewModel()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val pendingChange by viewModel.pendingChange.collectAsStateWithLifecycle()
    val undoConfig by viewModel.undoConfig.collectAsStateWithLifecycle()
    val previewing by viewModel.previewing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Map each list once per config change instead of rebuilding all four on
    // every recomposition (menu toggles, scroll state, snackbars, ...).
    val itemsByTarget = remember(config) {
        RuleTarget.values().associateWith { config.itemsFor(it) }
    }

    var editor by remember { mutableStateOf<RuleEditorRequest?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<FilterConfig?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    // Long lists collapse to a short preview so a big blacklist does not push
    // the other sections out of reach; each section expands independently.
    var whiteSendersExpanded by rememberSaveable { mutableStateOf(false) }
    var blackSendersExpanded by rememberSaveable { mutableStateOf(false) }
    var whiteContentExpanded by rememberSaveable { mutableStateOf(false) }
    var blackContentExpanded by rememberSaveable { mutableStateOf(false) }

    val exportedMessage = stringResource(R.string.rules_exported)
    val exportFailedMessage = stringResource(R.string.rules_export_failed)
    val importFailedMessage = stringResource(R.string.rules_import_failed)
    val ruleCountMessage = stringResource(R.string.rules_reapplied)
    val rulesUpdatedMessage = stringResource(R.string.rules_updated_undo)
    val undoLabel = stringResource(R.string.undo)

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    // Every committed edit (with or without an impact prompt) can be undone,
    // which restores the previous rules and re-scores the history again.
    LaunchedEffect(undoConfig) {
        if (undoConfig == null) return@LaunchedEffect
        val result = snackbarHostState.showUndoSnackbar(rulesUpdatedMessage, undoLabel)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLastChange()
        else viewModel.clearUndo()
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
            Column {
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
                // The preview reads the whole history; a thin bar is enough to
                // show that a tap on Save is being worked on.
                if (previewing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
    ) { padding ->
        if (!loaded) {
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            // Plain list row with a switch, the same pattern as the settings
            // page instead of a one-item card.
            item(key = "block-named") {
                ListItem(
                    content = { Text(stringResource(R.string.block_named)) },
                    supportingContent = {
                        Text(stringResource(R.string.block_named_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = config.blockAllNamedSenders,
                            onCheckedChange = null,
                        )
                    },
                    modifier = Modifier.toggleable(
                        value = config.blockAllNamedSenders,
                        onValueChange = viewModel::setBlockAllNamedSenders,
                        role = Role.Switch,
                    ),
                )
            }

            item(key = "priority-hint") {
                Text(
                    stringResource(R.string.rule_priority_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

            ruleSection(
                title = R.string.whitelist_senders,
                summary = R.string.whitelist_senders_hint,
                target = RuleTarget.WHITE_SENDER,
                items = itemsByTarget.getValue(RuleTarget.WHITE_SENDER),
                expanded = whiteSendersExpanded,
                onToggleExpanded = { whiteSendersExpanded = !whiteSendersExpanded },
                onAdd = { editor = RuleEditorRequest(RuleTarget.WHITE_SENDER) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.WHITE_SENDER, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.WHITE_SENDER, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.WHITE_SENDER, item.index, delta)
                },
            )

            ruleSection(
                title = R.string.blacklist_senders,
                summary = R.string.blacklist_senders_hint,
                target = RuleTarget.BLACK_SENDER,
                items = itemsByTarget.getValue(RuleTarget.BLACK_SENDER),
                expanded = blackSendersExpanded,
                onToggleExpanded = { blackSendersExpanded = !blackSendersExpanded },
                onAdd = { editor = RuleEditorRequest(RuleTarget.BLACK_SENDER) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.BLACK_SENDER, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.BLACK_SENDER, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.BLACK_SENDER, item.index, delta)
                },
            )

            ruleSection(
                title = R.string.whitelist_content,
                summary = R.string.whitelist_content_hint,
                target = RuleTarget.WHITE_CONTENT,
                items = itemsByTarget.getValue(RuleTarget.WHITE_CONTENT),
                expanded = whiteContentExpanded,
                onToggleExpanded = { whiteContentExpanded = !whiteContentExpanded },
                onAdd = { editor = RuleEditorRequest(RuleTarget.WHITE_CONTENT) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.WHITE_CONTENT, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.WHITE_CONTENT, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.WHITE_CONTENT, item.index, delta)
                },
            )

            ruleSection(
                title = R.string.blacklist_content,
                summary = R.string.blacklist_content_hint,
                target = RuleTarget.BLACK_CONTENT,
                items = itemsByTarget.getValue(RuleTarget.BLACK_CONTENT),
                expanded = blackContentExpanded,
                onToggleExpanded = { blackContentExpanded = !blackContentExpanded },
                onAdd = { editor = RuleEditorRequest(RuleTarget.BLACK_CONTENT) },
                onEdit = { editor = RuleEditorRequest(RuleTarget.BLACK_CONTENT, it) },
                onDelete = { viewModel.deleteRule(RuleTarget.BLACK_CONTENT, it.index) },
                onMove = { item, delta ->
                    viewModel.moveRule(RuleTarget.BLACK_CONTENT, item.index, delta)
                },
            )

            item(key = "sandbox-hint") {
                Text(
                    stringResource(R.string.rules_sandbox_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }
            item(key = "sandbox-button") {
                TextButton(
                    onClick = onOpenSandbox,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                ) {
                    Text(stringResource(R.string.open_filter_sandbox))
                }
            }
            item(key = "bottom-spacer") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editor?.let { request ->
        val editing = request.item
        RuleEditorDialog(
            target = request.target,
            initial = editing,
            existing = itemsByTarget.getValue(request.target)
                .filterIndexed { index, _ -> index != editing?.index },
            onDismiss = { editor = null },
            onConfirm = { pattern, matchType ->
                if (editing == null) {
                    viewModel.addRule(request.target, pattern, matchType)
                    // A new rule is appended, so expand a collapsed preview or
                    // the row the user just added would stay hidden.
                    when (request.target) {
                        RuleTarget.WHITE_SENDER -> whiteSendersExpanded = true
                        RuleTarget.BLACK_SENDER -> blackSendersExpanded = true
                        RuleTarget.WHITE_CONTENT -> whiteContentExpanded = true
                        RuleTarget.BLACK_CONTENT -> blackContentExpanded = true
                    }
                } else {
                    viewModel.editRule(request.target, editing.index, pattern, matchType)
                }
                // The snackbar comes from the undo state, so a change that is
                // still waiting for the impact prompt does not announce itself
                // as saved.
            },
        )
    }

    pendingChange?.let { pending ->
        val impact = pending.impact
        AlertDialog(
            onDismissRequest = viewModel::cancelPendingChange,
            title = { Text(stringResource(R.string.rule_impact_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.rule_impact_body, impact.total))
                    if (impact.toSpam > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.rule_impact_to_spam, impact.toSpam))
                    }
                    if (impact.toInbox > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.rule_impact_to_inbox, impact.toInbox))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmPendingChange) {
                    Text(stringResource(R.string.rule_impact_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelPendingChange) {
                    Text(stringResource(R.string.cancel))
                }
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

/**
 * Emits one section (header, rows or empty placeholder) into a [LazyColumn] so
 * only the visible rules are composed. With a large rules file the previous
 * eager `Column` composed every row in a single frame, which made the screen
 * take seconds to open and scroll.
 */
private fun LazyListScope.ruleSection(
    @StringRes title: Int,
    @StringRes summary: Int,
    target: RuleTarget,
    items: List<RuleItem>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (RuleItem) -> Unit,
    onDelete: (RuleItem) -> Unit,
    onMove: (RuleItem, Int) -> Unit,
) {
    item(key = "${target.name}-header") {
        SectionHeader(
            title = stringResource(title),
            supporting = stringResource(summary),
            trailing = {
                IconButton(onClick = onAdd) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(
                            if (target.isSender) R.string.add_sender else R.string.add_template,
                        ),
                    )
                }
            },
        )
    }
    if (items.isEmpty()) {
        item(key = "${target.name}-empty") {
            Text(
                "—",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
            )
        }
        return
    }
    // Collapse a long list to a short preview so it cannot push the sections
    // below it off the screen.
    val visible = if (expanded || items.size <= RULE_PREVIEW_COUNT) {
        items
    } else {
        items.take(RULE_PREVIEW_COUNT)
    }
    itemsIndexed(
        items = visible,
        key = { _, item -> "${target.name}-${item.id}" },
    ) { index, item ->
        RuleRow(
            item = item,
            canMoveUp = item.index > 0,
            canMoveDown = item.index < items.lastIndex,
            onEdit = { onEdit(item) },
            onDelete = { onDelete(item) },
            onMove = { delta -> onMove(item, delta) },
        )
        // Dividers only between rows: a trailing line would sit on the
        // section edge and read as a clipped border.
        if (index != visible.lastIndex) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
    if (items.size > RULE_PREVIEW_COUNT) {
        item(key = "${target.name}-toggle") {
            TextButton(
                onClick = onToggleExpanded,
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text(
                    if (expanded) {
                        stringResource(R.string.rules_show_less)
                    } else {
                        stringResource(R.string.rules_show_all, items.size)
                    },
                )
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
        modifier = Modifier.fillMaxWidth(),
        content = { Text(item.text) },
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
