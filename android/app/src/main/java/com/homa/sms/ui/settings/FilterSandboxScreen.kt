package com.homa.sms.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.homa.sms.R
import com.homa.sms.data.ConfigPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterExplanation
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.RuleMatchKind
import uniffi.homa_core.explainSms

/**
 * On-device filter sandbox (7.6.7), mirroring the iOS TestFilterView but also
 * reporting which rule decided the verdict. Evaluation goes through the same
 * Rust `explain_sms` used by the receive path, so results always match.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSandboxScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var sender by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var explanation by remember { mutableStateOf<FilterExplanation?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var evaluating by remember { mutableStateOf(false) }

    fun evaluate() {
        if (evaluating) return
        evaluating = true
        explanation = null
        errorMessage = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    explainSms(ConfigPaths.configPath(context), sender, body)
                }
            }
            evaluating = false
            outcome.onSuccess { explanation = it }
                .onFailure {
                    errorMessage = resources.getString(
                        R.string.sandbox_error,
                        it.message.orEmpty(),
                    )
                }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.filter_sandbox)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                stringResource(R.string.sandbox_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = sender,
                onValueChange = { sender = it },
                label = { Text(stringResource(R.string.sandbox_sender)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(stringResource(R.string.sandbox_body)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = ::evaluate,
                enabled = !evaluating && (sender.isNotBlank() || body.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.evaluate))
            }

            Spacer(Modifier.height(16.dp))

            explanation?.let { result ->
                ResultCard(result)
            }

            errorMessage?.let { message ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        message,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultCard(result: FilterExplanation) {
    val blocked = result.verdict == FilterVerdict.JUNK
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

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (blocked) Icons.Default.GppBad else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = content,
                )
                Text(
                    stringResource(
                        if (blocked) R.string.sandbox_verdict_junk
                        else R.string.sandbox_verdict_allow,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = content,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.sandbox_matched_rule, ruleKindLabel(result.kind)),
                style = MaterialTheme.typography.bodyMedium,
                color = content,
            )
            if (result.ruleText != null) {
                Text(
                    "«${result.ruleText}»",
                    style = MaterialTheme.typography.bodyLarge,
                    color = content,
                )
            }
            if (result.kind == RuleMatchKind.FALLBACK) {
                Text(
                    stringResource(R.string.sandbox_fallback_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.sandbox_on_device_note),
                style = MaterialTheme.typography.labelSmall,
                color = content,
            )
        }
    }
}

@Composable
private fun ruleKindLabel(kind: RuleMatchKind): String = stringResource(
    when (kind) {
        RuleMatchKind.WHITELIST_SENDER -> R.string.sandbox_kind_whitelist_sender
        RuleMatchKind.WHITELIST_CONTENT -> R.string.sandbox_kind_whitelist_content
        RuleMatchKind.BLOCK_ALL_NAMED_SENDERS -> R.string.sandbox_kind_named_senders
        RuleMatchKind.BLACKLIST_SENDER -> R.string.sandbox_kind_blacklist_sender
        RuleMatchKind.BLACKLIST_CONTENT -> R.string.sandbox_kind_blacklist_content
        RuleMatchKind.FALLBACK -> R.string.sandbox_kind_fallback
    },
)
