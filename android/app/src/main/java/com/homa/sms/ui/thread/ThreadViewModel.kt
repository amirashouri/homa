package com.homa.sms.ui.thread

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.RulesRepository
import com.homa.sms.data.ScheduledMessageEntity
import com.homa.sms.data.ThreadEntity
import com.homa.sms.util.SimInfo
import com.homa.sms.util.SimUtils
import com.homa.sms.SmsScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ThreadViewModel(
    application: Application,
    initialThreadId: Long?,
    initialAddress: String?,
) : AndroidViewModel(application) {

    private val app = application
    private val repository = MessageRepository(application)
    private val rules = RulesRepository(application)
    val sims: List<SimInfo> = SimUtils.active(application)
    private val _selectedSubscriptionId = MutableStateFlow(
        SimUtils.defaultSubscriptionId(application) ?: sims.firstOrNull()?.subscriptionId
    )
    val selectedSubscriptionId: StateFlow<Int?> = _selectedSubscriptionId
    private val threadId = MutableStateFlow(initialThreadId ?: 0L)
    private val _recipient = MutableStateFlow(initialAddress.orEmpty())
    private val _searchQuery = MutableStateFlow("")
    private val _firstUnreadTimestamp = MutableStateFlow<Long?>(null)

    val recipient: StateFlow<String> = _recipient
    val searchQuery: StateFlow<String> = _searchQuery
    val firstUnreadTimestamp: StateFlow<Long?> = _firstUnreadTimestamp

    val threadFlags: StateFlow<ThreadEntity?> = _recipient
        .flatMapLatest { address ->
            if (address.isBlank()) flowOf(null) else repository.observeThread(address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val scheduled: StateFlow<List<ScheduledMessageEntity>> = _recipient
        .flatMapLatest { address ->
            if (address.isBlank()) flowOf(emptyList())
            else repository.observeScheduled(address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isSpam: StateFlow<Boolean> = _recipient
        .flatMapLatest { address ->
            if (address.isBlank()) flowOf(false) else repository.observeIsSpam(address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Latest outgoing message that failed, for the retry banner. */
    val failedMessage: StateFlow<MessageEntity?> = _recipient
        .flatMapLatest { address ->
            if (address.isBlank()) flowOf(null) else repository.observeLatestFailed(address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var pendingDeleteJob: Job? = null
    private var pendingDeleteMessages: List<MessageEntity> = emptyList()

    val messages: Flow<PagingData<MessageEntity>> =
        combine(threadId, _recipient, _searchQuery) { id, address, query ->
            Triple(id, address, query)
        }
            .distinctUntilChanged()
            .flatMapLatest { (id, address, query) ->
                Pager(
                    PagingConfig(pageSize = 30, initialLoadSize = 60, enablePlaceholders = false)
                ) {
                    when (threadQuery(id, query)) {
                        ThreadQuery.THREAD_SEARCH ->
                            repository.pagingThreadSearch(id, query)
                        ThreadQuery.ADDRESS_SEARCH ->
                            repository.pagingThreadSearchByAddress(address, query)
                        ThreadQuery.THREAD -> repository.pagingThread(id)
                        ThreadQuery.ADDRESS -> repository.pagingThreadByAddress(address)
                    }
                }.flow
            }
            .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            if (threadId.value <= 0 && _recipient.value.isNotBlank()) {
                val resolved = repository.findThreadId(_recipient.value)
                if (resolved > 0) threadId.value = resolved
            }
            if (_recipient.value.isBlank() && threadId.value > 0) {
                _recipient.value = repository.addressForThread(threadId.value).orEmpty()
            }
            if (_recipient.value.isNotBlank()) {
                // Capture the unread boundary before opening marks everything read.
                _firstUnreadTimestamp.value = repository.firstUnreadTimestamp(_recipient.value)
                repository.markRead(_recipient.value)
            }
        }
    }

    fun send(body: String) {
        val address = _recipient.value
        if (address.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            repository.send(address, body, _selectedSubscriptionId.value)
        }
    }

    fun selectSubscription(subscriptionId: Int) {
        _selectedSubscriptionId.value = subscriptionId
    }

    fun schedule(body: String, atMillis: Long, onScheduled: (Boolean) -> Unit) {
        val address = _recipient.value
        if (address.isBlank() || body.isBlank()) {
            onScheduled(false)
            return
        }
        viewModelScope.launch {
            val id = repository.schedule(
                address = address,
                body = body,
                scheduledAt = atMillis,
                subscriptionId = _selectedSubscriptionId.value,
            )
            if (id > 0) SmsScheduler.schedule(app, id, atMillis)
            onScheduled(id > 0)
        }
    }

    fun cancelScheduled(item: ScheduledMessageEntity) {
        SmsScheduler.cancel(app, item.id)
        viewModelScope.launch { repository.deleteScheduled(item.id) }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun toggleStar(message: MessageEntity) {
        viewModelScope.launch { repository.setStarred(message.id, !message.starred) }
    }

    fun deleteMessage(message: MessageEntity) {
        viewModelScope.launch { repository.deleteMessage(message) }
    }

    /**
     * Waits out the snackbar window before deleting, so Undo only has to cancel
     * the job. A second delete commits the previous batch immediately.
     */
    fun deleteMessagesWithUndo(messages: List<MessageEntity>) {
        if (messages.isEmpty()) return
        pendingDeleteJob?.let { job ->
            job.cancel()
            commitDelete(pendingDeleteMessages)
        }
        pendingDeleteMessages = messages
        pendingDeleteJob = viewModelScope.launch {
            delay(UNDO_WINDOW_MS)
            commitDelete(messages)
            pendingDeleteMessages = emptyList()
            pendingDeleteJob = null
        }
    }

    fun undoDeleteMessages() {
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        pendingDeleteMessages = emptyList()
    }

    private fun commitDelete(messages: List<MessageEntity>) {
        viewModelScope.launch {
            messages.forEach { repository.deleteMessage(it) }
        }
    }

    fun retry(message: MessageEntity) {
        viewModelScope.launch { repository.retryMessage(message) }
    }

    fun markUnread() {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.markUnread(address) }
    }

    fun setArchived(archived: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.setArchived(address, threadId.value, archived) }
    }

    fun toggleMute() {
        setMuted(threadFlags.value?.muted != true)
    }

    fun setMuted(muted: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.setMuted(address, threadId.value, muted) }
    }

    fun setNotificationSound(enabled: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.setNotificationSound(address, enabled) }
    }

    fun setNotificationVibration(enabled: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.setNotificationVibration(address, enabled) }
    }

    fun setNotificationDndOverride(enabled: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch { repository.setNotificationDndOverride(address, enabled) }
    }

    fun toggleBlock() {
        val address = _recipient.value
        if (address.isBlank()) return
        val blocked = threadFlags.value?.blocked == true
        viewModelScope.launch {
            if (blocked) {
                repository.unblockAddress(address)
                removeSenderRule(address, whitelist = false)
            } else {
                repository.blockAddress(address, threadId.value)
                addSenderRule(address, whitelist = false)
            }
        }
    }

    fun moveToSpam(spam: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch {
            repository.setSpamForAddress(address, spam)
            addSenderRule(address, whitelist = !spam)
            removeSenderRule(address, whitelist = spam)
        }
    }

    fun notSpam() {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch {
            repository.unspam(address)
            addSenderRule(address, whitelist = true)
            removeSenderRule(address, whitelist = false)
        }
    }

    fun deleteThread(onDeleted: () -> Unit) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch {
            repository.deleteConversations(listOf(address))
            onDeleted()
        }
    }

    private suspend fun addSenderRule(address: String, whitelist: Boolean) {
        runCatching {
            val current = rules.load()
            val list = if (whitelist) current.whitelistSenders else current.blacklistSenders
            if (list.any { it.pattern == address }) return
            val rule = SenderRule(
                id = UUID.randomUUID().toString(),
                pattern = address,
                matchType = SenderMatchType.EXACT,
            )
            rules.save(
                if (whitelist) current.copy(whitelistSenders = list + rule)
                else current.copy(blacklistSenders = list + rule)
            )
        }
    }

    private suspend fun removeSenderRule(address: String, whitelist: Boolean) {
        runCatching {
            val current = rules.load()
            if (whitelist) {
                current.copy(
                    whitelistSenders = current.whitelistSenders.filterNot { it.pattern == address },
                )
            } else {
                current.copy(
                    blacklistSenders = current.blacklistSenders.filterNot { it.pattern == address },
                )
            }.let(rules::save)
        }
    }

    companion object {
        private const val UNDO_WINDOW_MS = 4_000L
    }
}

/** Which paging source a thread screen must use (7.1.6). */
internal enum class ThreadQuery { THREAD, THREAD_SEARCH, ADDRESS, ADDRESS_SEARCH }

/**
 * `threadId = 0` means the provider write failed, so loading that id would mix
 * unrelated senders into one screen. Fall back to the address-keyed query.
 */
internal fun threadQuery(threadId: Long, query: String): ThreadQuery = when {
    query.isNotBlank() && threadId > 0 -> ThreadQuery.THREAD_SEARCH
    query.isNotBlank() -> ThreadQuery.ADDRESS_SEARCH
    threadId > 0 -> ThreadQuery.THREAD
    else -> ThreadQuery.ADDRESS
}
