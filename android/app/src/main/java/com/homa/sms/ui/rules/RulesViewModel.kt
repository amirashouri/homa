package com.homa.sms.ui.rules

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.homa.sms.data.MessageSync
import com.homa.sms.data.RulesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uniffi.homa_core.ContentRule
import uniffi.homa_core.FilterConfig

class RulesViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = RulesRepository(app)
    private val _config = MutableStateFlow(loadSafely())
    val config: StateFlow<FilterConfig> = _config

    fun update(transform: (FilterConfig) -> FilterConfig) {
        val next = transform(_config.value)
        _config.value = next
        repository.save(next)
        // Re-apply the edited rules to already mirrored messages.
        MessageSync.requestSync(getApplication())
    }

    private fun loadSafely(): FilterConfig =
        try {
            repository.load()
        } catch (_: Exception) {
            FilterConfig(
                blockAllNamedSenders = false,
                whitelistSenders = emptyList(),
                whitelistContent = listOf(
                    ContentRule("otp", "رمز"),
                    ContentRule("verify", "کد تایید"),
                    ContentRule("transaction", "تراکنش"),
                ),
                blacklistSenders = emptyList(),
                blacklistContent = listOf(
                    ContentRule("cancel", "لغو"),
                    ContentRule("discount_percent", "تخفیف * درصد"),
                    ContentRule("special_discount", "تخفیف ویژه"),
                    ContentRule("discount_code", "کد تخفیف"),
                    ContentRule("haraj", "حراج"),
                    ContentRule("special_sale", "فروش ویژه"),
                ),
            )
        }
}
