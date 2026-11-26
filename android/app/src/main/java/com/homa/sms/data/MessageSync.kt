package com.homa.sms.data

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.util.Log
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

/**
 * Mirrors the Telephony SMS provider into Room.
 *
 * The provider is the source of truth for message content and thread IDs.
 * Room keeps a local copy plus Homa-only metadata (`isSpam`, thread flags) so
 * the UI still works when the app loses the default-SMS role. Every sync is a
 * full reconciliation: changed rows are updated, new rows inserted, and rows
 * whose provider message disappeared are removed.
 */
object MessageSync {

    private const val TAG = "MessageSync"
    private const val DEBOUNCE_MS = 400L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var started = false

    @Volatile
    private var scheduled: Job? = null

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
        requestSync(app)
    }

    /** Requests an immediate sync; callers do not wait for it. */
    fun requestSync(context: Context) {
        val app = context.applicationContext
        scope.launch { sync(app) }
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
        val rows = queryProvider(context) ?: return
        val db = HomaDatabase.get(context)
        val dao = db.messageDao()
        val threadDao = db.threadDao()

        db.withTransaction {
            val seenProviderIds = HashSet<Long>(rows.size)
            val latestThreadAddress = HashMap<Long, Pair<Long, String>>(rows.size)
            val newIncomingThreads = HashSet<Long>()

            for (row in rows) {
                seenProviderIds += row.id
                val incoming = row.type == Telephony.Sms.MESSAGE_TYPE_INBOX
                val status = statusFor(row.type)
                val fingerprint = MessageFingerprint.of(row.address, row.body, row.date, incoming)
                val existing = dao.findByProviderId(row.id) ?: dao.findByFingerprint(fingerprint)

                if (existing == null) {
                    if (incoming && row.threadId > 0) newIncomingThreads += row.threadId
                    dao.insert(
                        MessageEntity(
                            threadId = row.threadId,
                            address = row.address,
                            body = row.body,
                            timestamp = row.date,
                            isSpam = false,
                            incoming = incoming,
                            read = row.read,
                            providerId = row.id,
                            status = status,
                            subscriptionId = row.subscriptionId,
                            errorCode = row.errorCode,
                            fingerprint = fingerprint,
                        )
                    )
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
                }

                if (row.threadId > 0) {
                    val latest = latestThreadAddress[row.threadId]
                    if (latest == null || row.date >= latest.first) {
                        latestThreadAddress[row.threadId] = row.date to row.address
                    }
                }
            }

            val staleProviderIds = dao.allProviderIds().filter { it !in seenProviderIds }
            staleProviderIds.chunked(500).forEach { chunk ->
                dao.deleteByProviderIds(chunk)
            }

            for ((threadId, latest) in latestThreadAddress) {
                threadDao.insertIgnore(ThreadEntity(threadId = threadId, address = latest.second))
                threadDao.updateAddress(threadId, latest.second)
            }
            // A newly arrived message un-archives its conversation (7.2.7).
            for (threadId in newIncomingThreads) {
                threadDao.setArchived(threadId, false)
            }
            threadDao.deleteOrphans()
        }

        Log.d(TAG, "Synced ${rows.size} provider messages")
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
