package com.homa.sms.ui.rules

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.homa.sms.R
import uniffi.homa_core.RuleMatchKind

/** Human-readable name for the step that decided a verdict. */
@Composable
fun ruleMatchKindLabel(kind: RuleMatchKind): String = stringResource(
    when (kind) {
        RuleMatchKind.WHITELIST_SENDER -> R.string.sandbox_kind_whitelist_sender
        RuleMatchKind.WHITELIST_CONTENT -> R.string.sandbox_kind_whitelist_content
        RuleMatchKind.BLOCK_ALL_NAMED_SENDERS -> R.string.sandbox_kind_named_senders
        RuleMatchKind.BLACKLIST_SENDER -> R.string.sandbox_kind_blacklist_sender
        RuleMatchKind.BLACKLIST_CONTENT -> R.string.sandbox_kind_blacklist_content
        RuleMatchKind.FALLBACK -> R.string.sandbox_kind_fallback
    },
)
