package com.homa.sms.ui.rules

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RuleImpact
import com.homa.sms.data.RulesRepository
import com.homa.sms.data.ruleImpact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uniffi.homa_core.FilterConfig

class RulesViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = RulesRepository(app)

    // The empty config is only a placeholder until the file has been read; the
    // screen shows a progress indicator while [loaded] is false and no edit can
    // reach [apply] before then.
    private val _config = MutableStateFlow(emptyConfig())
    val config: StateFlow<FilterConfig> = _config

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    /**
     * An edit that would re-score stored messages, waiting for confirmation.
     * Nothing is written until the user accepts the impact.
     */
    private val _pendingChange = MutableStateFlow<PendingRuleChange?>(null)
    val pendingChange: StateFlow<PendingRuleChange?> = _pendingChange

    /** True while the impact counts are being computed off the main thread. */
    private val _previewing = MutableStateFlow(false)
    val previewing: StateFlow<Boolean> = _previewing

    /**
     * The rules that were in place before the latest committed edit, so the
     * screen can offer an undo that also restores the message verdicts.
     */
    private val _undoConfig = MutableStateFlow<FilterConfig?>(null)
    val undoConfig: StateFlow<FilterConfig?> = _undoConfig

    /** Serializes writes so rapid edits cannot land out of order. */
    private val saveMutex = Mutex()

    /** Serializes edits so their impact previews see the latest rules. */
    private val editMutex = Mutex()

    /** Completes once the file has been read; import/replace wait for it. */
    private val loadJob: Job = viewModelScope.launch(Dispatchers.IO) {
        val config = loadSafely()
        _config.value = config
        _loaded.value = true
    }

    fun update(transform: (FilterConfig) -> FilterConfig) {
        review(transform)
    }

    fun addRule(target: RuleTarget, pattern: String, matchType: uniffi.homa_core.SenderMatchType) {
        update { it.addRule(target, pattern, matchType) }
    }

    fun editRule(
        target: RuleTarget,
        index: Int,
        pattern: String,
        matchType: uniffi.homa_core.SenderMatchType,
    ) {
        update { it.updateRule(target, index, pattern, matchType) }
    }

    fun deleteRule(target: RuleTarget, index: Int) {
        update { it.deleteRule(target, index) }
    }

    fun moveRule(target: RuleTarget, index: Int, delta: Int) {
        update { it.moveRule(target, index, delta) }
    }

    fun setBlockAllNamedSenders(enabled: Boolean) {
        update { it.copy(blockAllNamedSenders = enabled) }
    }

    fun resetToDefaults() {
        apply(repository.defaults())
    }

    fun replaceWith(config: FilterConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            loadJob.join()
            apply(config)
        }
    }

    fun mergeWith(incoming: FilterConfig) {
        // Merging dedupes after normalization and is O(rules²); keep it off the
        // main thread.
        viewModelScope.launch(Dispatchers.IO) {
            loadJob.join()
            apply(repository.merge(_config.value, incoming))
        }
    }

    fun confirmPendingChange() {
        val pending = _pendingChange.value ?: return
        _pendingChange.value = null
        _undoConfig.value = _config.value
        apply(pending.next)
    }

    fun cancelPendingChange() {
        _pendingChange.value = null
    }

    /** Restores the rules from before the last committed edit and re-scores. */
    fun undoLastChange() {
        val previous = _undoConfig.value ?: return
        _undoConfig.value = null
        apply(previous)
    }

    /** Called when the undo snackbar expires without being used. */
    fun clearUndo() {
        _undoConfig.value = null
    }

    fun exportJson(): String = repository.exportJson(_config.value)

    /** Throws [uniffi.homa_core.FilterException] when the text is not valid rules. */
    fun importJson(text: String): FilterConfig = repository.importJson(text)

    /**
     * Runs a manual edit through the impact preview: a change that would move
     * stored messages asks first, everything else applies immediately. Both
     * paths record the previous rules for undo.
     *
     * Edits are serialized and the transform is applied to the config of the
     * moment it runs, so two quick taps cannot both start from the same stale
     * snapshot and lose one of the changes.
     */
    private fun review(transform: (FilterConfig) -> FilterConfig) {
        viewModelScope.launch {
            editMutex.withLock {
                if (!_loaded.value) return@withLock
                val previous = _config.value
                val next = transform(previous)
                if (next == previous) return@withLock
                val impact = try {
                    _previewing.value = true
                    runCatching { ruleImpact(getApplication(), previous, next) }
                        .getOrDefault(RuleImpact(0, 0))
                } finally {
                    _previewing.value = false
                }
                if (impact.isEmpty) {
                    _undoConfig.value = previous
                    apply(next)
                } else {
                    _pendingChange.value = PendingRuleChange(next, impact)
                }
            }
        }
    }

    private fun apply(next: FilterConfig) {
        if (!_loaded.value) return
        if (next == _config.value) return
        _config.value = next
        viewModelScope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                // Save the newest state, so a burst of edits collapses into one
                // write and the file always ends at what the UI shows.
                runCatching { repository.save(_config.value) }
                    .onFailure { Log.e(TAG, "Could not save filter rules", it) }
            }
        }
        // Re-apply the edited rules to already mirrored messages.
        MessageSync.requestSync(getApplication())
    }

    private fun loadSafely(): FilterConfig =
        runCatching { repository.load() }
            .getOrElse {
                // Fail open: an unreadable file shows the shipped rules, and a
                // core failure shows an empty (allow-everything) config rather
                // than crashing the rules screen.
                runCatching { repository.defaults() }.getOrElse { emptyConfig() }
            }

    private fun emptyConfig(): FilterConfig = FilterConfig(
        blockAllNamedSenders = false,
        whitelistSenders = emptyList(),
        whitelistContent = emptyList(),
        blacklistSenders = emptyList(),
        blacklistContent = emptyList(),
    )

    companion object {
        private const val TAG = "RulesViewModel"
    }
}

/** A rules edit plus the message changes its preview counted. */
data class PendingRuleChange(
    val next: FilterConfig,
    val impact: RuleImpact,
)
