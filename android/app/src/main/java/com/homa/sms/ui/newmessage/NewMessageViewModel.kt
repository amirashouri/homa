package com.homa.sms.ui.newmessage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homa.sms.data.DraftStore
import com.homa.sms.data.MessageRepository
import com.homa.sms.util.ContactEntry
import com.homa.sms.util.ContactPicker
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.SimInfo
import com.homa.sms.util.SimUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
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
    private val _body = MutableStateFlow(initialBody)
    private val _sending = MutableStateFlow(false)
    private val _loaded = MutableStateFlow(false)
    private val _subscriptionId = MutableStateFlow<Int?>(null)
    private val _sims = MutableStateFlow<List<SimInfo>>(emptyList())

    /** Debounced draft write; serialized on the IO dispatcher. */
    private var draftSaveJob: Job? = null

    /** Set once the message was handed to the repository, so [onCleared] does not re-save it. */
    private var sent = false

    /** Bumped when the contacts permission is granted, so the search reruns
     *  even though the query itself did not change. */
    private val _contactsRevision = MutableStateFlow(0)

    val query: StateFlow<String> = _query
    val selected: StateFlow<List<ContactEntry>> = _selected
    val body: StateFlow<String> = _body
    val sending: StateFlow<Boolean> = _sending

    /** The SIM the message goes out on; empty until READ_PHONE_STATE allows a
     *  lookup, in which case the page hides the selector and [send] falls back
     *  to the system default subscription. */
    val sims: StateFlow<List<SimInfo>> = _sims
    val selectedSubscriptionId: StateFlow<Int?> = _subscriptionId

    /**
     * The chosen recipient's existing conversation, when exactly one recipient
     * is selected and it already has messages. Composing stays on this page;
     * this only enables a shortcut to the thread, so history is one tap away.
     */
    val existingConversation: StateFlow<String?> = _selected
        .map { it.singleOrNull()?.number }
        .mapLatest { number ->
            number?.takeIf { runCatching { repository.hasConversation(it) }.getOrDefault(false) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether the contact provider has been read once, so the page does not
     *  flash "no contacts found" while the first read is still in flight. */
    val loaded: StateFlow<Boolean> = _loaded

    val results: StateFlow<List<ContactEntry>> = combine(_query, _contactsRevision) { query, _ -> query }
        // The page opens on the unfiltered list; debouncing that first query
        // only delays the rows the page slides in with. Typing stays debounced.
        .debounce { if (it.isEmpty()) 0L else TYPING_DEBOUNCE_MS }
        .mapLatest { ContactPicker.search(app, it) }
        .onEach { _loaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // The screen is composed as part of the page transition, so anything
        // that talks to the contacts or telephony providers has to stay off the
        // main thread: a cold subscription lookup there stalls the animation.
        viewModelScope.launch(Dispatchers.IO) {
            if (initialBody.isBlank()) {
                // Reading prefs on the main thread loads and parses the file.
                val saved = DraftStore.load(app, DRAFT_KEY)
                if (saved.isNotEmpty() && _body.value.isEmpty()) _body.value = saved
            }
            val sims = SimUtils.active(app)
            _sims.value = sims
            _subscriptionId.value = SimUtils.defaultSubscriptionId(app)
                ?: sims.firstOrNull()?.subscriptionId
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

    /** Forces a new contact lookup, e.g. right after READ_CONTACTS is granted. */
    fun refreshContacts() {
        _contactsRevision.value += 1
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

    fun selectSubscription(subscriptionId: Int) {
        _subscriptionId.value = subscriptionId
    }

    fun setBody(value: String) {
        if (_body.value == value) return
        _body.value = value
        // A draft write used to happen on every keystroke. Coalesce a burst of
        // typing into one write; the last edit is flushed when the screen goes.
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(DRAFT_SAVE_DEBOUNCE_MS)
            DraftStore.save(app, DRAFT_KEY, value)
        }
    }

    fun send(onSent: (List<String>) -> Unit) {
        val text = _body.value.trim()
        val targets = _selected.value
        if (text.isEmpty() || targets.isEmpty() || _sending.value) return
        _sending.value = true
        viewModelScope.launch {
            try {
                val subscriptionId = _subscriptionId.value
                draftSaveJob?.cancel()
                withContext(Dispatchers.IO) {
                    targets.forEach { target ->
                        repository.send(target.number, text, subscriptionId)
                    }
                    // Clear after the debounced save can no longer resurrect it.
                    DraftStore.clear(app, DRAFT_KEY)
                }
                sent = true
                onSent(targets.map { it.number })
            } finally {
                _sending.value = false
            }
        }
    }

    /**
     * A keystroke typed in the last debounce window would otherwise be lost.
     * [DraftStore.save] only mutates memory and schedules the disk write, so
     * this is cheap even on the main thread.
     */
    override fun onCleared() {
        draftSaveJob?.cancel()
        if (!sent) DraftStore.save(app, DRAFT_KEY, _body.value)
        super.onCleared()
    }

    private companion object {
        const val DRAFT_KEY = "__new_message__"

        /** How long a keystroke waits before the contact search runs. */
        const val TYPING_DEBOUNCE_MS = 150L

        /** How long typing pauses before a draft is written. */
        const val DRAFT_SAVE_DEBOUNCE_MS = 400L
    }
}
