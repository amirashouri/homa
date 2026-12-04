package com.homa.sms.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * One clock for a whole list, refreshed on each minute boundary.
 *
 * Conversation rows ask whether their timestamp is today or an older date;
 * reading the system clock inside every row made that a per-row call. Hoisting
 * it here keeps the answer consistent across the list (a row cannot be "today"
 * while its neighbour is not) and re-renders the list when the day rolls over.
 */
@Composable
fun rememberListNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    return now
}
