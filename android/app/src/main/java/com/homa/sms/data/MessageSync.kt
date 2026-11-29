package com.homa.sms.data

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uniffi.homa_core.FilterVerdict

/**
 * Mirrors the Telephony SMS provider into Room.
 *
 * The provider is the source of truth for message content and thread IDs.
 * Room keeps a local copy plus Homa-only metadata (`isSpam`, thread flags) so
 * the UI still works when the app loses the default-SMS role. A sync reconciles
 * the two: changed rows are updated, new rows inserted, and rows whose provider
 * message disappeared are removed.
 *
 * Reading the whole provider is the expensive part, so a sync first compares a
 * cheap provider fingerprint (row count + highest `_id`) with the one recorded
 * by the last full sync. When nothing changed and no rule rescore is pending,
 * the reconciliation is skipped. A full pass still runs at least once a day to
 * pick up any drift (for example read flags changed outside Homa).
 */
object MessageSync {

    private const val TAG = "MessageSync"
    private const val DEBOUNCE_MS = 400L
    private const val REQUEST_COOLDOWN_MS = 1_500L
    private const val PREFS_NAME = "homa_sync"
    private const val KEY_RULES_FINGERPRINT = "rules_fingerprint"
    private const val KEY_PROVIDER_COUNT = "provider_count"
    private const val KEY_PROVIDER_MAX_ID = "provider_max_id"
    private const val KEY_LAST_FULL_SYNC_AT = "last_full_sync_at"
    private const val FULL_SYNC_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var started = false

    @Volatile
    private var scheduled: Job? = null

    @Volatile
    private var requestJob: Job? = null
    private var lastRequestAt = 0L

