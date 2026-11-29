package com.homa.sms.ui.conversations

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.SpamSenderRow
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Header for the Spam tab: how much was blocked in the last week and all time,
 * plus the senders responsible for most of it.
 *
 * Sender rows open their conversation on tap and block the sender on long
 * press. Blocking writes a blacklist sender rule, so a later re-evaluation
 * keeps the conversation in Spam instead of trusting the current move alone.
 */
@Composable
internal fun SpamDigestCard(
    blockedRecently: Int,
    blockedTotal: Int,
    topSenders: List<SpamSenderRow>,
    onOpenSender: (SpamSenderRow) -> Unit,
    onBlockSender: (SpamSenderRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.GppBad, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.spam_digest_title),
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                DigestStat(
                    count = blockedRecently,
                    label = stringResource(R.string.spam_digest_last_7_days),
                    modifier = Modifier.weight(1f),
                )
                DigestStat(
                    count = blockedTotal,
                    label = stringResource(R.string.spam_digest_all_time),
                    modifier = Modifier.weight(1f),
                )
            }

            if (topSenders.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.spam_digest_top_senders),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
                val openLabel = stringResource(R.string.open_conversation)
                val blockLabel = stringResource(R.string.block_sender)
                topSenders.forEach { sender ->
                    SpamSenderStatRow(
                        sender = sender,
                        openLabel = openLabel,
                        blockLabel = blockLabel,
                        onOpen = { onOpenSender(sender) },
                        onBlock = { onBlockSender(sender) },
                    )
                }
                Text(
                    stringResource(R.string.spam_digest_hint),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun DigestStat(
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpamSenderStatRow(
    sender: SpamSenderRow,
    openLabel: String,
    blockLabel: String,
    onOpen: () -> Unit,
    onBlock: () -> Unit,
) {
    val context = LocalContext.current
    // Cached names are synchronous; a miss falls back to the address for the
    // first frame and fills in after the lookup, like the conversation rows.
    var label by remember(sender.address) {
        mutableStateOf(ContactUtils.cachedDisplayName(sender.address) ?: sender.address)
    }
    LaunchedEffect(sender.address) {
        if (ContactUtils.cachedDisplayName(sender.address) == null) {
            val name = withContext(Dispatchers.IO) {
                ContactUtils.displayName(context, sender.address)
            }
            if (name != null) label = name
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = openLabel,
                onLongClickLabel = blockLabel,
                onClick = onOpen,
                onLongClick = onBlock,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Named senders can be Persian; keep their glyphs right to left
            // without moving the row's own alignment.
            style = MaterialTheme.typography.bodyMedium.copy(
                textDirection = TextDirection.Content,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.spam_digest_message_count, sender.count),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
