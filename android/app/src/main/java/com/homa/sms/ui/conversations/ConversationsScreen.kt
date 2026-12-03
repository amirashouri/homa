package com.homa.sms.ui.conversations

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.homa.sms.R
import com.homa.sms.data.ListDensity
import com.homa.sms.data.SettingsStore
import com.homa.sms.data.SpamSenderRow
import com.homa.sms.ui.common.showUndoSnackbar
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.PermissionGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    onOpenThread: (Long) -> Unit,
    onOpenThreadByAddress: (String) -> Unit,
    onOpenRules: () -> Unit,
    onOpenArchive: () -> Unit,
    onNewMessage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    initialSpamTab: Boolean = false,
    initialSearch: Boolean = false,
    /** Non-null only in debug builds; shows the SMS test lab in the top bar. */
    onOpenTestLab: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val viewModel: ConversationsViewModel = viewModel()
    val settings by SettingsStore.get(context).settings.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(if (initialSpamTab) 1 else 0) }
    var searchActive by remember { mutableStateOf(initialSearch) }
    var showListMenu by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var smsPermissionsMissing by remember {
        mutableStateOf(!AppPermissions.isGranted(context, PermissionGroup.SMS))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled =
                    NotificationManagerCompat.from(context).areNotificationsEnabled()
                val wasMissing = smsPermissionsMissing
                smsPermissionsMissing = !AppPermissions.isGranted(context, PermissionGroup.SMS)
                // A grant from the permission screen or the system settings only
                // reaches the app on resume; sync now so the inbox fills without
                // the user having to leave the tab and come back.
                if (wasMissing && !smsPermissionsMissing) viewModel.syncNow()
                // Role can be revoked outside the app (another SMS app takes it),
                // so re-check on every resume instead of trusting a startup value.
                viewModel.refreshDefaultState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val selected = remember { mutableStateMapOf<String, Conversation>() }
    val selectionMode = selected.isNotEmpty()

    val inbox = viewModel.inbox.collectAsLazyPagingItems()
    val spam = viewModel.spam.collectAsLazyPagingItems()
    val includeSpamInSearch by viewModel.includeSpamInSearch.collectAsStateWithLifecycle()
    val conversations = if (selectedTab == 0) inbox else spam
    val isSpamTab = selectedTab == 1

    // Paging snapshots do not see rows committed after their initial query if
    // that query and the import raced; reload both lists once a sync returns.
    val syncGeneration by viewModel.syncGeneration.collectAsStateWithLifecycle()
    LaunchedEffect(syncGeneration) {
        if (syncGeneration > 0) {
            inbox.refresh()
            spam.refresh()
        }
    }

    val isDefault by viewModel.isDefault.collectAsStateWithLifecycle()
    val roleLost by viewModel.roleLost.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val inboxUnread by viewModel.inboxUnread.collectAsStateWithLifecycle()
    val spamConversations by viewModel.spamConversations.collectAsStateWithLifecycle()

    // The digest is three aggregate queries over the spam rows; only subscribe
    // while the Spam tab is showing so a bulk import does not pay for them.
    val spamBlockedRecently by if (isSpamTab) {
        viewModel.spamBlockedRecently.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(0) }
    }
    val spamBlockedTotal by if (isSpamTab) {
        viewModel.spamBlockedTotal.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(0) }
    }
    val topSpamSenders by if (isSpamTab) {
        viewModel.topSpamSenders.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList<SpamSenderRow>()) }
    }
    val similarSenderOffer by viewModel.similarSenderOffer.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.undo)
    val archivedMessage = stringResource(R.string.conversation_archived)
    val deletedMessage = stringResource(R.string.conversation_deleted)
    val mutedMessage = stringResource(R.string.conversation_muted)
    val movedSpamMessage = stringResource(R.string.conversation_moved_spam)
    val movedInboxMessage = stringResource(R.string.conversation_moved_inbox)
    val senderBlockedMessage = stringResource(R.string.sender_blocked)

    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            val result = snackbarHostState.showUndoSnackbar(message, undoLabel)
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

    fun open(conversation: Conversation) {
        viewModel.openConversation(conversation)
        if (conversation.threadId > 0) {
            onOpenThread(conversation.threadId)
        } else {
            onOpenThreadByAddress(conversation.address)
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDefaultState()
        viewModel.syncNow()
    }

    fun requestDefaultRole() {
        val intent = viewModel.createDefaultRoleIntent()
        if (intent != null) {
            roleLauncher.launch(intent)
        } else {
            Toast.makeText(context, R.string.role_unavailable, Toast.LENGTH_SHORT).show()
        }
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
                        val targets = selected.values.toList()
                        val toSpam = !isSpamTab
                        viewModel.setSpam(targets, isSpam = toSpam)
                        clearSelection()
                        showUndo(if (toSpam) movedSpamMessage else movedInboxMessage) {
                            viewModel.undoSpam(targets, movedToSpam = toSpam)
                        }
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

                else -> ConversationTopBar(
                    isSpamTab = isSpamTab,
                    menuExpanded = showListMenu,
                    onMenuExpandedChange = { showListMenu = it },
                    onSearch = { searchActive = true },
                    onMarkAllRead = { viewModel.markAllRead(isSpamTab) },
                    onOpenArchive = onOpenArchive,
                    onDeleteAll = { confirmDeleteAll = true },
                    onOpenRules = onOpenRules,
                    onOpenSettings = onOpenSettings,
                    onOpenTestLab = onOpenTestLab,
                )
            }
        },
        floatingActionButton = {
            if (!selectionMode && !searchActive) {
                FloatingActionButton(onClick = onNewMessage) {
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
                if (roleLost) {
                    RoleLostCard(onRequestRole = ::requestDefaultRole)
                } else {
                    DefaultSmsCard(onRequestRole = ::requestDefaultRole)
                }
            }
            if (smsPermissionsMissing) {
                PermissionsCard(onOpenPermissions = onOpenPermissions)
            }
            if (!notificationsEnabled) {
                NotificationPermissionCard(
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                        )
                    },
                )
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        clearSelection()
                    },
                    text = { TabLabel(stringResource(R.string.tab_inbox), inboxUnread) },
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

            // Only an Inbox search can look past the filter; the Spam tab is
            // already spam, and the archive has its own screen.
            if (searchActive && searchQuery.isNotBlank() && selectedTab == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.search_include_spam),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = includeSpamInSearch,
                        onCheckedChange = viewModel::setIncludeSpamInSearch,
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                if (searchActive && searchQuery.isBlank()) {
                    RecentSearchesPanel(
                        recent = recentSearches,
                        onSelect = viewModel::useRecentSearch,
                    )
                } else {
                    val onToggleSelectionLambda: (Conversation) -> Unit = remember { { c -> toggleSelection(c) } }
                    val onOpenLambda: (Conversation) -> Unit = remember { { c -> open(c) } }
                    val onArchiveLambda: (Conversation) -> Unit = remember(archivedMessage) {
                        { conversation ->
                            viewModel.setArchived(conversation, archived = true)
                            showUndo(archivedMessage) {
                                viewModel.setArchived(conversation, archived = false)
                            }
                        }
                    }
                    val onDeleteLambda: (Conversation) -> Unit = remember(deletedMessage) {
                        { conversation ->
                            viewModel.deleteWithUndo(listOf(conversation))
                            showUndo(deletedMessage) { viewModel.undoDelete() }
                        }
                    }
                    val onNotSpamLambda: (Conversation) -> Unit = remember(movedInboxMessage) {
                        { conversation ->
                            viewModel.unspamAndWhitelist(conversation.address)
                            showUndo(movedInboxMessage) {
                                viewModel.undoSpam(listOf(conversation), movedToSpam = false)
                            }
                        }
                    }
                    val onBlockLambda: (Conversation) -> Unit = remember { { conversation -> viewModel.blockSender(conversation.address, conversation.threadId) } }
                    val onMarkAsSpamLambda: (Conversation) -> Unit = remember(movedSpamMessage) {
                        { conversation ->
                            viewModel.markAsSpam(conversation)
                            showUndo(movedSpamMessage) {
                                viewModel.undoSpam(listOf(conversation), movedToSpam = true)
                            }
                        }
                    }
                    val onMarkReadLambda: (Conversation) -> Unit = remember { { conversation -> viewModel.markRead(conversation) } }
                    val onMarkUnreadLambda: (Conversation) -> Unit = remember { { conversation -> viewModel.markUnread(conversation) } }
                    val onTogglePinLambda: (Conversation) -> Unit = remember { { conversation -> viewModel.togglePinned(conversation) } }
                    val onToggleMuteLambda: (Conversation) -> Unit = remember { { conversation -> viewModel.toggleMuted(conversation) } }
                    val onGoToInboxLambda: () -> Unit = remember { { selectedTab = 0; clearSelection() } }
                    val onClearSearchLambda: () -> Unit = remember { { viewModel.clearSearch() } }

                    ConversationList(
                        conversations = conversations,
                        selected = selected,
                        isSpamTab = isSpamTab,
                        searching = searchActive && searchQuery.isNotBlank(),
                        compact = settings.listDensity == ListDensity.COMPACT,
                        onToggleSelection = onToggleSelectionLambda,
                        onOpen = onOpenLambda,
                        onArchive = onArchiveLambda,
                        onDelete = onDeleteLambda,
                        onNotSpam = onNotSpamLambda,
                        onMarkAsSpam = onMarkAsSpamLambda,
                        onBlock = onBlockLambda,
                        onMarkRead = onMarkReadLambda,
                        onMarkUnread = onMarkUnreadLambda,
                        onTogglePin = onTogglePinLambda,
                        onToggleMute = onToggleMuteLambda,
                        onGoToInbox = onGoToInboxLambda,
                        onClearSearch = onClearSearchLambda,
                        header = if (isSpamTab && !searchActive && !selectionMode) {
                            {
                                SpamDigestCard(
                                    blockedRecently = spamBlockedRecently,
                                    blockedTotal = spamBlockedTotal,
                                    topSenders = topSpamSenders,
                                    onOpenSender = { sender ->
                                        onOpenThreadByAddress(sender.address)
                                    },
                                    onBlockSender = { sender ->
                                        viewModel.blockSender(
                                            sender.address,
                                            sender.threadId,
                                        )
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                senderBlockedMessage,
                                            )
                                        }
                                    },
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    if (confirmDeleteAll) {
        DeleteAllDialog(
            isSpamTab = isSpamTab,
            onDismiss = { confirmDeleteAll = false },
            onConfirm = {
                confirmDeleteAll = false
                if (isSpamTab) viewModel.deleteAllSpam() else viewModel.deleteAllInbox()
            },
        )
    }

    similarSenderOffer?.let { offer ->
        val blockedMessage = stringResource(R.string.block_similar_blocked, offer.prefix)
        BlockSimilarSendersDialog(
            offer = offer,
            onDismiss = viewModel::dismissSimilarSenderOffer,
            onConfirm = {
                viewModel.blockSimilarSenders()
                scope.launch { snackbarHostState.showSnackbar(blockedMessage) }
            },
        )
    }
}

/**
 * Nudge to become the default SMS app. It starts with the full explanation and
 * folds into a compact action card after a few seconds so it stops pushing the
 * conversation list down.
 */
@Composable
private fun DefaultSmsCard(onRequestRole: () -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(EXPANDED_CARD_DELAY_MS)
        expanded = false
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) +
                    expandVertically(expandFrom = Alignment.Top))
                    .togetherWith(
                        fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Top)
                    )
                    .using(
                        // A tween keeps the fold to the same 220 ms as the fade.
                        // A bouncy spring overshot and re-measured the whole page
                        // (including the paging list below) for most of a second
                        // every time the card collapsed.
                        SizeTransform(clip = false) { _, _ ->
                            tween(220, easing = LinearOutSlowInEasing)
                        }
                    )
            },
            label = "defaultSmsCard",
        ) { showDetails ->
            if (showDetails) {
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
                    Button(onClick = onRequestRole) {
                        Text(stringResource(R.string.set_default_button))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.set_default_compact),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = onRequestRole) {
                        Text(stringResource(R.string.set_default_button))
                    }
                }
            }
        }
    }
}

private const val EXPANDED_CARD_DELAY_MS = 3_000L

/**
 * Shown when Homa held ROLE_SMS and lost it while installed: filtering has
 * stopped, so this is an error state rather than the first-run nudge.
 */
@Composable
private fun RoleLostCard(onRequestRole: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.role_lost_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.role_lost_body),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onRequestRole) {
                Text(stringResource(R.string.set_default_button))
            }
        }
    }
}

@Composable
private fun PermissionsCard(onOpenPermissions: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.permission_sms_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.permission_sms_rationale),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpenPermissions) {
                Text(stringResource(R.string.review_permissions))
            }
        }
    }
}

@Composable
private fun NotificationPermissionCard(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.notifications_disabled_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.notifications_disabled_body),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpenSettings) {
                Text(stringResource(R.string.open_notification_settings))
            }
        }
    }
}

@Composable
private fun DeleteAllDialog(
    isSpamTab: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.confirm_delete_title)) },
        text = {
            Text(
                if (isSpamTab) stringResource(R.string.confirm_delete_spam_body)
                else stringResource(R.string.confirm_delete_all_body)
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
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
