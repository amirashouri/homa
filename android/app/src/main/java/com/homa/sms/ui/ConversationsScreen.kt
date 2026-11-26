package com.homa.sms.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.homa.sms.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    onOpenThread: (Long) -> Unit,
    onOpenThreadByAddress: (String) -> Unit,
    onOpenRules: () -> Unit,
    onOpenArchive: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: ConversationsViewModel = viewModel()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewMessage by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var showListMenu by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    val selected = remember { mutableStateMapOf<String, Conversation>() }
    val selectionMode = selected.isNotEmpty()

    val inbox = viewModel.inbox.collectAsLazyPagingItems()
    val spam = viewModel.spam.collectAsLazyPagingItems()
    val conversations = if (selectedTab == 0) inbox else spam
    val isSpamTab = selectedTab == 1

    val isDefault by viewModel.isDefault.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val inboxUnread by viewModel.inboxUnread.collectAsState()
    val spamUnread by viewModel.spamUnread.collectAsState()
    val spamConversations by viewModel.spamConversations.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)
    val archivedMessage = stringResource(R.string.conversation_archived)
    val deletedMessage = stringResource(R.string.conversation_deleted)
    val mutedMessage = stringResource(R.string.conversation_muted)

    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                withDismissAction = false,
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun clearSelection() = selected.clear()

    fun toggleSelection(conversation: Conversation) {
        if (selected.containsKey(conversation.address)) {
            selected.remove(conversation.address)
        } else {
            selected[conversation.address] = conversation
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDefaultState()
        viewModel.syncNow()
    }

    BackHandler(enabled = selectionMode || searchActive) {
        if (selectionMode) {
            clearSelection()
        } else {
            searchActive = false
            viewModel.clearSearch()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            when {
                selectionMode -> SelectionTopBar(
                    count = selected.size,
                    isSpamTab = isSpamTab,
                    onClose = { clearSelection() },
                    onMarkRead = {
                        viewModel.markAllRead(selected.values.toList())
                        clearSelection()
                    },
                    onMarkUnread = {
                        viewModel.markAllUnread(selected.values.toList())
                        clearSelection()
                    },
                    onArchive = {
                        viewModel.archiveAll(selected.values.toList(), archived = true)
                        clearSelection()
                    },
                    onMute = {
                        val targets = selected.values.toList()
                        viewModel.muteAll(targets, muted = true)
                        clearSelection()
                        showUndo(mutedMessage) {
                            viewModel.muteAll(targets, muted = false)
                        }
                    },
                    onBlock = {
                        viewModel.blockSenders(selected.values.toList())
                        clearSelection()
                    },
                    onMove = {
                        viewModel.setSpam(selected.values.toList(), isSpam = !isSpamTab)
                        clearSelection()
                    },
                    onDelete = {
                        viewModel.deleteWithUndo(selected.values.toList())
                        clearSelection()
                        showUndo(deletedMessage) { viewModel.undoDelete() }
                    },
                )

                searchActive -> SearchTopBar(
                    query = searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    onSearch = viewModel::submitSearch,
                    onClose = {
                        searchActive = false
                        viewModel.clearSearch()
                    },
                )

                else -> TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    actions = {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = stringResource(R.string.search),
                            )
                        }
                        IconButton(onClick = { showListMenu = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.more_options),
                            )
                        }
                        DropdownMenu(
                            expanded = showListMenu,
                            onDismissRequest = { showListMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.mark_all_read)) },
                                leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                                onClick = {
                                    showListMenu = false
                                    viewModel.markAllRead(isSpamTab)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.archived)) },
                                leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                onClick = {
                                    showListMenu = false
                                    onOpenArchive()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isSpamTab) stringResource(R.string.delete_all_spam)
                                        else stringResource(R.string.delete_all_conversations)
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = {
                                    showListMenu = false
                                    confirmDeleteAll = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.filter_rules)) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showListMenu = false
                                    onOpenRules()
                                },
                            )
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selectionMode && !searchActive) {
                FloatingActionButton(onClick = { showNewMessage = true }) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.new_message),
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (!isDefault) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.set_default_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.set_default_body),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = {
                            val intent = viewModel.createDefaultRoleIntent()
                            if (intent != null) {
                                roleLauncher.launch(intent)
                            } else {
                                Toast.makeText(context, "RoleManager unavailable", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text(stringResource(R.string.set_default_button))
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        clearSelection()
                    },
                    text = {
                        TabLabel(stringResource(R.string.tab_inbox), inboxUnread)
                    },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        clearSelection()
                    },
                    text = {
                        TabLabel(
                            stringResource(R.string.tab_spam),
                            badgeCount = spamConversations,
                        )
                    },
                )
            }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                val searching = searchActive && searchQuery.isNotBlank()

                when {
                    searchActive && searchQuery.isBlank() -> {
                        if (recentSearches.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    stringResource(R.string.search_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                item { RecentSearches(recentSearches, viewModel::useRecentSearch) }
                            }
                        }
                    }

                    !searching && conversations.itemCount == 0 &&
                        conversations.loadState.refresh is LoadState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    !searching && conversations.itemCount == 0 -> {
                        EmptyConversations(
                            isSpamTab = isSpamTab,
                            onGoToInbox = {
                                selectedTab = 0
                                clearSelection()
                            },
                        )
                    }

                    searching && conversations.itemCount == 0 -> {
                        EmptySearch(onClear = {
                            viewModel.clearSearch()
                        })
                    }

                    else -> {
                        LazyColumn(Modifier.fillMaxSize()) {
                            val firstUnread = (0 until conversations.itemCount)
                                .firstOrNull { conversations[it]?.unread == true }

                            items(
                                count = conversations.itemCount,
                                key = { index ->
                                    conversations.peek(index)?.address ?: "placeholder-$index"
                                },
                            ) { index ->
                                val conversation = conversations[index]
                                if (conversation != null) {
                                    val previous = if (index > 0) {
                                        conversations.peek(index - 1)
                                    } else {
                                        null
                                    }
                                    val startsDay = previous == null ||
                                        !Formatters.isSameDay(
                                            previous.timestamp,
                                            conversation.timestamp,
                                        )
                                    Column {
                                        if (startsDay) {
                                            DayHeader(daySectionLabel(conversation.timestamp))
                                        }
                                        if (index == firstUnread) {
                                            UnreadHeader()
                                        }
                                        ConversationRow(
                                            conversation = conversation,
                                            selected = selected.containsKey(conversation.address),
                                            selectionMode = selectionMode,
                                            onClick = {
                                                if (selectionMode) {
                                                    toggleSelection(conversation)
                                                } else {
                                                    viewModel.openConversation(conversation)
                                                    if (conversation.threadId > 0) {
                                                        onOpenThread(conversation.threadId)
                                                    } else {
                                                        onOpenThreadByAddress(conversation.address)
                                                    }
                                                }
                                            },
                                            onLongClick = { toggleSelection(conversation) },
                                            onArchive = {
                                                viewModel.setArchived(conversation, archived = true)
                                                showUndo(archivedMessage) {
                                                    viewModel.setArchived(conversation, archived = false)
                                                }
                                            },
                                            onDelete = {
                                                viewModel.deleteWithUndo(listOf(conversation))
                                                showUndo(deletedMessage) { viewModel.undoDelete() }
                                            },
                                            onNotSpam = if (isSpamTab) {
                                                {
                                                    viewModel.unspamAndWhitelist(conversation.address)
                                                }
                                            } else null,
                                            onBlock = if (isSpamTab) {
                                                {
                                                    viewModel.blockSender(
                                                        conversation.address,
                                                        conversation.threadId,
                                                    )
                                                }
                                            } else null,
                                            onMarkRead = {
                                                viewModel.markRead(conversation)
                                            },
                                            onMarkUnread = {
                                                viewModel.markUnread(conversation)
                                            },
                                            onTogglePin = {
                                                viewModel.togglePinned(conversation)
                                            },
                                            onToggleMute = {
                                                viewModel.toggleMuted(conversation)
                                            },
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
    }

    if (showNewMessage) {
        NewMessageDialog(
            onDismiss = { showNewMessage = false },
            onOpen = { address ->
                showNewMessage = false
                onOpenThreadByAddress(address)
            },
        )
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = {
                Text(
                    if (isSpamTab) stringResource(R.string.confirm_delete_spam_body)
                    else stringResource(R.string.confirm_delete_all_body)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    if (isSpamTab) viewModel.deleteAllSpam() else viewModel.deleteAllInbox()
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    isSpamTab: Boolean,
    onClose: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onArchive: () -> Unit,
    onMute: () -> Unit,
    onBlock: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMore by remember { mutableStateOf(false) }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
            }
        },
        title = { Text(stringResource(R.string.selected_count, count)) },
        actions = {
            IconButton(onClick = onMarkRead) {
                Icon(Icons.Default.DoneAll, contentDescription = stringResource(R.string.mark_read))
            }
            IconButton(onClick = onArchive) {
                Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.archive))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
            }
            IconButton(onClick = { showMore = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_unread)) },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMarkUnread()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mute)) },
                    leadingIcon = { Icon(Icons.Default.NotificationsOff, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMute()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.block_sender)) },
                    leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onBlock()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isSpamTab) stringResource(R.string.move_to_inbox)
                            else stringResource(R.string.move_to_spam)
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.MoveToInbox, contentDescription = null) },
                    onClick = {
                        showMore = false
                        onMove()
                    },
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
) {
    TopAppBar(
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun TabLabel(text: String, badgeCount: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text)
        if (badgeCount > 0) {
            Spacer(Modifier.width(6.dp))
            Badge {
                Text(if (badgeCount > 99) "99+" else badgeCount.toString())
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onNotSpam: (() -> Unit)?,
    onBlock: (() -> Unit)?,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
) {
    ConversationRowItem(
        conversation = conversation,
        onClick = onClick,
        onLongClick = onLongClick,
        selected = selected,
        selectionMode = selectionMode,
        onArchive = onArchive,
        onDelete = onDelete,
        onNotSpam = onNotSpam,
        onBlock = onBlock,
        onMarkRead = onMarkRead,
        onMarkUnread = onMarkUnread,
        onTogglePin = onTogglePin,
        onToggleMute = onToggleMute,
    )
}

@Composable
private fun UnreadHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.unread),
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EmptyConversations(
    isSpamTab: Boolean,
    onGoToInbox: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(
            if (isSpamTab) stringResource(R.string.empty_spam) else stringResource(R.string.empty_inbox),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isSpamTab) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGoToInbox) {
                Text(stringResource(R.string.go_to_inbox))
            }
        }
    }
}

@Composable
private fun EmptySearch(onClear: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.no_results),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onClear) {
            Text(stringResource(R.string.clear_search))
        }
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    onSelect: (String) -> Unit,
) {
    if (recent.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.recent_searches),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        recent.forEach { query ->
            ListItem(
                headlineContent = { Text(query) },
                leadingContent = { Icon(Icons.Default.History, contentDescription = null) },
                modifier = Modifier.clickable { onSelect(query) },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewMessageDialog(
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var address by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_message)) },
        text = {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.sender_pattern)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (address.isNotBlank()) {
                    onOpen(address.trim())
                    onDismiss()
                }
            }) {
                Text(stringResource(R.string.send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
