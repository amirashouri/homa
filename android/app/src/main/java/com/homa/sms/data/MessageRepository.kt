package com.homa.sms.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import androidx.paging.PagingSource
import com.homa.sms.ShareTargets
import com.homa.sms.util.Notifications
import com.homa.sms.util.SmsSendResults
import com.homa.sms.util.SmsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import uniffi.homa_core.FilterVerdict

class MessageRepository(private val context: Context) {

    private val dao = HomaDatabase.get(context).messageDao()
    private val threadDao = HomaDatabase.get(context).threadDao()
    private val scheduledDao = HomaDatabase.get(context).scheduledMessageDao()

    fun pagingConversations(
        isSpam: Boolean?,
        archived: Boolean,
        query: String,
    ): PagingSource<Int, ConversationRow> = dao.pagingConversations(
        isSpam = isSpam,
        archived = if (archived) 1 else 0,
        query = SearchQuery.likePatternOrNull(query),
    )

    fun observeUnreadCount(isSpam: Boolean): Flow<Int> = dao.observeUnreadCount(isSpam)

    fun observeSpamConversationCount(): Flow<Int> = dao.observeSpamConversationCount()

    fun observeSpamBlockedSince(since: Long): Flow<Int> = dao.observeSpamBlockedSince(since)

    fun observeSpamBlockedTotal(): Flow<Int> = dao.observeSpamBlockedTotal()

    fun observeTopSpamSenders(limit: Int): Flow<List<SpamSenderRow>> =
        dao.observeTopSpamSenders(limit)

    fun pagingThread(threadId: Long): PagingSource<Int, MessageEntity> = dao.pagingThread(threadId)

    fun pagingThreadByAddress(address: String): PagingSource<Int, MessageEntity> =
        dao.pagingThreadByAddress(address)

    fun pagingThreadSearch(threadId: Long, query: String): PagingSource<Int, MessageEntity> =
        dao.pagingThreadSearch(threadId, SearchQuery.likePattern(query))

    fun pagingThreadSearchByAddress(address: String, query: String): PagingSource<Int, MessageEntity> =
        dao.pagingThreadSearchByAddress(address, SearchQuery.likePattern(query))

    fun observeThread(address: String): Flow<ThreadEntity?> = threadDao.observeForAddress(address)

    fun observeIsSpam(address: String): Flow<Boolean> =
        dao.observeIsSpam(address).map { it == 1 }

    fun observeLatestFailed(address: String): Flow<MessageEntity?> =
        dao.observeLatestFailed(address)

    suspend fun firstUnreadTimestamp(address: String): Long? = withContext(Dispatchers.IO) {
        dao.firstUnreadTimestamp(address)
    }

    suspend fun syncNow() {
        withContext(Dispatchers.IO) {
            MessageSync.sync(context)
            // Recent conversations feed the direct-share targets; refresh them
            // after the mirror has caught up with the provider.
            runCatching { ShareTargets.publish(context) }
        }
    }

    /**
     * Marks a conversation read locally and in the provider (best effort), and
     * clears an explicit "mark unread" override.
     */
    suspend fun markRead(address: String) = withContext(Dispatchers.IO) {
        dao.setReadForAddress(address, true)
        threadDao.setUnreadOverrideForAddress(address, null)
        updateProviderRead(address, read = true)
        Notifications.onThreadRead(context, address)
    }

    /**
     * Manual "mark unread" survives provider sync via the thread override. The
     * messages and the provider read flags are left alone, so the conversation
     * shows as unread without inflating the unread count.
     */
    suspend fun markUnread(address: String) = withContext(Dispatchers.IO) {
        threadDao.setUnreadOverrideForAddress(address, true)
    }

