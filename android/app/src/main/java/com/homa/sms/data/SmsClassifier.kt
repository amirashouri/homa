package com.homa.sms.data

import android.content.Context
import android.util.Log
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.SavedNumbers
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.SmsInput
import uniffi.homa_core.evaluateSms
import uniffi.homa_core.evaluateSmsBatch

/**
 * Single place where Homa decides whether an SMS is junk.
 *
 * Both the `SMS_DELIVER` receiver and the provider sync classify through this
 * class so imported messages and live messages get the same verdicts:
 *
 * 1. A saved contact always wins (only numeric senders are looked up).
 * 2. Otherwise the Rust core evaluates the JSON rules file.
 * 3. Any failure fails open (`ALLOW`) so a legitimate message is never lost.
 *
 * Verdicts and contact lookups are memoized for the instance lifetime, which
 * keeps a one-off history import or rescan cheap. The import also classifies in
 * batches: the UniFFI binding goes through JNA, and one call per message cost
 * more than the filtering itself on a first-run import of several thousand.
 */
class SmsClassifier(context: Context) {

    private val appContext = context.applicationContext
    private val configPath = ConfigPaths.configPath(appContext)
    private val contactCache = HashMap<String, Boolean>()
    private val verdictCache = HashMap<String, Boolean>()

    /** Logged once per instance: fail-open is intentional, silence is not. */
    private var failureLogged = false

    fun isJunk(sender: String, body: String): Boolean = verdict(sender, body) == FilterVerdict.JUNK

    fun verdict(sender: String, body: String): FilterVerdict {
        if (isSavedContact(sender)) return FilterVerdict.ALLOW

        val key = cacheKey(sender, body)
        verdictCache[key]?.let { cached ->
            return if (cached) FilterVerdict.JUNK else FilterVerdict.ALLOW
        }
        val verdict = try {
            evaluateSms(configPath, sender, body)
        } catch (t: Throwable) {
            logFailure(t)
            FilterVerdict.ALLOW
        }
        cacheVerdict(key, verdict)
        return verdict
    }

    /**
     * Classifies a batch of messages, crossing into the Rust core once per
     * chunk instead of once per message. Contacts are still resolved and
     * cached per sender, and a core failure fails open for the whole chunk.
     */
    fun verdicts(messages: List<Pair<String, String>>): List<FilterVerdict> {
        val results = arrayOfNulls<FilterVerdict>(messages.size)
        val queries = LinkedHashMap<String, SmsInput>()
        val indicesByKey = LinkedHashMap<String, MutableList<Int>>()

        messages.forEachIndexed { index, (sender, body) ->
            if (isSavedContact(sender)) {
                results[index] = FilterVerdict.ALLOW
                return@forEachIndexed
            }
            val key = cacheKey(sender, body)
            val cached = verdictCache[key]
            if (cached != null) {
                results[index] = if (cached) FilterVerdict.JUNK else FilterVerdict.ALLOW
                return@forEachIndexed
            }
            if (queries.size >= MAX_BATCH_SIZE && !queries.containsKey(key)) {
                classifyBatch(queries, indicesByKey, results)
                queries.clear()
                indicesByKey.clear()
            }
            queries.getOrPut(key) { SmsInput(sender, body) }
            indicesByKey.getOrPut(key) { mutableListOf() } += index
        }
        classifyBatch(queries, indicesByKey, results)

        return results.map { it ?: FilterVerdict.ALLOW }
    }

    private fun classifyBatch(
        queries: Map<String, SmsInput>,
        indicesByKey: Map<String, List<Int>>,
        results: Array<FilterVerdict?>,
    ) {
        if (queries.isEmpty()) return
        val verdicts = try {
            evaluateSmsBatch(configPath, queries.values.toList())
        } catch (t: Throwable) {
            logFailure(t)
            emptyList()
        }
        queries.keys.forEachIndexed { index, key ->
            // Fail open when the core returns fewer verdicts than asked.
            val verdict = verdicts.getOrElse(index) { FilterVerdict.ALLOW }
            cacheVerdict(key, verdict)
            indicesByKey[key]?.forEach { resultIndex -> results[resultIndex] = verdict }
        }
    }

    private fun cacheKey(sender: String, body: String): String = "$sender\u0000$body"

    private fun cacheVerdict(key: String, verdict: FilterVerdict) {
        if (verdictCache.size < MAX_CACHE_ENTRIES) verdictCache[key] = verdict == FilterVerdict.JUNK
    }

    /**
     * Every saved number, read once per instance. A phone lookup per sender was
     * the single largest cost of a history import (569 distinct senders cost
     * ~7 s on a device), so the contact list is indexed in one pass instead.
     */
    private val savedNumbers: Set<String> by lazy {
        runCatching { ContactUtils.savedNumberKeys(appContext) }.getOrDefault(emptySet())
    }

    private fun isSavedContact(sender: String): Boolean {
        contactCache[sender]?.let { return it }
        val saved = runCatching {
            // The index rejects almost every sender without touching the
            // contacts provider; a candidate is then confirmed with the same
            // phone lookup the platform uses, so the verdict matches it exactly.
            SavedNumbers.matches(sender, savedNumbers) &&
                ContactUtils.isSavedContact(appContext, sender)
        }.getOrDefault(false)
        if (contactCache.size < MAX_CACHE_ENTRIES) contactCache[sender] = saved
        return saved
    }

    private fun logFailure(t: Throwable) {
        if (failureLogged) return
        failureLogged = true
        // Fail open, but say so: a missing native library, a checksum mismatch
        // or an unreadable rules file would otherwise disable filtering for
        // every message without a trace.
        Log.e(
            TAG,
            "Filter evaluation failed; allowing messages. config=$configPath " +
                "exists=${ConfigPaths.configFile(appContext).exists()}",
            t,
        )
    }

    companion object {
        private const val TAG = "SmsClassifier"
        private const val MAX_CACHE_ENTRIES = 8_192
        private const val MAX_BATCH_SIZE = 1_000

        /**
         * Bumped whenever the verdict logic changes. Part of the rescan key so
         * an app update re-evaluates mirrored history instead of leaving it at
         * whatever the previous build decided.
         */
        const val CLASSIFIER_VERSION = 2
    }
}
