package com.homa.sms.debug

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.homa.sms.MainActivity
import com.homa.sms.R
import com.homa.sms.data.ImportProgress
import com.homa.sms.data.IncomingSms
import com.homa.sms.data.MessageRepository
import com.homa.sms.data.RulesRepository
import com.homa.sms.ui.conversations.ImportProgressCard
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.DefaultSms
import com.homa.sms.util.PermissionGroup
import com.homa.sms.util.SenderAddress
import com.homa.sms.util.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterVerdict

private data class LabResult(
    val sender: String,
    val verdict: FilterVerdict,
    val stored: Boolean,
    val notified: Boolean,
    val prefix: String?,
)

/**
 * Debug-only console for fake SMS injection. Every message goes through
 * [IncomingSms], the same classifier/repository/notification path as
 * `SMS_DELIVER`, but no PDU is created and nothing leaves the device.
 *
 * Opened from the flask button on Homa's screens, so [onBack] returns to the
 * app rather than leaving the task.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsTestLabScreen(
    initialSender: String,
    initialBody: String,
    autoInject: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var sender by rememberSaveable { mutableStateOf(initialSender) }
    var body by rememberSaveable { mutableStateOf(initialBody) }
    var busy by remember { mutableStateOf(false) }
    var autoConsumed by rememberSaveable { mutableStateOf(false) }
    var previewProgress by remember { mutableStateOf<ImportProgress?>(null) }
    var previewRunning by remember { mutableStateOf(false) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val results = remember { mutableStateListOf<LabResult>() }

    // Re-read role/permission state when the user comes back from Settings.
    var statusKey by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) statusKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isDefault = remember(statusKey) { DefaultSms.isDefault(context) }
    val smsGranted = remember(statusKey) {
        AppPermissions.isGranted(context, PermissionGroup.SMS)
    }
    val notificationsGranted = remember(statusKey) {
        AppPermissions.isGranted(context, PermissionGroup.NOTIFICATIONS)
    }

    var isContact by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(sender, statusKey) {
        isContact = if (sender.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { ContactUtils.isSavedContact(context, sender) }
                    .getOrDefault(false)
            }
        }
    }

    val prefix = remember(sender) { SenderAddress.similarPrefix(sender) }

    fun inject(sms: TestSms, notify: Boolean = true) {
        if (busy) return
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    IncomingSms.handle(
                        context = context,
                        sender = sms.sender,
                        body = sms.body,
                        timestamp = System.currentTimeMillis(),
                        notify = notify,
                    )
                }
            }
            busy = false
            val error = outcome.exceptionOrNull()
            val result = outcome.getOrNull()
            if (error != null) {
                snackbar.showSnackbar("Injection failed: ${error.message ?: error.javaClass.simpleName}")
                return@launch
            }
            if (result == null) {
                snackbar.showSnackbar("Blank sender; nothing injected")
                return@launch
            }
            results.add(
                0,
                LabResult(
                    sender = sms.sender,
                    verdict = result.verdict,
                    stored = result.stored,
                    notified = result.notified,
                    prefix = SenderAddress.similarPrefix(sms.sender),
                ),
            )
        }
    }

    fun seedRotating() {
        if (busy) return
        busy = true
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    resetDemoRules(context)
                    MessageRepository(context).deleteConversations(TestSmsScenarios.allAddresses)
                    val scenarios = TestSmsScenarios.rotatingShortcodes
                    val base = System.currentTimeMillis()
                    scenarios.forEachIndexed { index, sms ->
                        IncomingSms.handle(
                            context = context,
                            sender = sms.sender,
                            body = sms.body,
                            // Keep the four conversations in a stable order.
                            timestamp = base - (scenarios.size - index) * 1_000L,
                            notify = false,
                        )
                    }
                }.exceptionOrNull()
            }
            busy = false
            results.clear()
            if (error != null) {
                snackbar.showSnackbar("Seed failed: ${error.message ?: error.javaClass.simpleName}")
            } else {
                snackbar.showSnackbar(
                    "Seeded ${TestSmsScenarios.rotatingShortcodes.size} conversations. " +
                        "Block one in Homa to test the similar-sender offer.",
                )
            }
        }
    }

    fun resetDemo() {
        if (busy) return
        busy = true
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    resetDemoRules(context)
                    MessageRepository(context).deleteConversations(TestSmsScenarios.allAddresses)
                }.exceptionOrNull()
            }
            busy = false
            results.clear()
            snackbar.showSnackbar(
                if (error == null) {
                    "Demo messages and rules removed"
                } else {
                    "Reset failed: ${error.message ?: error.javaClass.simpleName}"
                },
            )
        }
    }

    /**
     * Replays the first-import banner with the states the real pass publishes:
     * an indeterminate bar while the provider is read, then counted rows. The
     * real pass only runs on a fresh install, so this is how the card can be
     * looked at on a phone that already holds Homa's history.
     */
    fun previewImportBanner() {
        previewJob?.cancel()
        if (previewRunning) {
            previewRunning = false
            previewProgress = null
            return
        }
        previewRunning = true
        previewJob = scope.launch {
            previewProgress = ImportProgress(total = 0, done = 0)
            delay(900)
            val total = 8_970
            previewProgress = ImportProgress(total = total, done = 0)
            var done = 0
            while (done < total) {
                delay(120)
                done = (done + 420).coerceAtMost(total)
                previewProgress = ImportProgress(total = total, done = done)
            }
            delay(1_200)
            previewProgress = null
            previewRunning = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewJob?.cancel() }
    }

    LaunchedEffect(autoInject, initialSender, initialBody) {
        if (autoInject && !autoConsumed && initialSender.isNotBlank()) {
            autoConsumed = true
            inject(TestSms(initialSender, initialBody))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lab_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Homa",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(
                isDefault = isDefault,
                smsGranted = smsGranted,
                notificationsGranted = notificationsGranted,
                isContact = isContact,
            )

            Text(
                "Fake messages use the same classifier, Room/provider write and " +
                    "notification path as SMS_DELIVER. For the real PDU path, use an " +
                    "emulator: Extended Controls → Phone → Send SMS, or " +
                    "`adb emu sms send 9830001234 \"text\"`.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = sender,
                onValueChange = { sender = it },
                label = { Text("Sender") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Message body") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                when {
                    prefix != null -> "Block-similar prefix: $prefix"
                    sender.isBlank() -> "Enter a sender to see its prefix offer"
                    else -> "No prefix rule offered for this sender"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (prefix != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            Button(
                onClick = { inject(TestSms(sender, body)) },
                enabled = !busy && sender.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inject message")
            }

            HorizontalDivider()

            Text("One-tap scenarios", style = MaterialTheme.typography.titleMedium)

            Button(
                onClick = ::seedRotating,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Reset + seed rotating shortcodes")
            }
            Text(
                "Seeds 9830001234, 9830005678, 9830009999 and 9831119999. " +
                    "Block the first one in Homa and the dialog should preview the other two.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FilledTonalButton(
                onClick = { inject(TestSmsScenarios.otp) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inject OTP from blocked prefix (Allowed)")
            }
            FilledTonalButton(
                onClick = { inject(TestSmsScenarios.ad) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inject ad (Junk)")
            }
            FilledTonalButton(
                onClick = { inject(TestSmsScenarios.bank) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inject bank transaction (Allowed)")
            }
            OutlinedButton(
                onClick = ::resetDemo,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text("Reset demo messages and rules")
            }
            TextButton(
                onClick = {
                    context.startActivity(
                        Intent(context, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
                            )
                        },
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open Homa")
            }

            HorizontalDivider()

            Text("Send path", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = {
                    SmsSender.armDryRun()
                    scope.launch {
                        snackbar.showSnackbar("Dry run armed: the next send skips the carrier")
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Arm dry-run for the next send")
            }
            Text(
                "A send from Homa's New Message page still writes its message row and " +
                    "opens the conversation, but nothing goes to the carrier. The dry run " +
                    "covers one send and expires after two minutes, so it can never swallow " +
                    "a real message; debug builds only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Text("Import banner", style = MaterialTheme.typography.titleMedium)
            previewProgress?.let { progress ->
                ImportProgressCard(progress = progress)
            }
            OutlinedButton(
                onClick = ::previewImportBanner,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (previewRunning) "Hide import banner" else "Replay import banner")
            }
            Text(
                "A fresh install mirrors the whole SMS history in one transaction, so every " +
                    "screen shows this banner above it until the pass commits. This replays the " +
                    "same card, including the reading → counted states and the localized digits, " +
                    "without touching Homa's stored history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Text("Results", style = MaterialTheme.typography.titleMedium)
            if (results.isEmpty()) {
                Text(
                    "Nothing injected in this session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            results.take(MAX_RESULTS).forEach { result ->
                ResultCard(result)
            }
        }
    }
}

@Composable
private fun StatusCard(
    isDefault: Boolean,
    smsGranted: Boolean,
    notificationsGranted: Boolean,
    isContact: Boolean?,
) {
    val ready = isDefault && smsGranted
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (ready) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Test environment", style = MaterialTheme.typography.titleMedium)
            StatusLine("Default SMS app", isDefault)
            StatusLine("SMS permissions", smsGranted)
            StatusLine("Notifications enabled", notificationsGranted)
            isContact?.let { StatusLine("Sender is a saved contact", it) }
            if (!ready) {
                Text(
                    "Without the default role the messages still appear in Homa, " +
                        "but the Telephony provider is not written.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: Boolean) {
    Text(
        "$label: ${if (value) "yes" else "no"}",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun ResultCard(result: LabResult) {
    val junk = result.verdict == FilterVerdict.JUNK
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(result.sender, fontWeight = FontWeight.Medium)
            Text(
                buildString {
                    append(if (junk) "Junk" else "Allowed")
                    append(if (result.stored) " · stored" else " · duplicate")
                    if (result.notified) append(" · notification path")
                    result.prefix?.let { append(" · prefix $it") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (junk) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/** Removes only the exact/prefix rules this lab's scenarios can create. */
private fun resetDemoRules(context: android.content.Context) {
    val rules = RulesRepository(context)
    val config = rules.load()
    rules.save(
        config.copy(
            blacklistSenders = config.blacklistSenders.filterNot {
                it.pattern in TestSmsScenarios.rulePatterns
            },
            whitelistSenders = config.whitelistSenders.filterNot {
                it.pattern in TestSmsScenarios.rulePatterns
            },
        ),
    )
}

private const val MAX_RESULTS = 20
