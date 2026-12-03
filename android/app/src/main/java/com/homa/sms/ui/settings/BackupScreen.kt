package com.homa.sms.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.MessageExport
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.RetentionPolicy
import com.homa.sms.data.SettingsStore
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class StorageStats(val bytes: Long, val messages: Int)

/** Local backup, storage usage and auto-delete retention (7.6.9). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val repository = remember { MessageRepository(context) }
    val store = remember { SettingsStore.get(context) }
    val settings by store.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var refresh by remember { mutableIntStateOf(0) }
    var showRetentionDialog by remember { mutableStateOf(false) }

    val stats by produceState(StorageStats(0, 0), refresh) {
        value = withContext(Dispatchers.IO) {
            StorageStats(repository.storageBytes(), repository.messageCount())
        }
    }

    val exportedMessage = stringResource(R.string.messages_exported)
    val exportFailedMessage = stringResource(R.string.messages_export_failed)
    val nothingPruned = stringResource(R.string.nothing_to_prune)

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = MessageExport.toCsv(
                        repository.allMessages(),
                        // Cached per address, so repeated senders cost one lookup.
                        displayName = { address -> ContactUtils.displayName(context, address) },
                    )
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(csv.toByteArray())
                    } ?: error("no output stream")
                }.isSuccess
            }
            notify(if (ok) exportedMessage else exportFailedMessage)
        }
    }

    fun pruneNow(days: Int) {
        scope.launch {
            val deleted = withContext(Dispatchers.IO) { repository.pruneByRetention(days) }
            refresh++
            notify(
                if (deleted > 0) resources.getString(R.string.pruned_count, deleted)
                else nothingPruned
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_retention)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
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
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.storage_usage),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(
                            R.string.storage_usage_value,
                            formatBytes(stats.bytes),
                            stats.messages,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { exportLauncher.launch(MessageExport.suggestedFileName()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.export_messages))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.export_messages_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.retention_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.retention_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingsRow(
                        title = stringResource(R.string.retention_keep_for),
                        summary = retentionLabel(settings.retentionDays),
                        onClick = { showRetentionDialog = true },
                    )
                    if (settings.retentionDays > 0) {
                        OutlinedButton(
                            onClick = { pruneNow(settings.retentionDays) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.delete_old_now))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.retention_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showRetentionDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.retention_keep_for),
            options = RetentionPolicy.options.map { days ->
                SettingOption(days, retentionLabel(days))
            },
            selected = settings.retentionDays,
            onSelect = { days ->
                store.setRetentionDays(days)
                if (days > 0) pruneNow(days)
            },
            onDismiss = { showRetentionDialog = false },
        )
    }
}

@Composable
private fun retentionLabel(days: Int): String =
    if (days <= 0) {
        stringResource(R.string.retention_forever)
    } else {
        stringResource(R.string.retention_days, days)
    }

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
