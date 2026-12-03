package com.homa.sms.ui.thread

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.homa.sms.data.ActiveThread
import com.homa.sms.data.ConfigPaths
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RulesRepository
import com.homa.sms.data.ScheduledMessageEntity
import com.homa.sms.data.SimilarSenderOffer
import com.homa.sms.data.ThreadEntity
import com.homa.sms.data.similarSenderOffer
import com.homa.sms.ui.rules.EditableRule
import com.homa.sms.ui.rules.deleteRule
import com.homa.sms.ui.rules.findRule
import com.homa.sms.ui.rules.updateRule
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.SenderAddress
import com.homa.sms.util.SimInfo
import com.homa.sms.util.SimUtils
import com.homa.sms.SmsScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import uniffi.homa_core.explainSms
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ThreadViewModel(
    application: Application,
    initialThreadId: Long?,
    initialAddress: String?,
) : AndroidViewModel(application) {

    private val app = application
    private val repository = MessageRepository(application)
    private val rules = RulesRepository(application)

    // TelephonyManager binds to the phone process; asking it in the constructor
    // stalls the frame that pushes this screen. The selector simply hides until
    // the lookup lands (list empty), and sending falls back to the default SIM.
    private val _sims = MutableStateFlow<List<SimInfo>>(emptyList())
    val sims: StateFlow<List<SimInfo>> = _sims

    private val _selectedSubscriptionId = MutableStateFlow<Int?>(null)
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

    /** Why the newest received message sits in Spam, if the rules can say. */
    private val _spamExplanation = MutableStateFlow<SpamExplanationState?>(null)
    val spamExplanation: StateFlow<SpamExplanationState?> = _spamExplanation

    /**
     * Why the core allowed or blocked the message whose details are open.
     * Only incoming messages are filtered, so an outgoing message has none.
     */
    private val _messageExplanation = MutableStateFlow<MessageExplanation?>(null)
    val messageExplanation: StateFlow<MessageExplanation?> = _messageExplanation
    private var messageExplanationJob: Job? = null

    /** A rule opened from the explanation card, shown through [RuleEditorDialog]. */
    private val _spamRuleEditor = MutableStateFlow<EditableRule?>(null)
    val spamRuleEditor: StateFlow<EditableRule?> = _spamRuleEditor

    /**
     * Id of the bubble that came from the composer and is still animating in.
     * Set as soon as the row is inserted, so the message list can grow it into
     * place instead of popping it in while the radio is still sending.
     */
    private val _enteringMessageId = MutableStateFlow<Long?>(null)
    val enteringMessageId: StateFlow<Long?> = _enteringMessageId
    private var spamExplanationJob: Job? = null

    /**
     * Set after an exact block of a rotating shortcode; the screen offers to
     * block every sender that shares its prefix.
     */
    private val _similarSenderOffer = MutableStateFlow<SimilarSenderOffer?>(null)
    val similarSenderOffer: StateFlow<SimilarSenderOffer?> = _similarSenderOffer

    /** Latest outgoing message that failed, for the retry banner. */
    val failedMessage: StateFlow<MessageEntity?> = _recipient
        .flatMapLatest { address ->
            if (address.isBlank()) flowOf(null) else repository.observeLatestFailed(address)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var pendingDeleteJob: Job? = null
    private var pendingDeleteMessages: List<MessageEntity> = emptyList()

    /**
     * Whether this conversation is on screen. Only a resumed screen counts: a
     * message that arrives while the app is in the background must still notify.
     */
    private val screenResumed = MutableStateFlow(false)

    /** Completed once the address and the unread boundary are resolved. */
    private val prepared = CompletableDeferred<Unit>()

    val messages: Flow<PagingData<MessageEntity>> =
        combine(threadId, _recipient, _searchQuery) { id, address, query ->
            Triple(id, address, query)
        }
            .distinctUntilChanged()
            // In-thread search scans the whole conversation body per character;
            // defer it until typing pauses. Normal navigation stays immediate.
            .debounce { (_, _, query) ->
                if (query.isBlank()) 0L else SEARCH_DEBOUNCE_MS
            }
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
        viewModelScope.launch(Dispatchers.IO) {
            val sims = SimUtils.active(app)
            _sims.value = sims
            // Do not clobber a SIM the user already picked.
            _selectedSubscriptionId.compareAndSet(
                null,
                SimUtils.defaultSubscriptionId(app) ?: sims.firstOrNull()?.subscriptionId,
            )
        }
        viewModelScope.launch {
            try {
                if (threadId.value <= 0 && _recipient.value.isNotBlank()) {
                    val resolved = repository.findThreadId(_recipient.value)
                    if (resolved > 0) threadId.value = resolved
                }
                if (_recipient.value.isBlank() && threadId.value > 0) {
                    _recipient.value = repository.addressForThread(threadId.value).orEmpty()
                }
                // A provider thread id can reach this screen before Room has
                // linked the conversation's first message, which would render
                // an empty thread even though the address has messages. Fall
                // back to the address-keyed query, exactly like threadId 0.
                if (threadId.value > 0 && _recipient.value.isNotBlank() &&
                    !repository.hasMessagesForThread(threadId.value)
                ) {
                    threadId.value = 0L
                }
                if (_recipient.value.isNotBlank()) {
                    // Capture the unread boundary before the screen marks
                    // everything read.
                    _firstUnreadTimestamp.value =
                        repository.firstUnreadTimestamp(_recipient.value)
                }
            } finally {
                // Even a failed lookup must release the read-state collector, or
                // opening this thread would never mark anything read again.
                prepared.complete(Unit)
            }
        }
        // Read state follows the screen, not the ViewModel's lifetime: a message
        // can arrive while the thread is open (it must not notify) and the user
        // can come back to a thread that received messages in the background.
        viewModelScope.launch {
            prepared.await()
            combine(screenResumed, _recipient) { resumed, address -> resumed to address }
                .distinctUntilChanged()
                .collect { (resumed, address) ->
                    if (!resumed || address.isBlank()) {
                        ActiveThread.leave(address)
                    } else {
                        ActiveThread.enter(address)
                        repository.markRead(address)
                    }
                }
        }
        viewModelScope.launch {
            isSpam.collect { spam ->
                if (spam) {
                    refreshSpamExplanation()
                } else {
                    spamExplanationJob?.cancel()
                    _spamExplanation.value = null
                    _spamRuleEditor.value = null
                }
            }
        }
    }

    fun send(body: String) {
        val address = _recipient.value
        if (address.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            repository.send(address, body, _selectedSubscriptionId.value) { id ->
                _enteringMessageId.value = id
            }
        }
    }

    /** Stops the entrance animation once the new bubble has settled. */
    fun clearEnteringMessage(id: Long) {
        if (_enteringMessageId.value == id) _enteringMessageId.value = null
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

    /** The thread is on screen: a new message here is read, not a notification. */
    fun onScreenResumed() {
        screenResumed.value = true
    }

    fun onScreenPaused() {
        // Clear synchronously as well as through the flow: the collector below
        // is cancelled with the ViewModel, and a cancellation that wins this
        // race would leave the address registered after the screen is gone.
        // A stale entry would silently mark messages read, and never notify,
        // long after the user left the conversation.
        screenResumed.value = false
        ActiveThread.leave(_recipient.value)
    }

    override fun onCleared() {
        ActiveThread.leave(_recipient.value)
        super.onCleared()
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
                // A "block similar" prefix rule can still match this sender.
                // An exact whitelist rule keeps the unblock effective without
                // silently removing the broader rule for every other sender.
                addSenderRule(address, whitelist = true)
                _similarSenderOffer.value = null
            } else {
                repository.blockAddress(address, threadId.value)
                addSenderRule(address, whitelist = false)
                _similarSenderOffer.value = similarSenderOfferFor(address)
            }
        }
    }

    /** Blocks the sender without toggling, for the per-message actions sheet. */
    fun blockSender() {
        if (threadFlags.value?.blocked == true) return
        toggleBlock()
    }

    /**
     * Applies the pending prefix offer: blocks every matching conversation and
     * writes one `StartsWith` blacklist rule. Whitelist content rules still win,
     * so OTP and bank messages from those senders stay allowed.
     */
    fun blockSimilarSenders() {
        val offer = _similarSenderOffer.value ?: return
        _similarSenderOffer.value = null
        viewModelScope.launch {
            runCatching {
                repository.addressesWithPrefix(offer.prefix).forEach { match ->
                    repository.blockAddress(match.address, match.threadId)
                }
                addSenderRule(
                    offer.prefix,
                    whitelist = false,
                    matchType = SenderMatchType.STARTS_WITH,
                )
            }
        }
    }

    fun dismissSimilarSenderOffer() {
        _similarSenderOffer.value = null
    }

    fun moveToSpam(spam: Boolean) {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch {
            repository.setSpamForAddress(address, spam)
            addSenderRule(address, whitelist = !spam)
            removeSenderRule(address, whitelist = spam)
            if (!spam) _similarSenderOffer.value = null
        }
    }

    fun notSpam() {
        val address = _recipient.value
        if (address.isBlank()) return
        viewModelScope.launch {
            repository.unspam(address)
            addSenderRule(address, whitelist = true)
            removeSenderRule(address, whitelist = false)
            _similarSenderOffer.value = null
        }
    }

    /**
     * Recomputes the explanation for the newest received message.
     *
     * Contacts are checked first because the engine intentionally never sees
     * them; showing a rule for a contact would imply the rule blocked a message
     * the app always allows.
     */
    private fun refreshSpamExplanation() {
        spamExplanationJob?.cancel()
        val address = _recipient.value
        if (address.isBlank()) {
            _spamExplanation.value = null
            return
        }
        spamExplanationJob = viewModelScope.launch {
            val state = withContext(Dispatchers.IO) {
                val savedContact = runCatching {
                    ContactUtils.isSavedContact(app, address)
                }.getOrDefault(false)
                if (savedContact) {
                    SpamExplanationState(explanation = null, savedContact = true)
                } else {
                    val latest = repository.latestIncoming(address)
                    val explanation = latest?.let { message ->
                        runCatching {
                            explainSms(
                                ConfigPaths.configPath(app),
                                message.address,
                                message.body,
                            )
                        }.getOrNull()
                    }
                    SpamExplanationState(explanation = explanation)
                }
            }
            // The user may have opened another conversation while this ran.
            if (_recipient.value == address) _spamExplanation.value = state
        }
    }

    /**
     * Explains the verdict for one message, off the main thread: the core reads
     * the rules file, and a saved contact is allowed before it ever runs, so
     * that case is reported instead of a misleading fallback.
     */
    fun explainMessage(message: MessageEntity) {
        messageExplanationJob?.cancel()
        if (!message.incoming) {
            _messageExplanation.value = null
            return
        }
        messageExplanationJob = viewModelScope.launch {
            val state = withContext(Dispatchers.IO) {
                val savedContact = runCatching {
                    ContactUtils.isSavedContact(app, message.address)
                }.getOrDefault(false)
                val explanation = if (savedContact) {
                    null
                } else {
                    runCatching {
                        explainSms(
                            ConfigPaths.configPath(app),
                            message.address,
                            message.body,
                        )
                    }.getOrNull()
                }
                MessageExplanation(message.id, explanation, savedContact)
            }
            _messageExplanation.value = state
        }
    }

    fun clearMessageExplanation() {
        messageExplanationJob?.cancel()
        _messageExplanation.value = null
    }

    fun requestEditSpamRule() {
        val explanation = _spamExplanation.value?.explanation ?: return
        viewModelScope.launch {
            val config = withContext(Dispatchers.IO) {
                runCatching { rules.load() }.getOrNull()
            } ?: return@launch
            _spamRuleEditor.value = config.findRule(explanation)
        }
    }

    fun dismissSpamRuleEditor() {
        _spamRuleEditor.value = null
    }

    /** Applies an edited rule, then re-runs the rules over stored messages. */
    fun saveSpamRule(
        pattern: String,
        matchType: SenderMatchType,
        onSaved: () -> Unit = {},
    ) {
        val request = _spamRuleEditor.value ?: return
        _spamRuleEditor.value = null
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val config = rules.load()
                    rules.save(
                        config.updateRule(
                            request.target,
                            request.item.index,
                            pattern,
                            matchType,
                        ),
                    )
                }.isSuccess
            }
            if (saved) {
                MessageSync.requestSync(app)
                refreshSpamExplanation()
                onSaved()
            }
        }
    }

    /** Removes the rule that decided the verdict and re-evaluates history. */
    fun deleteSpamRule(onDeleted: () -> Unit = {}) {
        val explanation = _spamExplanation.value?.explanation ?: return
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching {
                    val config = rules.load()
                    val rule = config.findRule(explanation) ?: return@runCatching false
                    rules.save(config.deleteRule(rule.target, rule.item.index))
                    true
                }.getOrDefault(false)
            }
            if (deleted) {
                MessageSync.requestSync(app)
                refreshSpamExplanation()
                onDeleted()
            }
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

    /**
     * Preview for [address]'s rotating prefix, or null when an exact rule is
     * enough (named sender, phone number, no other matching conversation).
     */
    private suspend fun similarSenderOfferFor(address: String): SimilarSenderOffer? {
        val prefix = SenderAddress.similarPrefix(address) ?: return null
        val others = runCatching {
            repository.addressesWithPrefix(prefix).filter { it.address != address }
        }.getOrDefault(emptyList())
        return similarSenderOffer(prefix, others)
    }

    private suspend fun addSenderRule(
        address: String,
        whitelist: Boolean,
        matchType: SenderMatchType = SenderMatchType.EXACT,
    ) {
        // Reading and writing the rules JSON is disk + serde work; the callers
        // run on the main dispatcher.
        withContext(Dispatchers.IO) {
            runCatching {
                val current = rules.load()
                val list = if (whitelist) current.whitelistSenders else current.blacklistSenders
                if (list.none { it.pattern == address && it.matchType == matchType }) {
                    val rule = SenderRule(
                        id = UUID.randomUUID().toString(),
                        pattern = address,
                        matchType = matchType,
                    )
                    rules.save(
                        if (whitelist) current.copy(whitelistSenders = list + rule)
                        else current.copy(blacklistSenders = list + rule)
                    )
                }
            }
        }
    }

    private suspend fun removeSenderRule(address: String, whitelist: Boolean) {
        withContext(Dispatchers.IO) {
            runCatching {
                val current = rules.load()
                val updated = if (whitelist) {
                    current.copy(
                        whitelistSenders = current.whitelistSenders
                            .filterNot { it.pattern == address },
                    )
                } else {
                    current.copy(
                        blacklistSenders = current.blacklistSenders
                            .filterNot { it.pattern == address },
                    )
                }
                if (updated != current) rules.save(updated)
            }
        }
    }

    companion object {
        private const val UNDO_WINDOW_MS = 4_000L
        private const val SEARCH_DEBOUNCE_MS = 160L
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
