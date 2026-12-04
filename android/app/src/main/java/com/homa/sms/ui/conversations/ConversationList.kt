package com.homa.sms.ui.conversations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.homa.sms.R
import com.homa.sms.ui.common.DayHeader
import com.homa.sms.ui.common.Formatters
import com.homa.sms.ui.common.LoadErrorState
import com.homa.sms.ui.common.daySectionLabel
import com.homa.sms.ui.common.rememberListNow
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ConversationList(
    conversations: LazyPagingItems<Conversation>,
    selected: Map<String, Conversation>,
    isSpamTab: Boolean,
    searching: Boolean,
    onToggleSelection: (Conversation) -> Unit,
    onOpen: (Conversation) -> Unit,
    onArchive: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    onNotSpam: (Conversation) -> Unit,
    onMarkAsSpam: (Conversation) -> Unit,
    onBlock: (Conversation) -> Unit,
    onMarkRead: (Conversation) -> Unit,
    onMarkUnread: (Conversation) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onToggleMute: (Conversation) -> Unit,
    onGoToInbox: () -> Unit,
    onClearSearch: () -> Unit,
    compact: Boolean = false,
    header: (@Composable () -> Unit)? = null,
) {
    val selectionMode = selected.isNotEmpty()
    val context = LocalContext.current
    // Warm contact names/photos page by page on IO, so fast scrolling lands on
    // cached rows instead of queueing a lookup per newly composed row.
    var prefetchedCount by remember(conversations) { mutableIntStateOf(0) }
    LaunchedEffect(conversations, conversations.itemCount) {
        val count = conversations.itemCount
        if (count <= prefetchedCount) return@LaunchedEffect
        val snapshot = conversations.itemSnapshotList
        val senders = (prefetchedCount until count)
            .mapNotNull { index -> snapshot.getOrNull(index)?.address }
            .distinct()
        prefetchedCount = count
        if (senders.isNotEmpty()) {
            withContext(Dispatchers.IO) { ContactUtils.prefetch(context, senders) }
        }
    }

    when {
        conversations.itemCount == 0 && conversations.loadState.refresh is LoadState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        conversations.itemCount == 0 && conversations.loadState.refresh is LoadState.Error -> {
            LoadErrorState(onRetry = conversations::retry)
        }

        conversations.itemCount == 0 && searching -> {
            NoSearchResults(onClearSearch)
        }

        conversations.itemCount == 0 -> {
            EmptyConversations(isSpamTab = isSpamTab, onGoToInbox = onGoToInbox)
        }

        else -> {
            val listState = rememberLazyListState()
            val now = rememberListNow()
            val firstUnreadAddress = remember(conversations.itemSnapshotList) {
                conversations.itemSnapshotList.items.firstOrNull { it.unread }?.address
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (header != null) {
                    item(key = "conversation-list-header", contentType = "header") {
                        header()
                    }
                }
                items(
                    count = conversations.itemCount,
                    key = { index -> conversations.peek(index)?.address ?: "placeholder-$index" },
                    contentType = { "conversation" },
                ) { index ->
                    val conversation = conversations[index]
                    if (conversation != null) {
                        val previous = if (index > 0) conversations.peek(index - 1) else null
                        val startsDay = previous == null ||
                            !Formatters.isSameDay(previous.timestamp, conversation.timestamp)

                        if (startsDay) {
                            DayHeader(daySectionLabel(conversation.timestamp, now))
                        }
                        if (conversation.address == firstUnreadAddress) {
                            UnreadHeader()
                        }
                        ConversationRowItem(
                                conversation = conversation,
                                selected = selected.containsKey(conversation.address),
                                selectionMode = selectionMode,
                                onClick = {
                                    if (selectionMode) {
                                        onToggleSelection(conversation)
                                    } else {
                                        onOpen(conversation)
                                    }
                                },
                                onLongClick = { onToggleSelection(conversation) },
                                onArchive = { onArchive(conversation) },
                                onDelete = { onDelete(conversation) },
                                // A mixed search result holds both kinds of
                                // conversation, so the spam actions follow the
                                // row rather than the tab.
                                onNotSpam = if (isSpamTab || conversation.isSpam) {
                                    { onNotSpam(conversation) }
                                } else {
                                    null
                                },
                                onMarkAsSpam = if (!isSpamTab && !conversation.isSpam) {
                                    { onMarkAsSpam(conversation) }
                                } else {
                                    null
                                },
                                onBlock = if (isSpamTab) {
                                    { onBlock(conversation) }
                                } else {
                                    null
                                },
                                onMarkRead = { onMarkRead(conversation) },
                                onMarkUnread = { onMarkUnread(conversation) },
                                onTogglePin = { onTogglePin(conversation) },
                                onToggleMute = { onToggleMute(conversation) },
                                compact = compact,
                                // A spam row can only reach this list through a
                                // search with "Include spam"; mark it so the
                                // result does not look like an inbox message.
                                spamLabel = searching && !isSpamTab && conversation.isSpam,
                                now = now,
                            )
                    }
                }
                if (conversations.loadState.append is LoadState.Error) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(onClick = conversations::retry) {
                                Text(stringResource(R.string.load_again))
                            }
                        }
                    }
                }
            }
        }
    }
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
        verticalArrangement = Arrangement.Center,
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
private fun NoSearchResults(onClear: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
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
