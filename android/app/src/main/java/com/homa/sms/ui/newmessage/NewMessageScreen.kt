package com.homa.sms.ui.newmessage

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.homa.sms.R
import com.homa.sms.ui.common.ContactAvatar
import com.homa.sms.ui.common.MessageComposerField
import com.homa.sms.ui.common.UnderlinedTextField
import com.homa.sms.util.AppPermissions
import com.homa.sms.util.ContactEntry
import com.homa.sms.util.PermissionGroup
import com.homa.sms.util.SimInfo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(
    initialAddress: String? = null,
    initialAddresses: List<String> = emptyList(),
    initialBody: String? = null,
    onBack: () -> Unit,
    /** Opens the single chosen recipient's existing conversation. */
    onOpenConversation: (String) -> Unit = {},
    onSent: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val addresses = (initialAddresses + listOfNotNull(initialAddress))
        .filter { it.isNotBlank() }
    val viewModel: NewMessageViewModel = viewModel(
        key = "new-${initialBody.orEmpty().hashCode()}-${addresses.joinToString()}",
        factory = viewModelFactory {
            initializer {
                NewMessageViewModel(
                    application = application,
                    initialBody = initialBody.orEmpty(),
                    initialAddresses = addresses,
                )
            }
        },
    )

    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val body by viewModel.body.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val sims by viewModel.sims.collectAsStateWithLifecycle()
    val selectedSubscriptionId by viewModel.selectedSubscriptionId.collectAsStateWithLifecycle()
    val existingConversation by viewModel.existingConversation.collectAsStateWithLifecycle()
    val typedNumber = query.trim().takeIf { it.any(Char::isDigit) }

    // The contacts provider returns nothing without READ_CONTACTS, so the page
    // shows an explicit card instead of a misleading "no contacts found" state.
    var contactsGranted by remember {
        mutableStateOf(AppPermissions.isGranted(context, PermissionGroup.CONTACTS))
    }
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        val granted = AppPermissions.isGranted(context, PermissionGroup.CONTACTS)
        contactsGranted = granted
        if (granted) viewModel.refreshContacts()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = AppPermissions.isGranted(context, PermissionGroup.CONTACTS)
                if (granted != contactsGranted) {
                    contactsGranted = granted
                    if (granted) viewModel.refreshContacts()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_message)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    // Composing happens here; this is only a way back to the
                    // history of the person being written to.
                    existingConversation?.let { address ->
                        IconButton(onClick = { onOpenConversation(address) }) {
                            Icon(
                                Icons.Default.Chat,
                                contentDescription = stringResource(R.string.open_conversation),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        // The bottom inset is left to the composer below: applying the whole
        // Scaffold padding and imePadding here stacked the navigation-bar and
        // keyboard heights into an empty band above the keyboard.
        Column(
            modifier = Modifier
                .padding(
                    start = padding.calculateStartPadding(LocalLayoutDirection.current),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(LocalLayoutDirection.current),
                )
                .fillMaxSize(),
        ) {
            if (selected.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    selected.forEach { contact ->
                        InputChip(
                            selected = true,
                            onClick = { viewModel.remove(contact.number) },
                            label = {
                                Text(
                                    contact.name.takeIf { it != contact.number }
                                        ?: contact.number,
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.remove_recipient),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
                if (selected.size > 1) {
                    Text(
                        stringResource(R.string.separate_sms_note),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            UnderlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = stringResource(R.string.search_contacts),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onImeAction = {
                    if (typedNumber != null) viewModel.addTypedNumber()
                },
            )

            // The composer floats over the contact list: its fill is
            // translucent, so rows scroll behind it instead of stopping at a
            // hard card, and the list reserves the composer's measured height
            // so the last contact can still be scrolled clear of it.
            var composerHeight by remember { mutableIntStateOf(0) }
            val composerInset = with(LocalDensity.current) { composerHeight.toDp() } + 24.dp
            val listState = rememberLazyListState()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = composerInset),
                ) {
                    if (typedNumber != null) {
                        item(contentType = "typed-number") {
                            RecipientRow(onClick = { viewModel.addTypedNumber() }) {
                                Box(
                                    modifier = Modifier.size(40.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                }
                                Column {
                                    Text(stringResource(R.string.send_to_number, typedNumber))
                                    Text(
                                        stringResource(R.string.add_recipient_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    items(
                        items = results,
                        key = { it.number },
                        contentType = { "contact" },
                    ) { contact ->
                        ContactRow(
                            contact = contact,
                            onClick = { viewModel.addContact(contact) },
                        )
                    }
                    if (loaded && results.isEmpty() && typedNumber == null) {
                        item(contentType = "contacts-permission") {
                            if (contactsGranted) {
                                Text(
                                    stringResource(R.string.no_contacts_found),
                                    modifier = Modifier.padding(24.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                ContactsPermissionCard(
                                    onGrant = {
                                        contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    },
                                    onOpenSettings = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                .apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .onSizeChanged { composerHeight = it.height },
                ) {
                    MessageComposerField(
                        value = body,
                        onValueChange = viewModel::setBody,
                        onSend = { viewModel.send(onSent) },
                        sendEnabled = body.isNotBlank() && selected.isNotEmpty() && !sending,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            .copy(alpha = COMPOSER_FILL_ALPHA),
                        placeholder = stringResource(R.string.type_message),
                        maxLines = 4,
                        // Same control as the conversation composer, so a message
                        // started here goes out on a SIM the user chose rather
                        // than silently through the system default one. Inside
                        // the pill: alone in the row above it, the chip left an
                        // empty full-width band that read as a card over the list.
                        inlineTrailingContent = if (sims.size > 1) {
                            {
                                SimSelector(
                                    sims = sims,
                                    selectedSubscriptionId = selectedSubscriptionId,
                                    onSelect = viewModel::selectSubscription,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

/**
 * Opacity of the floating composer: enough to keep the typed text legible over
 * the contact rows scrolling behind it, translucent enough that they show
 * through.
 */
private const val COMPOSER_FILL_ALPHA = 0.92f

/**
 * The SIM the message is sent on. Only shown with more than one active SIM;
 * with one (or none, when READ_PHONE_STATE is denied) there is nothing to
 * choose and the default subscription is used.
 */
@Composable
private fun SimSelector(
    sims: List<SimInfo>,
    selectedSubscriptionId: Int?,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { open = true },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
        ) {
            val label = sims.firstOrNull { it.subscriptionId == selectedSubscriptionId }?.label
                ?: stringResource(R.string.sim_slot)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sims.forEach { sim ->
                DropdownMenuItem(
                    text = { Text(sim.label) },
                    onClick = {
                        onSelect(sim.subscriptionId)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ContactsPermissionCard(
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.contacts_permission_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.contacts_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onGrant) {
                    Text(stringResource(R.string.contacts_permission_grant))
                }
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.open_app_settings))
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactEntry,
    onClick: () -> Unit,
) {
    RecipientRow(onClick = onClick) {
        ContactAvatar(
            address = contact.number,
            label = contact.name,
            size = 40.dp,
        )
        Column {
            Text(contact.name, style = MaterialTheme.typography.bodyLarge)
            if (contact.name != contact.number) {
                Text(
                    contact.number,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * One pickable recipient: a plain row rather than a Material `ListItem`. The
 * list is composed while the page is still sliding in, and the first use of
 * `ListItem` (its interaction source, colors, shapes and elevation) has to load
 * and compile a lot of Material code on the main thread, which froze that
 * slide for a few hundred milliseconds. The row is built like the conversation
 * rows are, so it also lines up with them.
 */
@Composable
private fun RecipientRow(
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
