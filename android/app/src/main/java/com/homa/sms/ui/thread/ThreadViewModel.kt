package com.homa.sms.ui.thread

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.homa.sms.data.MessageEntity
import com.homa.sms.data.MessageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ThreadViewModel(
    application: Application,
    initialThreadId: Long?,
    initialAddress: String?,
) : AndroidViewModel(application) {

    private val repository = MessageRepository(application)
    private val threadId = MutableStateFlow(initialThreadId ?: 0L)
    private val _recipient = MutableStateFlow(initialAddress.orEmpty())

    val recipient: StateFlow<String> = _recipient

    val messages: Flow<PagingData<MessageEntity>> =
        combine(threadId, _recipient) { id, address -> id to address }
            .distinctUntilChanged()
            .flatMapLatest { (id, address) ->
                Pager(
                    PagingConfig(pageSize = 30, initialLoadSize = 60, enablePlaceholders = false)
                ) {
                    if (id > 0) repository.pagingThread(id)
                    else repository.pagingThreadByAddress(address)
                }.flow
            }
            .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            if (threadId.value <= 0 && _recipient.value.isNotBlank()) {
                val resolved = repository.findThreadId(_recipient.value)
                if (resolved > 0) threadId.value = resolved
            }
            if (_recipient.value.isBlank() && threadId.value > 0) {
                _recipient.value = repository.addressForThread(threadId.value).orEmpty()
            }
            // Opening the conversation marks it read (7.2.2).
            if (_recipient.value.isNotBlank()) {
                repository.markRead(_recipient.value)
            }
        }
    }

    fun send(body: String) {
        val address = _recipient.value
        if (address.isBlank() || body.isBlank()) return
        viewModelScope.launch { repository.send(address, body) }
    }
}
