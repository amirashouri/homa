package com.homa.sms.ui.conversations

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.homa.sms.R
import com.homa.sms.data.ImportProgress
import com.homa.sms.ui.common.Formatters
import java.util.Locale

/**
 * Import progress.
 *
 * A first install mirrors every message already on the device in a single
 * transaction, so every list stays empty until it commits. Hosted by `HomaApp`
 * above the navigation graph, it shows how far that pass got: an indeterminate
 * bar while the provider is still being read, then how many messages have been
 * imported. The blocked-senders import reuses it with its own wording.
 */
@Composable
internal fun ImportProgressCard(
    progress: ImportProgress,
    modifier: Modifier = Modifier,
    @StringRes titleRes: Int = R.string.import_title,
    @StringRes readingRes: Int = R.string.import_reading,
    @StringRes countRes: Int = R.string.import_count,
) {
    // Follow the resources' locale, not the process default, so the digits
    // match the language the string came from.
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current).get(0)
        ?: Locale.getDefault()
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
            )
            if (progress.total > 0) {
                LinearProgressIndicator(
                    progress = {
                        (progress.done.toFloat() / progress.total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(
                        countRes,
                        Formatters.count(progress.done, locale),
                        Formatters.count(progress.total, locale),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(readingRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
