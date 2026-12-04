package com.homa.sms.ui.conversations

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.homa.sms.R
import com.homa.sms.data.ListDensity
import com.homa.sms.data.SettingsStore
import com.homa.sms.ui.common.LoadErrorState
import com.homa.sms.ui.common.rememberListNow
import com.homa.sms.ui.common.showUndoSnackbar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedScreen(
    onOpenThread: (Long) -> Unit,
    onOpenThreadByAddress: (String) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: ConversationsViewModel = viewModel()
    val archived = viewModel.archived.collectAsLazyPagingItems()
    val context = LocalContext.current
    val settings by SettingsStore.get(context).settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)
    val unarchivedMessage = stringResource(R.string.conversation_unarchived)
    val deletedMessage = stringResource(R.string.conversation_deleted)

    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            val result = snackbarHostState.showUndoSnackbar(message, undoLabel)
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.archived)) },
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
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                archived.itemCount == 0 && archived.loadState.refresh is LoadState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }

                archived.itemCount == 0 && archived.loadState.refresh is LoadState.Error -> {
                    LoadErrorState(onRetry = archived::retry)
                }

                archived.itemCount == 0 -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.empty_archive),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    val now = rememberListNow()
                    LazyColumn(Modifier.fillMaxWidth().fillMaxSize()) {
                        items(count = archived.itemCount) { index ->
                            val conversation = archived[index]
                            if (conversation != null) {
                                ConversationRowItem(
                                    conversation = conversation,
                                    onClick = {
                                        viewModel.openConversation(conversation)
                                        if (conversation.threadId > 0) {
                                            onOpenThread(conversation.threadId)
                                        } else {
                                            onOpenThreadByAddress(conversation.address)
                                        }
                                    },
                                    onLongClick = {},
                                    onUnarchive = {
                                        viewModel.setArchived(conversation, archived = false)
                                    },
                                    onUnarchiveButton = {
                                        viewModel.setArchived(conversation, archived = false)
                                        showUndo(unarchivedMessage) {
                                            viewModel.setArchived(conversation, archived = true)
                                        }
                                    },
                                    onDelete = {
                                        viewModel.deleteWithUndo(listOf(conversation))
                                        showUndo(deletedMessage) { viewModel.undoDelete() }
                                    },
                                    onMarkRead = {
                                        viewModel.markRead(conversation)
                                    },
                                    onMarkUnread = {
                                        viewModel.markUnread(conversation)
                                    },
                                    onToggleMute = {
                                        viewModel.toggleMuted(conversation)
                                    },
                                    compact = settings.listDensity == ListDensity.COMPACT,
                                    now = now,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
