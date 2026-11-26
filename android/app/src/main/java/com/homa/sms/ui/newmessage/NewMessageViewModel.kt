package com.homa.sms.ui.newmessage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homa.sms.data.DraftStore
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.ContactEntry
import com.homa.sms.util.ContactPicker
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.SimUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NewMessageViewModel(
    application: Application,
    initialBody: String,
    initialAddresses: List<String>,
) : AndroidViewModel(application) {

    private val repository = MessageRepository(application)
    private val app = application
    private val _query = MutableStateFlow("")
    private val _selected = MutableStateFlow<List<ContactEntry>>(emptyList())
    private val _body = MutableStateFlow(
        initialBody.ifBlank { DraftStore.load(app, DRAFT_KEY) }
    )
    private val _sending = MutableStateFlow(false)

    val query: StateFlow<String> = _query
    val selected: StateFlow<List<ContactEntry>> = _selected
    val body: StateFlow<String> = _body
    val sending: StateFlow<Boolean> = _sending

    val results: StateFlow<List<ContactEntry>> = _query
        .debounce(150)
        .mapLatest { ContactPicker.search(app, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscriptionId: Int? = SimUtils.defaultSubscriptionId(app)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val entries = initialAddresses
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { ContactPicker.normalizeForCompare(it) }
                .map { number ->
                    ContactEntry(
                        name = ContactUtils.displayName(app, number) ?: number,
                        number = number,
                    )
                }
            _selected.value = entries
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun addContact(entry: ContactEntry) {
        if (_selected.value.any { ContactPicker.sameNumber(it.number, entry.number) }) return
        _selected.value = _selected.value + entry
        _query.value = ""
    }

    fun addTypedNumber() {
        val number = _query.value.trim()
        if (number.isEmpty()) return
        addContact(ContactEntry(name = number, number = number))
    }

    fun remove(address: String) {
        _selected.value = _selected.value.filterNot {
            ContactPicker.sameNumber(it.number, address)
        }
    }

    fun setBody(value: String) {
        _body.value = value
        DraftStore.save(app, DRAFT_KEY, value)
    }

    fun send(onSent: (List<String>) -> Unit) {
        val text = _body.value.trim()
        val targets = _selected.value
        if (text.isEmpty() || targets.isEmpty() || _sending.value) return
        _sending.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    targets.forEach { target ->
                        repository.send(target.number, text, subscriptionId)
                    }
                }
                DraftStore.clear(app, DRAFT_KEY)
                onSent(targets.map { it.number })
            } finally {
                _sending.value = false
            }
        }
    }

    private companion object {
        const val DRAFT_KEY = "__new_message__"
    }
}
