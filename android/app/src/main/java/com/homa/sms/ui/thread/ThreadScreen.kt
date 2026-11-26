package com.homa.sms.ui.thread

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.compose.collectAsLazyPagingItems
import com.homa.sms.R
import com.homa.sms.ui.common.DayHeader
import com.homa.sms.ui.common.Formatters
import com.homa.sms.ui.common.daySectionLabel
import com.homa.sms.util.ContactUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    threadId: Long? = null,
    address: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val viewModel: ThreadViewModel = viewModel(
        key = "thread-${threadId ?: 0L}-${address.orEmpty()}",
        factory = viewModelFactory {
            initializer {
                ThreadViewModel(
                    application = application,
                    initialThreadId = threadId,
                    initialAddress = address,
                )
            }
        },
    )

    val messages = viewModel.messages.collectAsLazyPagingItems()
    val recipient by viewModel.recipient.collectAsState()
    var draft by remember { mutableStateOf("") }

    val recipientLabel = ContactUtils.displayName(context, recipient) ?: recipient

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipientLabel) },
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
        Column(Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                reverseLayout = true,
            ) {
                items(count = messages.itemCount) { index ->
                    val message = messages[index]
                    if (message != null) {
                        val older = if (index + 1 < messages.itemCount) {
                            messages.peek(index + 1)
                        } else {
                            null
                        }
                        val startsDay = older == null ||
                            !Formatters.isSameDay(older.timestamp, message.timestamp)
                        Column {
                            if (startsDay) {
                                DayHeader(daySectionLabel(message.timestamp))
                            }
                            MessageBubble(message)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp).navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.type_message)) },
                    maxLines = 4,
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        val text = draft.trim()
                        if (text.isNotEmpty() && recipient.isNotBlank()) {
                            viewModel.send(text)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank() && recipient.isNotBlank(),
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
