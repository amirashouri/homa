package com.homa.sms.ui.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.ui.rules.ruleMatchKindLabel
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.RuleMatchKind

/**
 * What the thread screen knows about why a conversation is in Spam.
 *
 * [savedContact] short-circuits the card: contacts are allowed before the Rust
 * engine runs, so an [explanation] would describe a rule that never applied.
 */
data class SpamExplanationState(
    val explanation: FilterExplanation?,
    val savedContact: Boolean = false,
)

/**
 * Explains the verdict for the newest received message and offers the three
 * useful reactions: fix the matching rule, remove it, or move the conversation
 * back to the inbox.
 */
@Composable
internal fun SpamExplanationCard(
    state: SpamExplanationState?,
    onEditRule: () -> Unit,
    onDeleteRule: () -> Unit,
    onNotSpam: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val explanation = state?.explanation
    val savedContact = state?.savedContact == true
    val blocked = explanation?.verdict == FilterVerdict.JUNK
    val editable = blocked &&
        explanation?.ruleId != null &&
        explanation.kind != RuleMatchKind.BLOCK_ALL_NAMED_SENDERS &&
        explanation.kind != RuleMatchKind.FALLBACK

    val container = if (blocked) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val content = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val actionColors = ButtonDefaults.textButtonColors(contentColor = content)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = content,
        ),
    ) {
        Column(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (blocked) Icons.Default.GppBad else Icons.Default.Info,
                    contentDescription = null,
                )
                Text(
                    stringResource(
                        if (blocked) R.string.spam_blocked_title
                        else R.string.spam_in_spam_title,
                    ),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            Spacer(Modifier.height(4.dp))

            when {
                savedContact -> {
                    Text(
                        stringResource(R.string.spam_saved_contact_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                explanation == null -> {
                    Text(
                        stringResource(R.string.spam_explanation_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                blocked -> {
                    Text(
                        stringResource(
                            R.string.spam_blocked_body,
                            ruleMatchKindLabel(explanation.kind),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    explanation.ruleText?.let { rule ->
                        Text(
                            text = "«$rule»",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDirection = TextDirection.Content,
                                textAlign = if (isRtlParagraph(rule)) {
                                    TextAlign.Right
                                } else {
                                    TextAlign.Left
                                },
                            ),
                        )
                    }
                    Text(
                        stringResource(R.string.spam_contacts_note),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }

                else -> {
                    Text(
                        stringResource(R.string.spam_allowed_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.Center,
            ) {
                if (editable) {
                    TextButton(onClick = onEditRule, colors = actionColors) {
                        Text(stringResource(R.string.edit_rule))
                    }
                    TextButton(onClick = onDeleteRule, colors = actionColors) {
                        Text(stringResource(R.string.delete_rule))
                    }
                }
                TextButton(onClick = onNotSpam, colors = actionColors) {
                    Text(stringResource(R.string.not_spam))
                }
            }
        }
    }
}