    /** Registers the provider observer and runs the first import. Idempotent. */
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        try {
            app.contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        schedule(app)
                    }
                },
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Could not observe the SMS provider", t)
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            requestSync(app)
        }
    }

    /**
     * Requests a sync if one is not already running. Startup, permission
     * grants, and screen creation can all ask for the same first import; they
     * must not queue several full reconciliations back-to-back.
     */
    fun requestSync(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            val now = SystemClock.elapsedRealtime()
            if (requestJob?.isActive == true || now - lastRequestAt < REQUEST_COOLDOWN_MS) {
                return
            }
            lastRequestAt = now
            requestJob = scope.launch {
                try {
                    sync(app)
                } finally {
                    synchronized(this@MessageSync) { requestJob = null }
                }
            }
        }
    }

    /** Suspending sync used by ViewModels that want to await completion. */
    suspend fun sync(context: Context) {
        mutex.withLock {
            try {
                syncLocked(context.applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "SMS sync failed", t)
            }
        }
    }

    private fun schedule(context: Context) {
        scheduled?.cancel()
        scheduled = scope.launch {
            delay(DEBOUNCE_MS)
            sync(context)
        }
    }

    private suspend fun syncLocked(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rulesFingerprint = ConfigPaths.rulesFingerprint(context)
        // The key covers both the rules file and the classifier version, so an
        // app update that changes verdict logic also re-evaluates history.
        val rescoreKey = rulesFingerprint?.let { "$it#${SmsClassifier.CLASSIFIER_VERSION}" }
        val rescoreNeeded = rescoreKey != null &&
            prefs.getString(KEY_RULES_FINGERPRINT, null) != rescoreKey

        if (!rescoreNeeded && isProviderUnchanged(context, prefs)) {
            Log.d(TAG, "SMS provider unchanged; skipping full reconciliation")
            return
        }

        val rows = queryProvider(context) ?: return
        val db = HomaDatabase.get(context)
        val dao = db.messageDao()
        val threadDao = db.threadDao()
        val classifier = SmsClassifier(context)

        db.withTransaction {
            // Load the local mirror once. The previous implementation did two
            // queries per provider row, which made a 9k-message import spend
            // most of its time in SQLite round-trips.
            val localMessages = dao.allMessages()
            val byProviderId = HashMap<Long, MessageEntity>(localMessages.size)
            val byFingerprint = HashMap<String, MessageEntity>(localMessages.size)
            localMessages.forEach { message ->
                message.providerId?.let { byProviderId[it] = message }
                message.fingerprint?.let { byFingerprint[it] = message }
            }

            val seenProviderIds = HashSet<Long>(rows.size)
            val latestThreadAddress = HashMap<Long, Pair<Long, String>>(rows.size)
            val newIncomingThreads = HashSet<Long>()
            // New rows are collected and evaluated in one batch after the loop;
            // until then these sets stand in for the maps so a duplicated
            // provider row is still folded.
            val newRows = ArrayList<ProviderSms>()
            val pendingProviderIds = HashSet<Long>()
            val pendingFingerprints = HashSet<String>()

            for (row in rows) {
                seenProviderIds += row.id
                val incoming = row.type == Telephony.Sms.MESSAGE_TYPE_INBOX
                val status = statusFor(row.type)
                val fingerprint = MessageFingerprint.of(row.address, row.body, row.date, incoming)
                val existing = byProviderId[row.id] ?: byFingerprint[fingerprint]

                if (existing == null) {
                    if (row.id in pendingProviderIds || fingerprint in pendingFingerprints) {
                        // The same provider message appears twice in this import.
                        // Keep the first copy; the fingerprint index allows one.
                    } else {
                        if (incoming && row.threadId > 0) newIncomingThreads += row.threadId
                        newRows += row
                        pendingProviderIds += row.id
                        pendingFingerprints += fingerprint
                    }
                } else {
                    // The provider only records SENT; keep our delivery/failure state.
                    val preserveLocal = status == MessageStatus.SENT &&
                        (existing.status == MessageStatus.DELIVERED ||
                            existing.status == MessageStatus.FAILED)
                    val mergedStatus = if (preserveLocal) existing.status else status
                    val mergedError = if (preserveLocal) {
                        existing.errorCode ?: row.errorCode
                    } else {
                        row.errorCode
                    }
                    val changed = existing.providerId != row.id ||
                        existing.threadId != row.threadId ||
                        existing.address != row.address ||
                        existing.body != row.body ||
                        existing.timestamp != row.date ||
                        existing.read != row.read ||
                        existing.incoming != incoming ||
                        existing.status != mergedStatus ||
                        existing.subscriptionId != row.subscriptionId ||
                        existing.errorCode != mergedError ||
                        existing.fingerprint != fingerprint
                    if (changed) {
                        dao.updateFromProvider(
                            id = existing.id,
                            providerId = row.id,
                            threadId = row.threadId,
                            address = row.address,
                            body = row.body,
                            timestamp = row.date,
                            read = row.read,
                            incoming = incoming,
                            status = mergedStatus,
                            subscriptionId = row.subscriptionId,
                            errorCode = mergedError,
                            fingerprint = fingerprint,
                        )
                        existing.providerId?.let { oldId ->
                            if (oldId != row.id) byProviderId.remove(oldId)
                        }
                        existing.fingerprint?.let { oldFingerprint ->
                            if (oldFingerprint != fingerprint) byFingerprint.remove(oldFingerprint)
                        }
                        val updated = existing.copy(
                            providerId = row.id,
                            threadId = row.threadId,
                            address = row.address,
                            body = row.body,
                            timestamp = row.date,
                            read = row.read,
                            incoming = incoming,
                            status = mergedStatus,
                            subscriptionId = row.subscriptionId,
                            errorCode = mergedError,
                            fingerprint = fingerprint,
                        )
                        byProviderId[row.id] = updated
                        byFingerprint[fingerprint] = updated
                    }
                }

                if (row.threadId > 0) {
                    val latest = latestThreadAddress[row.threadId]
                    if (latest == null || row.date >= latest.first) {
                        latestThreadAddress[row.threadId] = row.date to row.address
                    }
                }
            }

            if (newRows.isNotEmpty()) {
                // Messages that never went through SmsReceiver (history imported
                // on first run, or an install that is not the default SMS app)
                // are classified here, with the same contact override and
                // fail-open behavior. The Rust core is called once per batch,
                // not once per message.
                val newIncomingRows = newRows.filter {
                    it.type == Telephony.Sms.MESSAGE_TYPE_INBOX
                }
                val verdicts = if (newIncomingRows.isEmpty()) {
                    emptyList()
                } else {
                    classifier.verdicts(newIncomingRows.map { it.address to it.body })
                }
                val junkProviderIds = HashSet<Long>(newIncomingRows.size)
                newIncomingRows.forEachIndexed { index, row ->
                    if (verdicts.getOrElse(index) { FilterVerdict.ALLOW } == FilterVerdict.JUNK) {
                        junkProviderIds += row.id
                    }
                }
                dao.insertAll(
                    newRows.map { row ->
                        val incoming = row.type == Telephony.Sms.MESSAGE_TYPE_INBOX
                        MessageEntity(
                            threadId = row.threadId,
                            address = row.address,
                            body = row.body,
                            timestamp = row.date,
                            isSpam = incoming && row.id in junkProviderIds,
                            incoming = incoming,
                            read = row.read,
                            providerId = row.id,
                            status = statusFor(row.type),
                            subscriptionId = row.subscriptionId,
                            errorCode = row.errorCode,
                            fingerprint = MessageFingerprint.of(
                                row.address,
                                row.body,
                                row.date,
                                incoming,
                            ),
                        )
                    }
                )
            }

            val staleProviderIds = byProviderId.keys.filter { it !in seenProviderIds }
            staleProviderIds.chunked(500).forEach { chunk ->
                dao.deleteByProviderIds(chunk)
            }

            val localThreads = threadDao.allThreads().associateBy { it.threadId }
            for ((threadId, latest) in latestThreadAddress) {
                val existing = localThreads[threadId]
                if (existing == null) {
                    threadDao.insertIgnore(ThreadEntity(threadId = threadId, address = latest.second))
                } else if (existing.address != latest.second) {
                    threadDao.updateAddress(threadId, latest.second)
                }
            }
            // A newly arrived message un-archives its conversation (7.2.7).
            for (threadId in newIncomingThreads) {
                threadDao.setArchived(threadId, false)
            }
            if (rescoreNeeded) {
                rescoreMirroredMessages(dao, classifier, localMessages)
            }
            threadDao.deleteOrphans()
        }

        prefs.edit().apply {
            if (rescoreNeeded) putString(KEY_RULES_FINGERPRINT, rescoreKey)
            putInt(KEY_PROVIDER_COUNT, rows.size)
            putLong(KEY_PROVIDER_MAX_ID, rows.maxOfOrNull { it.id } ?: 0L)
            putLong(KEY_LAST_FULL_SYNC_AT, System.currentTimeMillis())
        }.apply()

        Log.d(TAG, "Synced ${rows.size} provider messages")
    }

    /**
     * Cheap provider fingerprint: row count plus the highest message id. SMS
     * ids only grow, so an insert or delete changes one of the two values.
     */
    private fun providerStats(context: Context): Pair<Int, Long>? {
        return try {
            val uri = Telephony.Sms.CONTENT_URI
            val count = context.contentResolver
                .query(uri, arrayOf(Telephony.Sms._ID), null, null, null)
                ?.use { it.count } ?: return null
            val maxId = context.contentResolver
                .query(uri, arrayOf(Telephony.Sms._ID), null, null, "${Telephony.Sms._ID} DESC")
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
                ?: return null
            count to maxId
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read the SMS provider fingerprint", t)
            null
        }
    }

    private fun isProviderUnchanged(context: Context, prefs: SharedPreferences): Boolean {
        val lastFullSync = prefs.getLong(KEY_LAST_FULL_SYNC_AT, 0L)
        if (lastFullSync == 0L ||
            System.currentTimeMillis() - lastFullSync > FULL_SYNC_INTERVAL_MS
        ) {
            return false
        }
        val stats = providerStats(context) ?: return false
        return stats.first == prefs.getInt(KEY_PROVIDER_COUNT, -1) &&
            stats.second == prefs.getLong(KEY_PROVIDER_MAX_ID, -1L)
    }

    /**
     * Re-applies the current rules to incoming messages that were mirrored
     * before those rules took effect, so newly installed apps, edited rules and
     * a late default-SMS-role grant sort existing spam into the Spam tab.
     * Contact and user decisions are preserved: contacts are always allowed and
     * whitelist/blacklist sender rules made by the user still win.
     */
    private suspend fun rescoreMirroredMessages(
        dao: MessageDao,
        classifier: SmsClassifier,
        localMessages: List<MessageEntity>,
    ) {
        val incoming = localMessages.filter { it.incoming }
        if (incoming.isEmpty()) return
        val verdicts = classifier.verdicts(incoming.map { it.address to it.body })
        var rescored = 0
        incoming.forEachIndexed { index, message ->
            val junk = verdicts.getOrElse(index) { FilterVerdict.ALLOW } == FilterVerdict.JUNK
            if (junk == message.isSpam) return@forEachIndexed
            dao.setSpam(message.id, junk)
            rescored++
        }
        if (rescored > 0) Log.i(TAG, "Re-classified $rescored mirrored messages")
    }

    private fun statusFor(type: Int): String = when (type) {
        Telephony.Sms.MESSAGE_TYPE_SENT -> MessageStatus.SENT
        Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageStatus.FAILED
        Telephony.Sms.MESSAGE_TYPE_OUTBOX,
        Telephony.Sms.MESSAGE_TYPE_QUEUED -> MessageStatus.PENDING
        else -> MessageStatus.RECEIVED
    }

    private fun queryProvider(context: Context): List<ProviderSms>? {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.SUBSCRIPTION_ID,
            Telephony.Sms.ERROR_CODE,
        )

        return try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} ASC",
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addressIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val readIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
                val subscriptionIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.SUBSCRIPTION_ID)
                val errorIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ERROR_CODE)

                val result = ArrayList<ProviderSms>(cursor.count)
                while (cursor.moveToNext()) {
                    val type = cursor.getInt(typeIndex)
                    if (type == Telephony.Sms.MESSAGE_TYPE_DRAFT) continue

                    val address = cursor.getString(addressIndex)?.trim().orEmpty()
                    if (address.isEmpty()) continue

                    result += ProviderSms(
                        id = cursor.getLong(idIndex),
                        threadId = cursor.getLong(threadIndex),
                        address = address,
                        body = cursor.getString(bodyIndex).orEmpty(),
                        date = cursor.getLong(dateIndex),
                        type = type,
                        read = cursor.getInt(readIndex) != 0,
                        subscriptionId = if (cursor.isNull(subscriptionIndex)) {
                            null
                        } else {
                            cursor.getInt(subscriptionIndex)
                        },
                        errorCode = if (cursor.isNull(errorIndex)) null else cursor.getInt(errorIndex),
                    )
                }
                result
            }
        } catch (t: SecurityException) {
            Log.w(TAG, "READ_SMS permission missing; skipping sync", t)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "Could not query the SMS provider", t)
            null
        }
    }

    private data class ProviderSms(
        val id: Long,
        val threadId: Long,
        val address: String,
        val body: String,
        val date: Long,
        val type: Int,
        val read: Boolean,
        val subscriptionId: Int?,
        val errorCode: Int?,
    )
}
