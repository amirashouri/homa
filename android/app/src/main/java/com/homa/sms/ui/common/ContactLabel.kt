package com.homa.sms.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.homa.sms.util.ContactUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The contacts revision collected once by the app shell.
 *
 * Every row that shows a name or photo used to collect
 * [ContactUtils.contactChanges] itself, so one contact edit woke O(rows)
 * collectors at the same time. A screen-level provider gives them all the same
 * value with a single subscription; a null default keeps a standalone preview
 * or test working without the shell.
 */
val LocalContactsVersion = compositionLocalOf<Long?> { null }

@Composable
fun rememberContactsVersion(): Long {
    LocalContactsVersion.current?.let { return it }
    val version by ContactUtils.contactChanges.collectAsStateWithLifecycle()
    return version
}

/**
 * The name to show for a sender address, or the address itself when it is not
 * a saved contact.
 *
 * A cached name is read synchronously so a row renders correctly on its first
 * frame; a miss is resolved off the main thread after a short delay, so a fast
 * scroll does not queue a contacts query per row. [ContactUtils.contactChanges]
 * re-runs the lookup when a contact is added, renamed or deleted while the app
 * is open, which is what keeps the row from showing a stale number until the
 * next cold start.
 */
@Composable
fun rememberContactLabel(address: String): String {
    val context = LocalContext.current
    val contactsVersion = rememberContactsVersion()
    var label by remember(address) {
        mutableStateOf(ContactUtils.cachedDisplayName(address) ?: address)
    }

    LaunchedEffect(address, contactsVersion) {
        val cached = ContactUtils.cachedDisplayName(address)
        if (cached != null) {
            label = cached
            return@LaunchedEffect
        }
        if (!ContactUtils.hasDigitsAndNoLetters(address)) {
            label = address
            return@LaunchedEffect
        }
        // Defer so scrolling stays smooth. The old label stays on screen until
        // the lookup answers, so adding a contact does not flash the number.
        delay(150)
        label = withContext(Dispatchers.IO) {
            ContactUtils.displayName(context, address)
        } ?: address
    }

    return label
}
