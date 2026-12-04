package com.homa.sms.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.homa.sms.R

@Composable
fun daySectionLabel(
    timestamp: Long,
    now: Long = System.currentTimeMillis(),
): String =
    when (val section = Formatters.daySection(timestamp, now)) {
        DaySection.Today -> stringResource(R.string.date_today)
        DaySection.Yesterday -> stringResource(R.string.date_yesterday)
        is DaySection.DateLabel -> section.text
    }

@Composable
fun DayHeader(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
