package com.homa.sms.ui.conversations

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map as mapPagingData
import com.homa.sms.data.ConversationRow
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.RulesRepository
import com.homa.sms.data.SearchHistory
import com.homa.sms.data.SimilarSenderOffer
import com.homa.sms.data.SpamSenderRow
import com.homa.sms.data.effectiveUnread
import com.homa.sms.data.similarSenderOffer
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.DefaultSms
import com.homa.sms.util.PermissionGroup
import com.homa.sms.util.SenderAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

data class Conversation(
    val address: String,
    val snippet: String,
    val timestamp: Long,
    val unreadCount: Int,
    val isSpam: Boolean,
    val threadId: Long,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val unread: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ConversationsViewModel(app: Application) : AndroidViewModel(app) {

    private val messages = MessageRepository(app)
    private val rules = RulesRepository(app)
    private val searchHistory = SearchHistory(app)
    private val appContext: Application = app

    private val query = MutableStateFlow("")

    /**
     * When set, an Inbox search also looks at spam, so a message that was
     * filtered by mistake can be found without switching tabs. Off by default:
     * searching normally should not resurface everything the rules blocked.
     */
    private val _includeSpamInSearch = MutableStateFlow(false)
    val includeSpamInSearch: StateFlow<Boolean> = _includeSpamInSearch

    val inbox: Flow<PagingData<Conversation>> = pager(isSpam = false, archived = false)
    val spam: Flow<PagingData<Conversation>> = pager(isSpam = true, archived = false)
    val archived: Flow<PagingData<Conversation>> = pager(isSpam = null, archived = true)

    private val _isDefault = MutableStateFlow(DefaultSms.isDefault(app))
    val isDefault: StateFlow<Boolean> = _isDefault

    /** True after the app had the role and lost it, which gets a louder banner. */
    private val _roleLost = MutableStateFlow(false)
    val roleLost: StateFlow<Boolean> = _roleLost
    private var sawDefaultRole = _isDefault.value

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    /**
     * Bumped whenever a sync this ViewModel awaited finishes, so the list can
     * reload its paging snapshot. The first import (or a sync triggered while
     * the app was still requesting permissions) can commit after the list made
     * its initial, empty query; without this reload the conversations stay
     * hidden until the user leaves and returns to the tab.
     */
    private val _syncGeneration = MutableStateFlow(0)
    val syncGeneration: StateFlow<Int> = _syncGeneration

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches

    /**
     * Set when an exact block targeted a rotating shortcode and other
     * conversations share its prefix; the screen shows the offer as a dialog.
     */
    private val _similarSenderOffer = MutableStateFlow<SimilarSenderOffer?>(null)
    val similarSenderOffer: StateFlow<SimilarSenderOffer?> = _similarSenderOffer

    val searchQuery: StateFlow<String> = query

    val inboxUnread: StateFlow<Int> = messages.observeUnreadCount(isSpam = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val spamConversations: StateFlow<Int> = messages.observeSpamConversationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Spam tab digest. The window starts when the screen is created; a long-lived
     * process loses at most a few hours of rolling precision, which is fine for
     * a "last 7 days" summary that refreshes whenever messages change.
     */
    val spamBlockedRecently: StateFlow<Int> = messages
        .observeSpamBlockedSince(System.currentTimeMillis() - SPAM_DIGEST_WINDOW_MS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val spamBlockedTotal: StateFlow<Int> = messages.observeSpamBlockedTotal()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val topSpamSenders: StateFlow<List<SpamSenderRow>> = messages
        .observeTopSpamSenders(SPAM_DIGEST_TOP_SENDERS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var pendingDeleteJob: Job? = null
    private var pendingDeleteTargets: List<Conversation> = emptyList()

    init {
        // HomaApplication starts the initial sync. Waiting for it here (the
        // sync is serialized) makes sure the list reloads once the first import
        // lands, even when it outlived the initial paging query. Loading prefs
        // on IO also avoids a disk read on the main thread during first
        // composition.
        if (AppPermissions.isGranted(app, PermissionGroup.SMS)) {
            viewModelScope.launch {
                messages.syncNow()
                _syncGeneration.value++
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _recentSearches.value = searchHistory.recent()
            // Warm up contact name and photo cache in background on startup
            try {
                val addresses = messages.recentInboxAddresses()
                addresses.forEach { address ->
                    ContactUtils.displayName(appContext, address)
                    ContactUtils.photo(appContext, address)
                }
            } catch (_: Exception) {}
        }
    }

    fun refreshDefaultState() {
        val nowDefault = DefaultSms.isDefault(appContext)
        if (nowDefault) {
            sawDefaultRole = true
            _roleLost.value = false
        } else if (sawDefaultRole) {
            // The user (or the system) revoked ROLE_SMS while Homa was running.
            _roleLost.value = true
        }
        _isDefault.value = nowDefault
    }

    fun createDefaultRoleIntent(): Intent? = DefaultSms.requestIntent(appContext)

    fun syncNow() {
        viewModelScope.launch {
            messages.syncNow()
            _syncGeneration.value++
        }
    }

    /** Manual pull-to-refresh, with a visible spinner until the sync returns. */
    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                messages.syncNow()
                _syncGeneration.value++
            } finally {
                _refreshing.value = false
            }
        }
    }

    // ---- Search -------------------------------------------------------------

    fun setSearchQuery(value: String) {
        query.value = value
    }

    fun submitSearch() {
        val value = query.value
        if (value.isBlank()) return
        _recentSearches.value = searchHistory.add(value)
    }

    fun useRecentSearch(value: String) {
        query.value = value
        _recentSearches.value = searchHistory.add(value)
    }

    fun clearSearch() {
        query.value = ""
    }

    fun setIncludeSpamInSearch(include: Boolean) {
        _includeSpamInSearch.value = include
    }

    // ---- Read state ---------------------------------------------------------

    fun openConversation(conversation: Conversation) {
        viewModelScope.launch { messages.markRead(conversation.address) }
    }

    fun markRead(conversation: Conversation) {
        viewModelScope.launch { messages.markRead(conversation.address) }
    }

    fun markUnread(conversation: Conversation) {
        viewModelScope.launch { messages.markUnread(conversation.address) }
    }

    fun markAllRead(isSpam: Boolean) {
        viewModelScope.launch { messages.markAllRead(isSpam) }
    }

    // ---- Thread metadata ----------------------------------------------------

    fun setArchived(conversation: Conversation, archived: Boolean) {
        viewModelScope.launch {
            messages.setArchived(conversation.address, conversation.threadId, archived)
        }
    }

    fun togglePinned(conversation: Conversation) {
        viewModelScope.launch {
            messages.setPinned(conversation.address, conversation.threadId, !conversation.pinned)
        }
    }

    fun toggleMuted(conversation: Conversation) {
        viewModelScope.launch {
            messages.setMuted(conversation.address, conversation.threadId, !conversation.muted)
        }
    }

    fun archiveAll(conversations: List<Conversation>, archived: Boolean = true) {
        viewModelScope.launch {
            conversations.forEach {
                messages.setArchived(it.address, it.threadId, archived)
            }
        }
    }

    fun muteAll(conversations: List<Conversation>, muted: Boolean = true) {
        viewModelScope.launch {
            conversations.forEach {
                messages.setMuted(it.address, it.threadId, muted)
            }
        }
    }

    fun markAllRead(conversations: List<Conversation>) {
        viewModelScope.launch {
            conversations.forEach { messages.markRead(it.address) }
        }
    }

    fun markAllUnread(conversations: List<Conversation>) {
        viewModelScope.launch {
            conversations.forEach { messages.markUnread(it.address) }
        }
    }

    fun setSpam(conversations: List<Conversation>, isSpam: Boolean) {
        viewModelScope.launch {
            conversations.forEach {
                messages.setSpamForAddress(it.address, isSpam)
            }
            // Record the decision as a rule so re-evaluating existing messages
            // (rules edits, reinstalls) keeps this conversation where the user
            // put it. One read + one write for the whole batch.
            val addresses = conversations.mapTo(HashSet()) { it.address }
            if (isSpam) {
                applySenderRuleBatch(
                    removeFromWhitelist = addresses,
                    addToBlacklist = addresses,
                )
            } else {
                applySenderRuleBatch(
                    removeFromBlacklist = addresses,
                    addToWhitelist = addresses,
                )
            }
        }
    }

    // ---- Spam parity --------------------------------------------------------

    fun unspamAndWhitelist(address: String) = viewModelScope.launch {
        messages.unspam(address)
        applySenderRuleBatch(
            removeFromBlacklist = setOf(address),
            addToWhitelist = setOf(address),
        )
    }

    /** Moves the conversation to spam and blacklists the sender address. */
    fun markAsSpam(conversation: Conversation) = viewModelScope.launch {
        messages.setSpamForAddress(conversation.address, isSpam = true)
        applySenderRuleBatch(
            removeFromWhitelist = setOf(conversation.address),
            addToBlacklist = setOf(conversation.address),
        )
    }

    /**
     * Reverses a spam move and the rule it wrote, so a later re-evaluation does
     * not immediately put the conversation back.
     */
    fun undoSpam(conversations: List<Conversation>, movedToSpam: Boolean) {
        viewModelScope.launch {
            val addresses = conversations.mapTo(HashSet()) { it.address }
            conversations.forEach { conversation ->
                if (movedToSpam) {
                    messages.unspam(conversation.address)
                } else {
                    messages.setSpamForAddress(conversation.address, isSpam = true)
                }
            }
            if (movedToSpam) {
                applySenderRuleBatch(
                    removeFromBlacklist = addresses,
                    addToWhitelist = addresses,
                )
            } else {
                applySenderRuleBatch(
                    removeFromWhitelist = addresses,
                    addToBlacklist = addresses,
                )
            }
        }
    }

    fun blockSender(address: String, threadId: Long = 0L) = viewModelScope.launch {
        messages.blockAddress(address, threadId)
        applySenderRuleBatch(addToBlacklist = setOf(address))
        _similarSenderOffer.value = similarSenderOfferFor(address)
    }

    /**
     * Applies the pending prefix offer: blocks every matching conversation and
     * writes one `StartsWith` blacklist rule. Whitelist content rules are left
     * alone, so OTP and bank messages from those senders still win.
     */
    fun blockSimilarSenders() {
        val offer = _similarSenderOffer.value ?: return
        _similarSenderOffer.value = null
        viewModelScope.launch {
            runCatching {
                messages.addressesWithPrefix(offer.prefix).forEach { match ->
                    messages.blockAddress(match.address, match.threadId)
                }
                applySenderRuleBatch(
                    addToBlacklist = setOf(offer.prefix),
                    blacklistMatchType = SenderMatchType.STARTS_WITH,
                )
            }
        }
    }

    fun dismissSimilarSenderOffer() {
        _similarSenderOffer.value = null
    }

    fun blockSenders(conversations: List<Conversation>) {
        // A single row behaves like the row menu: blocking it may also offer a
        // prefix rule for the rotating shortcode.
        if (conversations.size == 1) {
            val only = conversations.single()
            blockSender(only.address, only.threadId)
            return
        }
        viewModelScope.launch {
            conversations.forEach { conversation ->
                messages.blockAddress(conversation.address, conversation.threadId)
            }
            applySenderRuleBatch(
                addToBlacklist = conversations.mapTo(HashSet()) { it.address },
            )
        }
    }

    fun deleteAllSpam() {
        viewModelScope.launch { messages.deleteAll(isSpam = true) }
    }

    fun deleteAllInbox() {
        viewModelScope.launch { messages.deleteAll(isSpam = false) }
    }

    // ---- Delete with undo ---------------------------------------------------

    /**
     * Waits for the snackbar window before deleting, so "Undo" can simply
     * cancel the pending job. A second delete commits the first one.
     */
    fun deleteWithUndo(conversations: List<Conversation>) {
        if (conversations.isEmpty()) return
        pendingDeleteJob?.let { job ->
            job.cancel()
            commitDelete(pendingDeleteTargets)
        }
        pendingDeleteTargets = conversations
        pendingDeleteJob = viewModelScope.launch {
            delay(UNDO_WINDOW_MS)
            commitDelete(conversations)
            pendingDeleteTargets = emptyList()
            pendingDeleteJob = null
        }
    }

    fun undoDelete() {
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        pendingDeleteTargets = emptyList()
    }

    private fun commitDelete(conversations: List<Conversation>) {
        viewModelScope.launch {
            messages.deleteConversations(conversations.map { it.address })
        }
    }

    // ---- Internals ----------------------------------------------------------

    /**
     * Preview for [address]'s rotating prefix, or null when an exact rule is
     * enough (named sender, phone number, no other matching conversation).
     */
    private suspend fun similarSenderOfferFor(address: String): SimilarSenderOffer? {
        val prefix = SenderAddress.similarPrefix(address) ?: return null
        val others = runCatching {
            messages.addressesWithPrefix(prefix).filter { it.address != address }
        }.getOrDefault(emptyList())
        return similarSenderOffer(prefix, others)
    }

    /**
     * Rewrites the sender rule lists once for a batch of addresses, off the main
     * thread. A per-conversation block or spam move used to read and write the
     * whole rules file for every address; one read and one write keeps the cost
     * flat as the selection and the rule file grow.
     */
    private suspend fun applySenderRuleBatch(
        addToWhitelist: Set<String> = emptySet(),
        removeFromWhitelist: Set<String> = emptySet(),
        addToBlacklist: Set<String> = emptySet(),
        removeFromBlacklist: Set<String> = emptySet(),
        blacklistMatchType: SenderMatchType = SenderMatchType.EXACT,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val current = rules.load()
            val next = current.copy(
                whitelistSenders = rewriteRules(
                    current.whitelistSenders,
                    addToWhitelist,
                    removeFromWhitelist,
                    SenderMatchType.EXACT,
                ),
                blacklistSenders = rewriteRules(
                    current.blacklistSenders,
                    addToBlacklist,
                    removeFromBlacklist,
                    blacklistMatchType,
                ),
            )
            if (next != current) rules.save(next)
        }
        Unit
    }

    /** Removes [remove] by pattern, then appends [add] when the exact rule is absent. */
    private fun rewriteRules(
        existing: List<SenderRule>,
        add: Set<String>,
        remove: Set<String>,
        matchType: SenderMatchType,
    ): List<SenderRule> {
        if (add.isEmpty() && remove.isEmpty()) return existing
        val kept = if (remove.isEmpty()) existing else existing.filterNot { it.pattern in remove }
        val present = kept.mapTo(HashSet()) { it.pattern to it.matchType }
        val added = add
            .filter { (it to matchType) !in present }
            .map {
                SenderRule(
                    id = UUID.randomUUID().toString(),
                    pattern = it,
                    matchType = matchType,
                )
            }
        return if (added.isEmpty()) kept else kept + added
    }

    private fun pager(
        isSpam: Boolean?,
        archived: Boolean,
    ): Flow<PagingData<Conversation>> =
        combine(
            query
                // The conversation query scans every message body, so a
                // keystroke must not start one. A blank query (the normal list)
                // is immediate.
                .debounce { search -> if (search.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged(),
            _includeSpamInSearch,
        ) { search, includeSpam -> search to includeSpam }
            .distinctUntilChanged()
            .flatMapLatest { (search, includeSpam) ->
                val scope = conversationSpamScope(isSpam, includeSpam, search)
                Pager(
                    PagingConfig(pageSize = 30, initialLoadSize = 60, enablePlaceholders = false)
                ) {
                    messages.pagingConversations(scope, archived, search)
                }.flow.map { data -> data.mapPagingData { it.toConversation(scope) } }
            }
            .cachedIn(viewModelScope)

    companion object {
        private const val UNDO_WINDOW_MS = 4_000L
        private const val SEARCH_DEBOUNCE_MS = 160L
        private const val SPAM_DIGEST_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
        private const val SPAM_DIGEST_TOP_SENDERS = 5
    }
}

/**
 * The spam filter a conversation list should query.
 *
 * Only the Inbox widens to both tabs, and only for a real query with
 * "Include spam" on: the Spam tab already is spam, the archive has its own
 * screen, and an unfiltered Inbox must not list spam.
 */
internal fun conversationSpamScope(
    isSpam: Boolean?,
    includeSpamInSearch: Boolean,
    search: String,
): Boolean? = if (isSpam == false && includeSpamInSearch && search.isNotBlank()) null else isSpam

private fun ConversationRow.toConversation(isSpam: Boolean?): Conversation =
    Conversation(
        address = address,
        snippet = snippet.orEmpty(),
        timestamp = timestamp,
        unreadCount = unreadCount,
        isSpam = isSpam ?: (this.isSpam == 1),
        threadId = threadId,
        pinned = pinned == 1,
        muted = muted == 1,
        blocked = blocked == 1,
        unread = effectiveUnread(unreadCount, unreadOverride?.let { it == 1 }),
    )
