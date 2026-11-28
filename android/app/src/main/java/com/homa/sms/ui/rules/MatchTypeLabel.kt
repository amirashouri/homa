package com.homa.sms.ui.rules

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.homa.sms.R
import uniffi.homa_core.SenderMatchType

@Composable
fun senderMatchTypeLabel(type: SenderMatchType): String = stringResource(
    when (type) {
        SenderMatchType.EXACT -> R.string.exact
        SenderMatchType.CONTAINS -> R.string.contains
        SenderMatchType.STARTS_WITH -> R.string.starts_with
    },
)
