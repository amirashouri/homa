package com.homa.sms.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RuleText
import com.homa.sms.data.RulesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

/**
 * App-local block list. A sender can be blocked two ways: by a blacklist rule
 * in the rules file (from the rules screen or "mark as spam") or by the
 * per-thread `blocked` flag set from a thread or the conversation list. This
 * screen shows both so "Unblock" always lists what is actually blocked.
 */
class BlockedSendersViewModel(app: Application) : AndroidViewModel(app) {

    private val rules = RulesRepository(app)
    private val messages = MessageRepository(app)

    private val _blocked = MutableStateFlow<List<SenderRule>>(emptyList())
    val blocked: StateFlow<List<SenderRule>> = _blocked

    init {
        viewModelScope.launch { _blocked.value = load() }
    }

    fun add(pattern: String) {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = load()
            if (current.any { RuleText.normalize(it.pattern) == RuleText.normalize(trimmed) }) {
                return@launch
            }
            val config = withContext(Dispatchers.IO) { rules.load() }
            runCatching {
                rules.save(
                    config.copy(
                        blacklistSenders = config.blacklistSenders + SenderRule(
                            id = UUID.randomUUID().toString(),
                            pattern = trimmed,
                            matchType = SenderMatchType.EXACT,
                        ),
                    )
                )
            }
            _blocked.value = load()
            MessageSync.requestSync(getApplication())
        }
    }

    /**
     * Removes the sender rule, clears the thread block flag and returns the
     * conversation to the inbox so "Unblock" has a visible effect.
     *
     * A `StartsWith` rule covers many rotating senders, so every conversation
     * it matched is restored rather than only its literal pattern.
     */
    fun unblock(rule: SenderRule) {
        viewModelScope.launch {
            val config = withContext(Dispatchers.IO) { rules.load() }
            runCatching {
                rules.save(
                    config.copy(
                        blacklistSenders = config.blacklistSenders.filterNot {
                            it.id == rule.id &&
                                RuleText.normalize(it.pattern) == RuleText.normalize(rule.pattern)
                        },
                    )
                )
            }
            if (rule.matchType == SenderMatchType.STARTS_WITH) {
                messages.addressesWithPrefix(rule.pattern).forEach { match ->
                    messages.unblockAddress(match.address)
                    messages.setSpamForAddress(match.address, isSpam = false)
                }
            } else {
                messages.unblockAddress(rule.pattern)
                messages.setSpamForAddress(rule.pattern, isSpam = false)
            }
            _blocked.value = load()
            MessageSync.requestSync(getApplication())
        }
    }

    private suspend fun load(): List<SenderRule> = withContext(Dispatchers.IO) {
        val rulesList = runCatching { rules.load().blacklistSenders }.getOrDefault(emptyList())
        val threadBlocked = runCatching { messages.blockedThreadAddresses() }
            .getOrDefault(emptyList())

        val seen = rulesList.map { RuleText.normalize(it.pattern) }.toMutableSet()
        val extras = threadBlocked
            .filter { seen.add(RuleText.normalize(it)) }
            .map { address ->
                // Synthetic id: a thread flag has no rule id, and unblock only
                // matches on the address for these entries.
                SenderRule(
                    id = THREAD_RULE_PREFIX + RuleText.normalize(address),
                    pattern = address,
                    matchType = SenderMatchType.EXACT,
                )
            }
        rulesList + extras
    }

    private companion object {
        const val THREAD_RULE_PREFIX = "thread:"
    }
}
