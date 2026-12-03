package com.homa.sms.data

import android.content.Context
import android.util.Log
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.SavedNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterConfig
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.SmsInput
import uniffi.homa_core.evaluateSmsBatch
import uniffi.homa_core.saveConfig
import java.io.File

/**
 * How a rules edit changes the messages already stored on the device.
 *
 * A rule is not a filter for future messages only: saving it re-scores the
 * whole mirrored history, so one mistyped template can move thousands of
 * messages at once. This is the count shown before the edit is committed.
 */
data class RuleImpact(
    val toSpam: Int,
    val toInbox: Int,
) {
    val total: Int get() = toSpam + toInbox
    val isEmpty: Boolean get() = total == 0
}

/**
 * Counts the incoming messages whose verdict differs between [current] and
 * [candidate].
 *
 * Both configs are written to scratch files because the core evaluates a rules
 * path, and because the real file must keep the old rules until the user
 * confirms. Reading the scratch copies also keeps the preview independent of
 * how far a previous save has got: a quick second edit would otherwise be
 * measured against a stale file while the first save is still in flight.
 *
 * Saved contacts are skipped: they are allowed before the engine runs, so no
 * rule can move them.
 *
 * Fail open: any failure returns an empty impact, which lets the edit apply
 * without a prompt instead of blocking the rules screen.
 */
suspend fun ruleImpact(
    context: Context,
    current: FilterConfig,
    candidate: FilterConfig,
): RuleImpact =
    withContext(Dispatchers.IO) {
        try {
            val messages = HomaDatabase.get(context).messageDao().allMessages()
                .filter { it.incoming }
            if (messages.isEmpty()) return@withContext RuleImpact(0, 0)

            val contacts = savedContactAddresses(context, messages.map { it.address }.distinct())
            val relevant = messages.filter { it.address !in contacts }
            if (relevant.isEmpty()) return@withContext RuleImpact(0, 0)

            val currentFile = File(context.cacheDir, "homa_rules_current.json")
            val candidateFile = File(context.cacheDir, "homa_rules_preview.json")
            try {
                saveConfig(currentFile.absolutePath, current)
                saveConfig(candidateFile.absolutePath, candidate)
                val inputs = relevant.map { SmsInput(it.address, it.body) }
                var toSpam = 0
                var toInbox = 0
                // The core returns one verdict per input; chunking keeps a
                // single very large history from becoming one huge FFI call.
                for (chunk in inputs.chunked(PREVIEW_CHUNK)) {
                    val before = evaluateSmsBatch(currentFile.absolutePath, chunk)
                    val after = evaluateSmsBatch(candidateFile.absolutePath, chunk)
                    for (index in chunk.indices) {
                        val wasJunk = before.getOrElse(index) { FilterVerdict.ALLOW } ==
                            FilterVerdict.JUNK
                        val nowJunk = after.getOrElse(index) { FilterVerdict.ALLOW } ==
                            FilterVerdict.JUNK
                        if (wasJunk == nowJunk) continue
                        if (nowJunk) toSpam++ else toInbox++
                    }
                }
                RuleImpact(toSpam, toInbox)
            } finally {
                currentFile.delete()
                candidateFile.delete()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not preview the rule change", t)
            RuleImpact(0, 0)
        }
    }

/**
 * The subset of [addresses] that would be forced to ALLOW as saved contacts.
 * The digit index rejects almost every sender without touching the contacts
 * provider, exactly like [SmsClassifier].
 */
private fun savedContactAddresses(context: Context, addresses: List<String>): Set<String> {
    val savedNumbers = runCatching { ContactUtils.savedNumberKeys(context) }
        .getOrDefault(emptySet())
    if (savedNumbers.isEmpty()) return emptySet()
    return addresses.filterTo(HashSet()) { address ->
        SavedNumbers.matches(address, savedNumbers) &&
            runCatching { ContactUtils.isSavedContact(context, address) }.getOrDefault(false)
    }
}

private const val TAG = "RuleImpact"
private const val PREVIEW_CHUNK = 1_000
