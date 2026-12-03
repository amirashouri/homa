package com.homa.sms.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homa.sms.data.ImportProgress
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RuleText
import com.homa.sms.data.RulesRepository
import com.homa.sms.data.SystemBlocklist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.SenderMatchType
import uniffi.homa_core.SenderRule
import java.util.UUID

/** The device-wide block list, when this app is allowed to read it. */
data class SystemBlocklistState(
    val available: Boolean = false,
    /** Entries not already blocked in Homa and not saved contacts. */
    val importable: Int = 0,
    val importing: Boolean = false,
)

/** Result of a confirmed import, shown as a snackbar and then consumed. */
data class SystemImportOutcome(val imported: Int, val failed: Boolean)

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

    private val _systemBlocklist = MutableStateFlow(SystemBlocklistState())
    val systemBlocklist: StateFlow<SystemBlocklistState> = _systemBlocklist

    private val _systemImport = MutableStateFlow<SystemImportOutcome?>(null)
    val systemImport: StateFlow<SystemImportOutcome?> = _systemImport

    /**
     * Non-null while the device block list is being read and its numbers
     * checked against saved contacts, so the screen can show a progress bar.
     */
    private val _systemImportProgress = MutableStateFlow<ImportProgress?>(null)
    val systemImportProgress: StateFlow<ImportProgress?> = _systemImportProgress

    init {
        viewModelScope.launch { _blocked.value = load() }
        viewModelScope.launch { refreshSystemBlocklist() }
    }

    fun add(pattern: String) {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = load()
            if (current.any { RuleText.normalize(it.pattern) == RuleText.normalize(trimmed) }) {
                return@launch
            }
            // Rule JSON is read and written off the main thread.
            withContext(Dispatchers.IO) {
                runCatching {
                    val config = rules.load()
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
            withContext(Dispatchers.IO) {
                runCatching {
                    val config = rules.load()
                    rules.save(
                        config.copy(
                            blacklistSenders = config.blacklistSenders.filterNot {
                                it.id == rule.id &&
                                    RuleText.normalize(it.pattern) ==
                                    RuleText.normalize(rule.pattern)
                            },
                        )
                    )
                }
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
            refreshSystemBlocklist()
            MessageSync.requestSync(getApplication())
        }
    }

    /**
     * Copies the numbers blocked at the Android level into Homa's blacklist.
     * The plan is rebuilt first, so a number that was already added (here or
     * from a rules import) is not duplicated.
     */
    fun importSystemBlocked() {
        val state = _systemBlocklist.value
        if (state.importing || state.importable == 0) return
        _systemBlocklist.value = state.copy(importing = true)

        viewModelScope.launch {
            val app = getApplication<Application>()
            val plan = runCatching {
                SystemBlocklist.plan(app) { _systemImportProgress.value = it }
            }.getOrNull()
            _systemImportProgress.value = null
            val imported = if (plan == null || plan.rules.isEmpty()) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val config = rules.load()
                        val known = config.blacklistSenders
                            .mapTo(HashSet()) { RuleText.normalize(it.pattern) to it.matchType }
                        val additions = plan.rules
                            .filter { known.add(RuleText.normalize(it.pattern) to it.matchType) }
                            .map { imported ->
                                SenderRule(
                                    id = UUID.randomUUID().toString(),
                                    pattern = imported.pattern,
                                    matchType = imported.matchType,
                                )
                            }
                        if (additions.isNotEmpty()) {
                            rules.save(
                                config.copy(
                                    blacklistSenders = config.blacklistSenders + additions,
                                )
                            )
                        }
                        additions.size
                    }.getOrNull()
                }
            }

            _blocked.value = load()
            when {
                imported == null -> {
                    // The provider may have become unreadable (for example the
                    // role was revoked), so re-check before hiding the card.
                    refreshSystemBlocklist()
                    _systemImport.value = SystemImportOutcome(imported = 0, failed = true)
                }

                imported > 0 -> {
                    // Every planned rule is now saved; re-planning would repeat
                    // the slow contacts pass for nothing.
                    _systemBlocklist.value = SystemBlocklistState(available = true)
                    MessageSync.requestSync(app)
                    _systemImport.value = SystemImportOutcome(imported = imported, failed = false)
                }

                else -> {
                    refreshSystemBlocklist()
                    _systemImport.value = SystemImportOutcome(imported = 0, failed = false)
                }
            }
        }
    }

    fun consumeSystemImport() {
        _systemImport.value = null
    }

    private suspend fun refreshSystemBlocklist() = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        if (!SystemBlocklist.isAvailable(app)) {
            _systemBlocklist.value = SystemBlocklistState()
            return@withContext
        }
        val importable = runCatching { SystemBlocklist.plan(app).importable }.getOrDefault(0)
        _systemBlocklist.value = SystemBlocklistState(available = true, importable = importable)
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
