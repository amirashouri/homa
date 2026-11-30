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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationsViewModel(app: Application) : AndroidViewModel(app) {

    private val messages = MessageRepository(app)
    private val rules = RulesRepository(app)
    private val searchHistory = SearchHistory(app)
    private val appContext: Application = app

    private val query = MutableStateFlow("")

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
                // Record the decision as a rule so re-evaluating existing
                // messages (rules edits, reinstalls) keeps this conversation
                // where the user put it.
                addSenderRule(it.address, whitelist = !isSpam)
                removeSenderRule(it.address, whitelist = isSpam)
            }
        }
    }

    // ---- Spam parity --------------------------------------------------------

    fun unspamAndWhitelist(address: String) = viewModelScope.launch {
        messages.unspam(address)
        addSenderRule(address, whitelist = true)
        removeSenderRule(address, whitelist = false)
    }

    /** Moves the conversation to spam and blacklists the sender address. */
    fun markAsSpam(conversation: Conversation) = viewModelScope.launch {
        messages.setSpamForAddress(conversation.address, isSpam = true)
        addSenderRule(conversation.address, whitelist = false)
        removeSenderRule(conversation.address, whitelist = true)
    }

    /**
     * Reverses a spam move and the rule it wrote, so a later re-evaluation does
     * not immediately put the conversation back.
     */
    fun undoSpam(conversations: List<Conversation>, movedToSpam: Boolean) {
        viewModelScope.launch {
            conversations.forEach { conversation ->
                val address = conversation.address
                if (movedToSpam) {
                    messages.unspam(address)
                    removeSenderRule(address, whitelist = false)
                    addSenderRule(address, whitelist = true)
                } else {
                    messages.setSpamForAddress(address, isSpam = true)
                    removeSenderRule(address, whitelist = true)
                    addSenderRule(address, whitelist = false)
                }
            }
        }
    }

    fun blockSender(address: String, threadId: Long = 0L) = viewModelScope.launch {
        messages.blockAddress(address, threadId)
        addSenderRule(address, whitelist = false)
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
                addSenderRule(conversation.address, whitelist = false)
            }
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

    private suspend fun addSenderRule(
        address: String,
        whitelist: Boolean,
        matchType: SenderMatchType = SenderMatchType.EXACT,
    ) {
        runCatching {
            val current = rules.load()
            val list = if (whitelist) current.whitelistSenders else current.blacklistSenders
            if (list.any { it.pattern == address && it.matchType == matchType }) return
            val rule = SenderRule(
                id = UUID.randomUUID().toString(),
                pattern = address,
                matchType = matchType,
            )
            rules.save(
                if (whitelist) {
                    current.copy(whitelistSenders = list + rule)
                } else {
                    current.copy(blacklistSenders = list + rule)
                }
            )
        }
    }

    private suspend fun removeSenderRule(address: String, whitelist: Boolean) {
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
            rules.save(updated)
        }
    }

    private fun pager(
        isSpam: Boolean?,
        archived: Boolean,
    ): Flow<PagingData<Conversation>> =
        query
            .flatMapLatest { search ->
                Pager(
                    PagingConfig(pageSize = 30, initialLoadSize = 60, enablePlaceholders = false)
                ) {
                    messages.pagingConversations(isSpam, archived, search)
                }.flow
            }
            .map { data -> data.mapPagingData { it.toConversation(isSpam) } }
            .cachedIn(viewModelScope)

    companion object {
        private const val UNDO_WINDOW_MS = 4_000L
        private const val SPAM_DIGEST_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
        private const val SPAM_DIGEST_TOP_SENDERS = 5
    }
}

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
