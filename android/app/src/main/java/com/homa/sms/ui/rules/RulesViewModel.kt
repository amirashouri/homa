package com.homa.sms.ui.rules

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RulesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uniffi.homa_core.FilterConfig

class RulesViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = RulesRepository(app)
    private val _config = MutableStateFlow(loadSafely())
    val config: StateFlow<FilterConfig> = _config

    fun update(transform: (FilterConfig) -> FilterConfig) {
        apply(transform(_config.value))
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
        apply(config)
    }

    fun mergeWith(incoming: FilterConfig) {
        apply(repository.merge(_config.value, incoming))
    }

    fun exportJson(): String = repository.exportJson(_config.value)

    /** Throws [uniffi.homa_core.FilterException] when the text is not valid rules. */
    fun importJson(text: String): FilterConfig = repository.importJson(text)

    private fun apply(next: FilterConfig) {
        if (next == _config.value) return
        _config.value = next
        repository.save(next)
        // Re-apply the edited rules to already mirrored messages.
        MessageSync.requestSync(getApplication())
    }

    private fun loadSafely(): FilterConfig =
        runCatching { repository.load() }
            .getOrElse {
                // Fail open: an unreadable file shows the shipped rules, and a
                // core failure shows an empty (allow-everything) config rather
                // than crashing the rules screen.
                runCatching { repository.defaults() }.getOrElse {
                    FilterConfig(
                        blockAllNamedSenders = false,
                        whitelistSenders = emptyList(),
                        whitelistContent = emptyList(),
                        blacklistSenders = emptyList(),
                        blacklistContent = emptyList(),
                    )
                }
            }
}
