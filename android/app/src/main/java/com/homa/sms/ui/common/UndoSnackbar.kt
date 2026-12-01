package com.homa.sms.ui.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult

/**
 * Shows an undo snackbar and suspends until it is dismissed or undone.
 *
 * Material3 defaults the duration to [SnackbarDuration.Indefinite] as soon as
 * an [SnackbarHostState.showSnackbar] call has an action label, so an undo
 * snackbar without an explicit duration never leaves the screen (and, for a
 * deferred delete, keeps offering an Undo that no longer has anything to undo).
 * [SnackbarDuration.Short] is 4 s, the same window as `UNDO_WINDOW_MS` in
 * `ConversationsViewModel` and `ThreadViewModel`; change them together.
 */
suspend fun SnackbarHostState.showUndoSnackbar(
    message: String,
    actionLabel: String,
): SnackbarResult = showSnackbar(
    message = message,
    actionLabel = actionLabel,
    withDismissAction = false,
    duration = SnackbarDuration.Short,
)
