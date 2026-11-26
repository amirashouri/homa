package com.homa.sms.ui.newmessage

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.homa.sms.R
import com.homa.sms.ui.common.ContactAvatar
import com.homa.sms.util.ContactEntry

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(
    initialAddress: String? = null,
    initialAddresses: List<String> = emptyList(),
    initialBody: String? = null,
    onBack: () -> Unit,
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

    val selected by viewModel.selected.collectAsState()
    val results by viewModel.results.collectAsState()
    val query by viewModel.query.collectAsState()
    val body by viewModel.body.collectAsState()
    val sending by viewModel.sending.collectAsState()
    val typedNumber = query.trim().takeIf { it.any(Char::isDigit) }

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
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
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

            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                placeholder = { Text(stringResource(R.string.search_contacts)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (typedNumber != null) viewModel.addTypedNumber()
                    }
                ),
            )

            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (typedNumber != null) {
                    item(contentType = "typed-number") {
                        ListItem(
                            leadingContent = {
                                Icon(Icons.Default.Add, contentDescription = null)
                            },
                            modifier = Modifier.clickable { viewModel.addTypedNumber() },
                        ) {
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
                        loadPhoto = !listState.isScrollInProgress,
                        onClick = { viewModel.addContact(contact) },
                    )
                }
                if (results.isEmpty() && typedNumber == null) {
                    item {
                        Text(
                            stringResource(R.string.no_contacts_found),
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = body,
                    onValueChange = viewModel::setBody,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.type_message)) },
                    maxLines = 4,
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = { viewModel.send(onSent) },
                    enabled = body.isNotBlank() && selected.isNotEmpty() && !sending,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactEntry,
    loadPhoto: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = {
            ContactAvatar(
                address = contact.number,
                label = contact.name,
                size = 40.dp,
                loadPhoto = loadPhoto,
            )
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Column {
            Text(contact.name)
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
