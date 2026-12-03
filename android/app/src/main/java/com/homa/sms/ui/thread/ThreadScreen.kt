package com.homa.sms.ui.thread

import android.app.Application
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.homa.sms.R
import com.homa.sms.data.DraftStore
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.ScheduledMessageEntity
import com.homa.sms.ui.DebugLab
import com.homa.sms.ui.common.DayHeader
import com.homa.sms.ui.common.Formatters
import com.homa.sms.ui.common.LoadErrorState
import com.homa.sms.ui.common.MessageComposerField
import com.homa.sms.ui.common.daySectionLabel
import com.homa.sms.ui.common.rememberContactLabel
import com.homa.sms.ui.common.showUndoSnackbar
import com.homa.sms.ui.conversations.BlockSimilarSendersDialog
import com.homa.sms.ui.rules.RuleEditorDialog
import com.homa.sms.util.OtpCode
import com.homa.sms.util.SensitiveClipboard
import com.homa.sms.util.SmsEncoding
import com.homa.sms.util.SmsSegmenter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    threadId: Long? = null,
    address: String? = null,
    initialDraft: String = "",
    onBack: () -> Unit,
    /** Non-null only in debug builds; shows the SMS test lab in the top bar. */
    onOpenTestLab: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val application = context.applicationContext as Application
    val viewModel: ThreadViewModel = viewModel(
        key = "thread-${threadId ?: 0L}-${address.orEmpty()}",
        factory = viewModelFactory {
            initializer {
                ThreadViewModel(
                    application = application,
                    initialThreadId = threadId,
                    initialAddress = address,
                )
            }
        },
    )

    val messages = viewModel.messages.collectAsLazyPagingItems()
    val recipient by viewModel.recipient.collectAsStateWithLifecycle()
    val threadFlags by viewModel.threadFlags.collectAsStateWithLifecycle()
    val isSpam by viewModel.isSpam.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val firstUnreadTimestamp by viewModel.firstUnreadTimestamp.collectAsStateWithLifecycle()
    val scheduled by viewModel.scheduled.collectAsStateWithLifecycle()
    val selectedSubscriptionId by viewModel.selectedSubscriptionId.collectAsStateWithLifecycle()
    val failedMessage by viewModel.failedMessage.collectAsStateWithLifecycle()
    val spamExplanation by viewModel.spamExplanation.collectAsStateWithLifecycle()
    val messageExplanation by viewModel.messageExplanation.collectAsStateWithLifecycle()
    val spamRuleEditor by viewModel.spamRuleEditor.collectAsStateWithLifecycle()
    val similarSenderOffer by viewModel.similarSenderOffer.collectAsStateWithLifecycle()
    val enteringMessageId by viewModel.enteringMessageId.collectAsStateWithLifecycle()
    val sims by viewModel.sims.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val composerFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // The sent row is inserted below the current viewport while the list stays
    // anchored to the previous newest message, which leaves the new bubble behind
    // the keyboard. Follow the row once paging publishes it, so the entrance
    // animation plays where it can be seen.
    LaunchedEffect(enteringMessageId) {
        val sentId = enteringMessageId ?: return@LaunchedEffect
        snapshotFlow { messages.itemSnapshotList.getOrNull(0)?.id }
            .first { it == sentId }
        listState.scrollToItem(0)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.undo)
    val messageDeletedLabel = stringResource(R.string.message_deleted)
    val movedSpamLabel = stringResource(R.string.conversation_moved_spam)
    val movedInboxLabel = stringResource(R.string.conversation_moved_inbox)
    val spamRuleSavedLabel = stringResource(R.string.spam_rule_saved)
    val spamRuleDeletedLabel = stringResource(R.string.spam_rule_deleted)
    val codeCopiedLabel = stringResource(R.string.code_copied)

    // Owned by the composer: the screen only reads it inside callbacks and
    // effects, so a keystroke does not invalidate the message list.
    val draftState = rememberTextFieldState()
    var draftInitialized by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var matchIndex by remember { mutableIntStateOf(0) }
    val selection = remember { mutableStateMapOf<Long, MessageEntity>() }
    var actionMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var detailsMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var dismissedFailureId by remember { mutableLongStateOf(-1L) }
    var menuOpen by remember { mutableStateOf(false) }
    var peopleOpen by remember { mutableStateOf(false) }
    var confirmDeleteThread by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var emojiOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var scheduledOpen by remember { mutableStateOf(false) }
    var notificationSettingsOpen by remember { mutableStateOf(false) }
    var simMenuOpen by remember { mutableStateOf(false) }

    val recipientLabel = rememberContactLabel(recipient)
    val selectionMode = selection.isNotEmpty()
    val muted = threadFlags?.muted == true
    val blocked = threadFlags?.blocked == true

    // Read state follows the screen itself: while this thread is resumed an
    // arriving message is marked read and its notification is dropped, and
    // coming back to a thread that received messages in the background marks
    // them read. Both keep the conversation row dot and the notification in
    // sync with what the user is actually looking at.
    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { viewModel.onScreenPaused() }
    }

    LaunchedEffect(searchQuery) {
        matchIndex = 0
    }

    // The details dialog asks the core why this message ended up where it did;
    // the answer is only kept while the dialog is open.
    LaunchedEffect(detailsMessage?.id) {
        val message = detailsMessage
        if (message == null) viewModel.clearMessageExplanation()
        else viewModel.explainMessage(message)
    }

    LaunchedEffect(recipient) {
        if (!draftInitialized && recipient.isNotBlank()) {
            draftState.setTextAndPlaceCursorAtEnd(
                initialDraft.ifBlank { DraftStore.load(context, recipient) }
            )
            draftInitialized = true
        }
    }

    // Debounce draft writes by cancelling the previous delay; reading the text
    // happens inside the coroutine, not in composition.
    LaunchedEffect(draftInitialized, recipient) {
        if (!draftInitialized || recipient.isBlank()) return@LaunchedEffect
        snapshotFlow { draftState.text.toString() }.collectLatest { text ->
            delay(400)
            DraftStore.save(context, recipient, text)
        }
    }

    DisposableEffect(recipient) {
        val address = recipient
        onDispose {
            if (draftInitialized && address.isNotBlank()) {
                DraftStore.save(context, address, draftState.text.toString())
            }
        }
    }

    fun closeSearch() {
        searchActive = false
        viewModel.clearSearch()
    }

    fun leave() {
        if (recipient.isNotBlank()) {
            DraftStore.save(context, recipient, draftState.text.toString())
        }
        onBack()
    }

    fun sendDraft() {
        val text = draftState.text.toString().trim()
        if (text.isEmpty() || recipient.isBlank()) return
        viewModel.send(text)
        draftState.setTextAndPlaceCursorAtEnd("")
        DraftStore.clear(context, recipient)
    }

    fun openSchedulePicker(body: String = draftState.text.toString()) {
        val text = body.trim()
        if (text.isEmpty() || recipient.isBlank()) return
        val now = Calendar.getInstance()
        val dateDialog = DatePickerDialog(
            context,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val at = (chosen.clone() as Calendar).apply {
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                        if (at <= System.currentTimeMillis()) {
                            Toast.makeText(context, R.string.schedule_in_future, Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.schedule(text, at) { scheduledOk ->
                                if (scheduledOk) {
                                    if (draftState.text.toString() == body) {
                                        draftState.setTextAndPlaceCursorAtEnd("")
                                        DraftStore.clear(context, recipient)
                                    }
                                    Toast.makeText(context, R.string.message_scheduled, Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, R.string.schedule_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    now.get(Calendar.HOUR_OF_DAY),
                    now.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH),
        )
        dateDialog.datePicker.minDate = System.currentTimeMillis()
        dateDialog.show()
    }

    BackHandler(enabled = selectionMode) { selection.clear() }
    BackHandler(enabled = searchActive && !selectionMode) { closeSearch() }
    // Composed last, so it wins while the emoji grid is open.
    BackHandler(enabled = emojiOpen) { emojiOpen = false }

    // Selection hides the composer, grid and all; closing the grid here keeps it
    // from popping back up when the selection is cleared.
    LaunchedEffect(selectionMode) {
        if (selectionMode) emojiOpen = false
    }

    fun goToMatch(delta: Int) {
        val count = messages.itemCount
        if (count == 0) return
        matchIndex = ((matchIndex + delta) % count + count) % count
        scope.launch { listState.animateScrollToItem(matchIndex) }
    }

    fun toggleSelection(message: MessageEntity) {
        if (selection.containsKey(message.id)) selection.remove(message.id)
        else selection[message.id] = message
    }

    fun call() {
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(recipient)}")))
        } catch (_: ActivityNotFoundException) {
            // No dialer installed.
        }
    }

    fun editContact() {
        try {
            context.startActivity(
                Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                    type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
                    putExtra(ContactsContract.Intents.Insert.PHONE, recipient)
                }
            )
        } catch (_: ActivityNotFoundException) {
            // No contacts app installed.
        }
    }

    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            val result = snackbarHostState.showUndoSnackbar(message, undoLabel)
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun deleteMessagesWithUndo(messages: List<MessageEntity>) {
        if (messages.isEmpty()) return
        viewModel.deleteMessagesWithUndo(messages)
        val label = if (messages.size == 1) {
            messageDeletedLabel
        } else {
            resources.getString(R.string.messages_deleted, messages.size)
        }
        showUndo(label) { viewModel.undoDeleteMessages() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            when {
                selectionMode -> TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { selection.clear() }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.cancel),
                            )
                        }
                    },
                    title = { Text(stringResource(R.string.selected_count, selection.size)) },
                    actions = {
                        IconButton(onClick = {
                            SensitiveClipboard.copy(
                                context,
                                selection.values.sortedBy { it.timestamp }
                                    .joinToString("\n") { it.body },
                            )
                            selection.clear()
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.copy))
                        }
                        IconButton(onClick = {
                            shareText(
                                context,
                                selection.values.sortedBy { it.timestamp }
                                    .joinToString("\n\n") { it.body },
                            )
                            selection.clear()
                        }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.forward))
                        }
                        IconButton(onClick = { confirmDeleteSelected = true }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    },
                )
                searchActive -> ThreadSearchBar(
                    query = searchQuery,
                    onQueryChange = viewModel::setSearchQuery,
                    matchIndex = matchIndex,
                    matchCount = messages.itemCount,
                    onPrevious = { goToMatch(-1) },
                    onNext = { goToMatch(1) },
                    onClose = { closeSearch() },
                )
                else -> TopAppBar(
                    title = {
                        Column {
                            Text(recipientLabel)
                            if (muted || blocked) {
                                Text(
                                    if (blocked) stringResource(R.string.blocked)
                                    else stringResource(R.string.muted),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { leave() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    },
                    actions = {
                        onOpenTestLab?.let { openLab ->
                            IconButton(onClick = openLab) {
                                Icon(Icons.Default.Science, contentDescription = DebugLab.LABEL)
                            }
                        }
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.more_options),
                                )
                            }
                            ThreadOverflowMenu(
                                expanded = menuOpen,
                                muted = muted,
                                blocked = blocked,
                                isSpam = isSpam,
                                scheduledCount = scheduled.size,
                                onDismiss = { menuOpen = false },
                                onCall = { menuOpen = false; call() },
                                onContact = { menuOpen = false; editContact() },
                                onPeople = { menuOpen = false; peopleOpen = true },
                                onScheduled = { menuOpen = false; scheduledOpen = true },
                                onNotificationSettings = {
                                    menuOpen = false
                                    notificationSettingsOpen = true
                                },
                                onToggleMute = { menuOpen = false; viewModel.toggleMute() },
                                onToggleBlock = { menuOpen = false; viewModel.toggleBlock() },
                                onArchive = {
                                    menuOpen = false
                                    viewModel.setArchived(true)
                                    onBack()
                                },
                                onMarkUnread = {
                                    menuOpen = false
                                    viewModel.markUnread()
                                    onBack()
                                },
                                onToggleSpam = {
                                    menuOpen = false
                                    if (isSpam) {
                                        viewModel.notSpam()
                                        showUndo(movedInboxLabel) { viewModel.moveToSpam(true) }
                                    } else {
                                        viewModel.moveToSpam(true)
                                        showUndo(movedSpamLabel) { viewModel.notSpam() }
                                    }
                                },
                                onDelete = { menuOpen = false; confirmDeleteThread = true },
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (isSpam && !selectionMode) {
                SpamExplanationCard(
                    state = spamExplanation,
                    onEditRule = viewModel::requestEditSpamRule,
                    onDeleteRule = {
                        viewModel.deleteSpamRule {
                            scope.launch {
                                snackbarHostState.showSnackbar(spamRuleDeletedLabel)
                            }
                        }
                    },
                    onNotSpam = {
                        viewModel.notSpam()
                        showUndo(movedInboxLabel) { viewModel.moveToSpam(true) }
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    reverseLayout = true,
                ) {
                    items(
                        count = messages.itemCount,
                        key = { index ->
                            messages.peek(index)?.id ?: (-index - 1).toLong()
                        },
                        contentType = { "message" },
                    ) { index ->
                        val message = messages[index]
                        if (message != null) {
                            val newer = if (index > 0) messages.peek(index - 1) else null
                            val older = if (index + 1 < messages.itemCount) {
                                messages.peek(index + 1)
                            } else {
                                null
                            }
                            val startsDay = older == null ||
                                !Formatters.isSameDay(older.timestamp, message.timestamp)
                            val showTimestamp = newer == null ||
                                message.timestamp - newer.timestamp >= 5 * 60_000L

                            Column {
                                if (startsDay) {
                                    DayHeader(daySectionLabel(message.timestamp))
                                }
                                if (firstUnreadTimestamp != null &&
                                    message.timestamp == firstUnreadTimestamp
                                ) {
                                    UnreadDivider()
                                }
                                SentBubbleEntrance(
                                    animate = message.id == enteringMessageId,
                                    onFinished = {
                                        viewModel.clearEnteringMessage(message.id)
                                    },
                                ) {
                                    MessageBubble(
                                        message = message,
                                        showTimestamp = showTimestamp,
                                        highlightedQuery = searchQuery,
                                        selected = selection.containsKey(message.id),
                                        simLabel = if (sims.size > 1) {
                                            message.subscriptionId?.let { id ->
                                                sims.firstOrNull {
                                                    it.subscriptionId == id
                                                }?.label
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            if (selectionMode) toggleSelection(message)
                                        },
                                        onLongClick = {
                                            if (selectionMode) toggleSelection(message)
                                            else actionMessage = message
                                        },
                                        onStatusClick = { detailsMessage = message },
                                    )
                                }
                            }
                        }
                    }
                    if (messages.loadState.append is LoadState.Error) {
                        item {
                            TextButton(
                                onClick = messages::retry,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.load_again))
                            }
                        }
                    }
                }

                if (messages.itemCount == 0) {
                    when {
                        messages.loadState.refresh is LoadState.Loading -> {
                            CircularProgressIndicator(Modifier.align(Alignment.Center))
                        }

                        messages.loadState.refresh is LoadState.Error -> {
                            LoadErrorState(
                                onRetry = messages::retry,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        searchQuery.isNotBlank() -> {
                            Text(
                                stringResource(R.string.no_messages_found),
                                modifier = Modifier.align(Alignment.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        else -> {
                            Text(
                                stringResource(R.string.empty_thread),
                                modifier = Modifier.align(Alignment.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                JumpToLatestButton(
                    listState = listState,
                    visible = !selectionMode,
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }

            if (!selectionMode) {
                val failed = failedMessage
                if (failed != null && failed.id != dismissedFailureId) {
                    SendFailureBanner(
                        onRetry = {
                            dismissedFailureId = failed.id
                            viewModel.retry(failed)
                        },
                        onDismiss = { dismissedFailureId = failed.id },
                    )
                }
                // Composer and emoji grid share the bottom slot the keyboard
                // uses, as in the Android Messages app: the draft sits above
                // the grid, and the grid takes the keyboard's place when open.
                // Padding by max(nav bar, IME) keeps the stack clear of the
                // system bars without counting the IME twice.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.navigationBars
                                .only(WindowInsetsSides.Bottom)
                                .union(WindowInsets.ime),
                        ),
                ) {
                    MessageComposerField(
                        state = draftState,
                        onSend = { sendDraft() },
                        sendEnabled = recipient.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        onFocusChange = { focused ->
                            // Tapping the field while the grid is open asks for the
                            // keyboard, so the grid has to make room for it.
                            if (focused) emojiOpen = false
                        },
                        leadingContent = {
                            IconButton(onClick = {
                                if (emojiOpen) {
                                    emojiOpen = false
                                    // Back to typing: hand the space to the
                                    // keyboard.
                                    composerFocus.requestFocus()
                                } else {
                                    emojiOpen = true
                                    keyboard?.hide()
                                    focusManager.clearFocus()
                                }
                            }) {
                                Icon(
                                    imageVector = if (emojiOpen) {
                                        Icons.Default.Keyboard
                                    } else {
                                        Icons.Default.EmojiEmotions
                                    },
                                    contentDescription = stringResource(
                                        if (emojiOpen) {
                                            R.string.show_keyboard
                                        } else {
                                            R.string.emoji_picker
                                        },
                                    ),
                                )
                            }
                        },
                        placeholder = stringResource(R.string.type_message),
                        maxLines = 4,
                        focusRequester = composerFocus,
                        trailingContent = {
                            val draftText = draftState.text.toString()
                            if (draftText.isNotBlank()) {
                                val analysis = SmsSegmenter.analyze(draftText)
                                if (analysis.segments > 0) {
                                    val counterText = "${analysis.remaining}/${analysis.segments}" +
                                        if (analysis.encoding == SmsEncoding.UCS2) " · UCS-2" else ""
                                    TextButton(
                                        onClick = { infoOpen = true },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    ) {
                                        Text(
                                            counterText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { openSchedulePicker() },
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = stringResource(R.string.schedule_message),
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (sims.size > 1) {
                                Box {
                                    TextButton(
                                        onClick = { simMenuOpen = true },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    ) {
                                        val label = sims.firstOrNull {
                                            it.subscriptionId == selectedSubscriptionId
                                        }?.label ?: stringResource(R.string.sim_slot)
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = simMenuOpen,
                                        onDismissRequest = { simMenuOpen = false },
                                    ) {
                                        sims.forEach { sim ->
                                            DropdownMenuItem(
                                                text = { Text(sim.label) },
                                                onClick = {
                                                    viewModel.selectSubscription(sim.subscriptionId)
                                                    simMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                    // Takes the keyboard's place below the composer, so the
                    // draft being edited stays visible above the grid.
                    if (emojiOpen) {
                        EmojiPickerPanel(
                            onEmoji = { emoji ->
                                draftState.setTextAndPlaceCursorAtEnd(
                                    draftState.text.toString() + emoji,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    actionMessage?.let { message ->
        val otpCode = remember(message.id) { OtpCode.from(message.body) }
        MessageActionsSheet(
            message = message,
            onDismiss = { actionMessage = null },
            otpCode = otpCode,
            onCopyCode = {
                otpCode?.let { SensitiveClipboard.copy(context, it, label = "code") }
                actionMessage = null
                scope.launch { snackbarHostState.showSnackbar(codeCopiedLabel) }
            },
            onCopy = {
                SensitiveClipboard.copy(context, message.body)
                actionMessage = null
            },
            onForward = {
                shareText(context, message.body)
                actionMessage = null
            },
            onShare = {
                shareText(context, message.body)
                actionMessage = null
            },
            onToggleStar = {
                viewModel.toggleStar(message)
                actionMessage = null
            },
            onSelect = {
                selection[message.id] = message
                actionMessage = null
            },
            onBlock = {
                viewModel.blockSender()
                actionMessage = null
            },
            onDetails = {
                detailsMessage = message
                actionMessage = null
            },
            onDelete = {
                deleteMessagesWithUndo(listOf(message))
                actionMessage = null
            },
        )
    }

    detailsMessage?.let { message ->
        MessageDetailsDialog(
            message = message,
            explanation = messageExplanation,
            onDismiss = { detailsMessage = null },
            onRetry = {
                viewModel.retry(message)
                detailsMessage = null
            },
        )
    }

    spamRuleEditor?.let { request ->
        RuleEditorDialog(
            target = request.target,
            existing = request.existing,
            initial = request.item,
            onDismiss = viewModel::dismissSpamRuleEditor,
            onConfirm = { pattern, matchType ->
                viewModel.saveSpamRule(pattern, matchType) {
                    scope.launch { snackbarHostState.showSnackbar(spamRuleSavedLabel) }
                }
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

    if (peopleOpen) {
        PeopleOptionsSheet(
            address = recipient,
            label = recipientLabel,
            muted = muted,
            blocked = blocked,
            onDismiss = { peopleOpen = false },
            onCall = { peopleOpen = false; call() },
            onContact = { peopleOpen = false; editContact() },
            onMessage = {
                peopleOpen = false
                scope.launch {
                    delay(300)
                    composerFocus.requestFocus()
                }
            },
            onToggleMute = { peopleOpen = false; viewModel.toggleMute() },
            onToggleBlock = { peopleOpen = false; viewModel.toggleBlock() },
        )
    }

    if (confirmDeleteThread) {
        AlertDialog(
            onDismissRequest = { confirmDeleteThread = false },
            title = { Text(stringResource(R.string.confirm_delete_thread_title)) },
            text = { Text(stringResource(R.string.confirm_delete_thread_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteThread = false
                    viewModel.deleteThread(onBack)
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteThread = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text(stringResource(R.string.confirm_delete_messages_title)) },
            text = { Text(stringResource(R.string.confirm_delete_messages_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteMessagesWithUndo(selection.values.toList())
                    selection.clear()
                    confirmDeleteSelected = false
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (infoOpen) {
        val analysis = SmsSegmenter.analyze(draftState.text.toString())
        MessageInfoDialog(analysis = analysis, onDismiss = { infoOpen = false })
    }

    if (notificationSettingsOpen) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val dndAllowed = notificationManager?.isNotificationPolicyAccessGranted == true
        NotificationSettingsSheet(
            muted = muted,
            sound = threadFlags?.notificationSound ?: true,
            vibration = threadFlags?.notificationVibration ?: true,
            dndOverride = threadFlags?.notificationDndOverride ?: false,
            dndAllowed = dndAllowed,
            onDismiss = { notificationSettingsOpen = false },
            onMuteChanged = viewModel::setMuted,
            onSoundChanged = viewModel::setNotificationSound,
            onVibrationChanged = viewModel::setNotificationVibration,
            onDndChanged = viewModel::setNotificationDndOverride,
            onOpenDndSettings = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
            },
        )
    }

    if (scheduledOpen) {
        ScheduledMessagesSheet(
            items = scheduled,
            onDismiss = { scheduledOpen = false },
            onCancel = viewModel::cancelScheduled,
            onEdit = { item: ScheduledMessageEntity ->
                viewModel.cancelScheduled(item)
                scheduledOpen = false
                draftState.setTextAndPlaceCursorAtEnd(item.body)
                draftInitialized = true
                DraftStore.save(context, recipient, item.body)
                scope.launch {
                    delay(300)
                    openSchedulePicker(item.body)
                }
            },
        )
    }
}

@Composable
private fun SendFailureBanner(
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.send_failed_banner),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.send_failed_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.retry))
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.dismiss),
                )
            }
        }
    }
}

@Composable
private fun JumpToLatestButton(
    listState: LazyListState,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read this in a small scope: the first scroll flips the state, and reading
    // it in ThreadScreen would recompose the list and composer for one frame.
    val show by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    if (visible && show) {
        SmallFloatingActionButton(onClick = onClick, modifier = modifier) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.jump_to_latest),
            )
        }
    }
}

@Composable
private fun UnreadDivider() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f))
        Text(
            stringResource(R.string.unread_messages),
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(Modifier.weight(1f))
    }
}

private fun shareText(context: Context, text: String) {
    if (text.isBlank()) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        // No app can handle text sharing.
    }
}
