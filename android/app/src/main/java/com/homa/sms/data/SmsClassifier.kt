package com.homa.sms.data

import android.content.Context
import android.util.Log
import com.homa.sms.util.ContactUtils
import uniffi.homa_core.FilterVerdict
import uniffi.homa_core.evaluateSms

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
 * keeps a one-off history import or rescan cheap.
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

        val key = "$sender\u0000$body"
        verdictCache[key]?.let { cached ->
            return if (cached) FilterVerdict.JUNK else FilterVerdict.ALLOW
        }
        val verdict = try {
            evaluateSms(configPath, sender, body)
        } catch (t: Throwable) {
            // Fail open, but say so: a missing native library, a checksum
            // mismatch or an unreadable rules file would otherwise disable
            // filtering for every message without a trace.
            if (!failureLogged) {
                failureLogged = true
                Log.e(
                    TAG,
                    "Filter evaluation failed; allowing messages. config=$configPath " +
                        "exists=${ConfigPaths.configFile(appContext).exists()}",
                    t,
                )
            }
            FilterVerdict.ALLOW
        }
        if (verdictCache.size < MAX_CACHE_ENTRIES) {
            verdictCache[key] = verdict == FilterVerdict.JUNK
        }
        return verdict
    }

    private fun isSavedContact(sender: String): Boolean {
        contactCache[sender]?.let { return it }
        val saved = runCatching { ContactUtils.isSavedContact(appContext, sender) }
            .getOrDefault(false)
        if (contactCache.size < MAX_CACHE_ENTRIES) contactCache[sender] = saved
        return saved
    }

    companion object {
        private const val TAG = "SmsClassifier"
        private const val MAX_CACHE_ENTRIES = 8_192

        /**
         * Bumped whenever the verdict logic changes. Part of the rescan key so
         * an app update re-evaluates mirrored history instead of leaving it at
         * whatever the previous build decided.
         */
        const val CLASSIFIER_VERSION = 2
    }
}