    suspend fun markAllRead(isSpam: Boolean) = withContext(Dispatchers.IO) {
        dao.markAllRead(isSpam)
        threadDao.clearUnreadOverrides()
        try {
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                ContentValues().apply { put(Telephony.Sms.READ, 1) },
                "${Telephony.Sms.READ} = 0",
                null,
            )
        } catch (_: Exception) {
            // Provider write is best effort; Room already reflects the change.
        }
        if (!isSpam) Notifications.clearAll(context)
    }

    suspend fun setArchived(address: String, threadId: Long, archived: Boolean) =
        withContext(Dispatchers.IO) {
            ensureThread(address, threadId)
            threadDao.setArchivedForAddress(address, archived)
        }

    suspend fun setPinned(address: String, threadId: Long, pinned: Boolean) =
        withContext(Dispatchers.IO) {
            ensureThread(address, threadId)
            threadDao.setPinnedForAddress(address, pinned)
        }

    suspend fun setMuted(address: String, threadId: Long, muted: Boolean) =
        withContext(Dispatchers.IO) {
            ensureThread(address, threadId)
            threadDao.setMutedForAddress(address, muted)
        }

    suspend fun blockAddress(address: String, threadId: Long) = withContext(Dispatchers.IO) {
        ensureThread(address, threadId)
        threadDao.setBlockedForAddress(address, true)
    }

    suspend fun unblockAddress(address: String) = withContext(Dispatchers.IO) {
        threadDao.setBlockedForAddress(address, false)
    }

    /** Addresses whose whole conversation was blocked from a thread or the list. */
    suspend fun blockedThreadAddresses(): List<String> = withContext(Dispatchers.IO) {
        threadDao.blockedAddresses()
    }

    /** Conversations whose sender starts with [prefix], for block-similar. */
    suspend fun addressesWithPrefix(prefix: String): List<SenderPrefixMatch> =
        withContext(Dispatchers.IO) {
            dao.addressesWithPrefix(escapeLike(prefix))
        }

    /** Escapes SQLite `LIKE` metacharacters so a prefix is matched literally. */
    private fun escapeLike(text: String): String =
        text.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    suspend fun setNotificationSound(address: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            threadDao.setNotificationSoundForAddress(address, enabled)
        }

    suspend fun setNotificationVibration(address: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            threadDao.setNotificationVibrationForAddress(address, enabled)
        }

    suspend fun setNotificationDndOverride(address: String, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            threadDao.setNotificationDndOverrideForAddress(address, enabled)
        }

    suspend fun setStarred(messageId: Long, starred: Boolean) = withContext(Dispatchers.IO) {
        dao.setStarred(messageId, starred)
    }

    /** Deletes one message from the provider (best effort) and from Room. */
    suspend fun deleteMessage(message: MessageEntity) = withContext(Dispatchers.IO) {
        message.providerId?.let { providerId ->
            try {
                context.contentResolver.delete(
                    ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, providerId),
                    null,
                    null,
                )
            } catch (_: Exception) {
                // Keep going: removing the local row still hides it in Homa.
            }
        }
        dao.deleteById(message.id)
    }

    /** Re-sends a failed outgoing message without creating a duplicate row. */
    suspend fun retryMessage(message: MessageEntity): Boolean = withContext(Dispatchers.IO) {
        if (message.incoming) return@withContext false
        dao.updateStatus(message.id, MessageStatus.PENDING, null)
        try {
            val sent = SmsSender.send(
                context = context,
                address = message.address,
                body = message.body,
                messageId = message.id,
                subscriptionId = message.subscriptionId,
            )
            check(sent) { "SMS could not be dispatched" }
        } catch (_: Exception) {
            dao.markFailed(message.id, null)
            return@withContext false
        }
        dao.markSent(message.id)
        if (message.providerId == null) {
            runCatching {
                mirrorSentMessage(
                    localId = message.id,
                    address = message.address,
                    body = message.body,
                    date = message.timestamp,
                    subscriptionId = message.subscriptionId,
                    threadId = message.threadId,
                )
            }
        }
        true
    }

    /** Newest received message, used to explain why a thread is in Spam. */
    suspend fun latestIncoming(address: String): MessageEntity? = withContext(Dispatchers.IO) {
        dao.latestIncoming(address)
    }

    suspend fun setSpamForAddress(address: String, isSpam: Boolean) = withContext(Dispatchers.IO) {
        dao.setSpamForAddress(address, isSpam)
        if (isSpam) {
            Notifications.cancelThread(context, address)
            Notifications.refreshSummary(context)
        }
    }

    suspend fun unspam(address: String) = withContext(Dispatchers.IO) {
        dao.unspamSender(address)
    }

    /** Deletes the conversation's provider rows, then Homa's local copy. */
    suspend fun deleteConversations(addresses: List<String>) = withContext(Dispatchers.IO) {
        if (addresses.isEmpty()) return@withContext
        val providerIds = dao.providerIdsForAddresses(addresses)
        for (providerId in providerIds) {
            try {
                context.contentResolver.delete(
                    ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, providerId),
                    null,
                    null,
                )
            } catch (_: Exception) {
                // Continue: local deletion still hides it from Homa.
            }
        }
        dao.deleteByAddresses(addresses)
        threadDao.deleteForAddresses(addresses)
        addresses.forEach { Notifications.cancelThread(context, it) }
        Notifications.refreshSummary(context)
    }

    suspend fun deleteAll(isSpam: Boolean) = withContext(Dispatchers.IO) {
        deleteConversations(dao.addresses(isSpam))
    }

    suspend fun findThreadId(address: String): Long = withContext(Dispatchers.IO) {
        findThreadIdBlocking(address)
    }

    /**
     * True when Room already has rows for [threadId]. A provider thread id can
     * arrive before the first message of a conversation has been linked, and
     * loading that id would then show an empty thread even though the address
     * has messages.
     */
    suspend fun hasMessagesForThread(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        threadId > 0 && dao.countForThread(threadId) > 0
    }

    /**
     * True when [address] already has messages in the local mirror. Room also
     * holds Homa's junk rows, so this is what decides whether the address has a
     * conversation to open, matching what the thread screen would show.
     */
    suspend fun hasConversation(address: String): Boolean = withContext(Dispatchers.IO) {
        address.isNotBlank() && dao.recentForAddress(address, 1).isNotEmpty()
    }

    suspend fun addressForThread(threadId: Long): String? = withContext(Dispatchers.IO) {
        if (threadId <= 0) return@withContext null
        val fromProvider = try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS),
                "${Telephony.Sms.THREAD_ID}=?",
                arrayOf(threadId.toString()),
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
        fromProvider ?: dao.addressForThread(threadId)
    }

    /**
     * Stores an incoming SMS. Room is written first so a provider failure still
     * leaves the message visible; the provider row is linked afterwards.
     * Returns false when the fingerprint already exists (retried PDU).
     */
    suspend fun insertReceived(
        address: String,
        body: String,
        date: Long,
        verdict: FilterVerdict,
    ): Boolean = withContext(Dispatchers.IO) {
        val junk = verdict == FilterVerdict.JUNK
        val fingerprint = MessageFingerprint.of(address, body, date, incoming = true)
        if (dao.findByFingerprint(fingerprint) != null) return@withContext false

        val threadId = findThreadIdBlocking(address)
        val localId = dao.insert(
            MessageEntity(
                threadId = threadId,
                address = address,
                body = body,
                timestamp = date,
                isSpam = junk,
                incoming = true,
                read = junk,
                status = MessageStatus.RECEIVED,
                fingerprint = fingerprint,
            )
        )
        if (localId == -1L) return@withContext false

        // A new allowed message brings an archived conversation back to the inbox.
        if (!junk) threadDao.setArchivedForAddress(address, false)

        val providerId = insertProviderInbox(address, body, date, junk)
        if (providerId != null) {
            val meta = queryProviderMeta(providerId)
            dao.linkProvider(
                id = localId,
                providerId = providerId,
                threadId = meta?.threadId?.takeIf { it > 0 } ?: threadId,
                subscriptionId = meta?.subscriptionId,
            )
        }
        true
    }

    /**
     * Persists an outgoing message as PENDING, sends it, then records the
     * provider row and marks it SENT/FAILED. Delivery reports arrive in 7.4.6.
     *
     * [onInserted] runs on the IO dispatcher as soon as the row exists, before
     * the radio is touched, so the thread can animate the new bubble in while
     * the message is still being dispatched.
     */
    suspend fun send(
        address: String,
        body: String,
        subscriptionId: Int? = null,
        onInserted: (Long) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        val date = System.currentTimeMillis()
        val fingerprint = MessageFingerprint.of(address, body, date, incoming = false)
        val threadId = findThreadIdBlocking(address)
        val localId = dao.insert(
            MessageEntity(
                threadId = threadId,
                address = address,
                body = body,
                timestamp = date,
                isSpam = false,
                incoming = false,
                read = true,
                status = MessageStatus.PENDING,
                subscriptionId = subscriptionId,
                fingerprint = fingerprint,
            )
        )
        if (localId == -1L) return@withContext -1L
        onInserted(localId)

        try {
            val sent = SmsSender.send(
                context = context,
                address = address,
                body = body,
                messageId = localId,
                subscriptionId = subscriptionId,
            )
            check(sent) { "SMS could not be dispatched" }
        } catch (_: Exception) {
            dao.markFailed(localId, null)
            return@withContext localId
        }
        // The message is with the radio: nothing below may turn it into
        // "Not sent". Mirroring is best effort (the provider may refuse writes).
        dao.markSent(localId)
        runCatching { mirrorSentMessage(localId, address, body, date, subscriptionId, threadId) }
        localId
    }

    /**
     * Applies one part's sent result. A multipart message is divided on the
     * UCS-2 limit and each part reports separately, so the row is only marked
     * FAILED once every part failed; a single bad part used to show "Not sent"
     * for messages that had already reached the recipient. See [SmsSendResults].
     */
    suspend fun recordSentResult(
        messageId: Long,
        partIndex: Int,
        partCount: Int,
        ok: Boolean,
        errorCode: Int?,
    ) = withContext(Dispatchers.IO) {
        when (SmsSendResults.record(messageId, partIndex, partCount, ok)) {
            SmsSendResults.Verdict.SENT -> dao.confirmSent(messageId)
            SmsSendResults.Verdict.FAILED -> dao.markFailed(messageId, errorCode)
            SmsSendResults.Verdict.PENDING -> Unit
        }
    }

    /**
     * Applies a delivery report. The report exists because the message left the
     * device, so it never turns the row into "Not sent"; only a positive report
     * proves delivery.
     */
    suspend fun recordDeliveryResult(messageId: Long, delivered: Boolean) = withContext(Dispatchers.IO) {
        SmsSendResults.clear(messageId)
        if (delivered) dao.markDelivered(messageId) else dao.confirmSent(messageId)
    }

    // ---- Scheduled messages -------------------------------------------------

    fun observeScheduled(address: String): Flow<List<ScheduledMessageEntity>> =
        scheduledDao.observeForAddress(address)

    suspend fun schedule(
        address: String,
        body: String,
        scheduledAt: Long,
        subscriptionId: Int?,
    ): Long = withContext(Dispatchers.IO) {
        scheduledDao.insert(
            ScheduledMessageEntity(
                address = address,
                body = body,
                scheduledAt = scheduledAt,
                subscriptionId = subscriptionId,
            )
        )
    }

    suspend fun scheduled(id: Long): ScheduledMessageEntity? = withContext(Dispatchers.IO) {
        scheduledDao.findById(id)
    }

    suspend fun allScheduled(): List<ScheduledMessageEntity> = withContext(Dispatchers.IO) {
        scheduledDao.all()
    }

    suspend fun deleteScheduled(id: Long) = withContext(Dispatchers.IO) {
        scheduledDao.deleteById(id)
    }

    private suspend fun ensureThread(address: String, threadId: Long) {
        if (threadId <= 0) return
        threadDao.insertIgnore(ThreadEntity(threadId = threadId, address = address))
        threadDao.updateAddress(threadId, address)
    }

    private fun updateProviderRead(address: String, read: Boolean) {
        try {
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                ContentValues().apply { put(Telephony.Sms.READ, if (read) 1 else 0) },
                "${Telephony.Sms.ADDRESS}=?",
                arrayOf(address),
            )
        } catch (_: Exception) {
            // Not the default app (or no write access): Room keeps the state.
        }
    }

    private fun findThreadIdBlocking(address: String): Long {
        if (address.isBlank()) return 0L
        return try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.ADDRESS}=?",
                arrayOf(address),
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    /**
     * Writes the provider row for a message the radio accepted and links it to
     * the local row, so the platform and the conversation list agree.
     */
    private suspend fun mirrorSentMessage(
        localId: Long,
        address: String,
        body: String,
        date: Long,
        subscriptionId: Int?,
        threadId: Long,
    ) {
        val providerId = insertProviderSent(address, body, date, subscriptionId) ?: return
        val meta = queryProviderMeta(providerId)
        dao.linkProvider(
            id = localId,
            providerId = providerId,
            threadId = meta?.threadId?.takeIf { it > 0 } ?: threadId,
            subscriptionId = meta?.subscriptionId,
        )
    }

    /**
     * Writes the message to the Telephony provider and returns its row id.
     *
     * A `null` return means "no provider row", and so does a row id of 0: a
     * device that is not the default SMS app can answer the insert with a
     * no-op instead of throwing, and `providerId` is a unique index, so storing
     * 0 would make every later message collide and abort the receive path
     * before the notification is posted.
     */
    private fun insertProviderInbox(address: String, body: String, date: Long, junk: Boolean): Long? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            put(Telephony.Sms.READ, if (junk) 1 else 0)
            put(Telephony.Sms.SEEN, if (junk) 1 else 0)
        }
        return try {
            context.contentResolver
                .insert(Telephony.Sms.Inbox.CONTENT_URI, values)
                ?.lastPathSegment
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
        } catch (_: Exception) {
            null
        }
    }

    private fun insertProviderSent(
        address: String,
        body: String,
        date: Long,
        subscriptionId: Int?,
    ): Long? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            if (subscriptionId != null) put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
        }
        return try {
            context.contentResolver
                .insert(Telephony.Sms.Sent.CONTENT_URI, values)
                ?.lastPathSegment
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun recentInboxAddresses(): List<String> = withContext(Dispatchers.IO) {
        dao.recentInboxAddresses()
    }

    // ---- Storage, backup & retention (7.6.9) --------------------------------

    suspend fun allMessages(): List<MessageEntity> = withContext(Dispatchers.IO) {
        dao.allMessages()
    }

    suspend fun messageCount(): Int = withContext(Dispatchers.IO) { dao.messageCount() }

    /**
     * Deletes messages older than [retentionDays] from the provider first (the
     * provider is the source of truth, so local-only deletion would be undone
     * by the next sync) and then from Room.
     */
    suspend fun pruneByRetention(retentionDays: Int): Int = withContext(Dispatchers.IO) {
        val cutoff = RetentionPolicy.cutoff(System.currentTimeMillis(), retentionDays)
            ?: return@withContext 0
        try {
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.DATE} < ?",
                arrayOf(cutoff.toString()),
            )
        } catch (_: Exception) {
            // Not the default app: still trim Homa's local mirror. A later sync
            // may re-import provider rows, which is preferable to blocking the
            // whole policy on a provider permission.
        }
        val deleted = dao.deleteOlderThan(cutoff)
        if (deleted > 0) {
            threadDao.deleteOrphans()
            Notifications.refreshSummary(context)
        }
        deleted
    }

    /** Size of the message database (WAL included) plus the rules file. */
    suspend fun storageBytes(): Long = withContext(Dispatchers.IO) {
        val database = context.getDatabasePath("homa_messages.db")
        listOf(
            database,
            java.io.File("${database.path}-wal"),
            java.io.File("${database.path}-shm"),
            ConfigPaths.configFile(context),
        ).filter { it.exists() }.sumOf { it.length() }
    }

    private fun queryProviderMeta(providerId: Long): ProviderMeta? {
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, providerId)
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.SUBSCRIPTION_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                ProviderMeta(
                    threadId = cursor.getLong(0),
                    subscriptionId = if (cursor.isNull(1)) null else cursor.getInt(1),
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private data class ProviderMeta(val threadId: Long, val subscriptionId: Int?)
}
