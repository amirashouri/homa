package com.homa.sms.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * The columns the notification summary needs to order and filter candidates
 * before it loads any message bodies.
 */
data class UnreadMessageHeader(
    val id: Long,
    val address: String,
    val timestamp: Long,
)

@Dao
interface MessageDao {

    /**
     * Conversation list. Thread flags are joined through the latest thread id
     * for the address. [query] is a `LIKE` pattern built by [SearchQuery]; a
     * body match keeps the whole conversation (counts and snippet stay global).
     */
    @Query(
        """
        SELECT m.address AS address,
               (SELECT m2.body FROM messages m2
                WHERE m2.address = m.address
                  AND (:isSpam IS NULL OR m2.isSpam = :isSpam)
                ORDER BY m2.timestamp DESC, m2.id DESC LIMIT 1) AS snippet,
               MAX(m.timestamp) AS timestamp,
               SUM(CASE WHEN m.read = 0 THEN 1 ELSE 0 END) AS unreadCount,
               MAX(m.threadId) AS threadId,
               MAX(m.isSpam) AS isSpam,
               MAX(CASE WHEN t.pinned = 1 THEN 1 ELSE 0 END) AS pinned,
               MAX(CASE WHEN t.archived = 1 THEN 1 ELSE 0 END) AS archived,
               MAX(CASE WHEN t.muted = 1 THEN 1 ELSE 0 END) AS muted,
               MAX(CASE WHEN t.blocked = 1 THEN 1 ELSE 0 END) AS blocked,
               MAX(t.unreadOverride) AS unreadOverride
        FROM messages m
        LEFT JOIN threads t ON t.threadId = m.threadId
        WHERE (:isSpam IS NULL OR m.isSpam = :isSpam)
          AND (
              :query IS NULL
              OR m.address LIKE :query ESCAPE '\'
              OR EXISTS (
                  SELECT 1 FROM messages m3
                  WHERE m3.address = m.address AND m3.body LIKE :query ESCAPE '\'
              )
          )
        GROUP BY m.address
        HAVING MAX(CASE WHEN t.archived = 1 THEN 1 ELSE 0 END) = :archived
        ORDER BY pinned DESC, MAX(m.timestamp) DESC
        """
    )
    fun pagingConversations(
        isSpam: Boolean?,
        archived: Int,
        query: String?,
    ): PagingSource<Int, ConversationRow>

    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY timestamp DESC, id DESC")
    fun pagingThread(threadId: Long): PagingSource<Int, MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE threadId = :threadId")
    suspend fun countForThread(threadId: Long): Int

    @Query("SELECT * FROM messages WHERE address = :address ORDER BY timestamp DESC, id DESC")
    fun pagingThreadByAddress(address: String): PagingSource<Int, MessageEntity>

    @Query(
        "SELECT * FROM messages WHERE threadId = :threadId AND body LIKE :query ESCAPE '\' " +
            "ORDER BY timestamp DESC, id DESC"
    )
    fun pagingThreadSearch(threadId: Long, query: String): PagingSource<Int, MessageEntity>

    @Query(
        "SELECT * FROM messages WHERE address = :address AND body LIKE :query ESCAPE '\' " +
            "ORDER BY timestamp DESC, id DESC"
    )
    fun pagingThreadSearchByAddress(address: String, query: String): PagingSource<Int, MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE read = 0 AND isSpam = :isSpam")
    fun observeUnreadCount(isSpam: Boolean): Flow<Int>

    @Query("SELECT COUNT(DISTINCT address) FROM messages WHERE isSpam = 1")
    fun observeSpamConversationCount(): Flow<Int>

    /**
     * Received spam messages at or after [since], for the Spam tab digest.
     * Outgoing replies keep `isSpam = 1` because [setSpamForAddress] updates a
     * whole conversation, so they are excluded from "blocked" counts.
     */
    @Query(
        "SELECT COUNT(*) FROM messages " +
            "WHERE incoming = 1 AND isSpam = 1 AND timestamp >= :since"
    )
    fun observeSpamBlockedSince(since: Long): Flow<Int>

    /** Every stored received spam message, for the Spam tab digest. */
    @Query("SELECT COUNT(*) FROM messages WHERE incoming = 1 AND isSpam = 1")
    fun observeSpamBlockedTotal(): Flow<Int>

    /**
     * Senders with the most received spam messages. Ties go to the sender whose
     * spam is newest, so rotating shortcodes with equal counts stay useful.
     */
    @Query(
        "SELECT address, COUNT(*) AS count, MAX(threadId) AS threadId " +
            "FROM messages WHERE incoming = 1 AND isSpam = 1 " +
            "GROUP BY address ORDER BY count DESC, MAX(timestamp) DESC LIMIT :limit"
    )
    fun observeTopSpamSenders(limit: Int): Flow<List<SpamSenderRow>>

    @Query("SELECT DISTINCT address FROM messages WHERE isSpam = :isSpam")
    suspend fun addresses(isSpam: Boolean): List<String>

    /**
     * Conversations whose sender starts with [prefix], for the "block similar
     * senders" preview and bulk action. The repository escapes `LIKE`
     * metacharacters, so a manually typed prefix cannot match extra senders.
     */
    @Query(
        "SELECT address, MAX(threadId) AS threadId FROM messages " +
            "WHERE address LIKE :prefix || '%' ESCAPE '\\' GROUP BY address ORDER BY address"
    )
    suspend fun addressesWithPrefix(prefix: String): List<SenderPrefixMatch>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    /**
     * Batch insert for the provider sync. One call per import keeps the first
     * 9k-message reconciliation from paying a SQLite round trip per row; the
     * generated row ids are not collected because the import never uses them
     * and collecting them cost a list write per message.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(messages: List<MessageEntity>)

    @Query("SELECT * FROM messages")
    suspend fun allMessages(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE providerId = :providerId LIMIT 1")
    suspend fun findByProviderId(providerId: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun findByFingerprint(fingerprint: String): MessageEntity?

    @Query("SELECT providerId FROM messages WHERE providerId IS NOT NULL")
    suspend fun allProviderIds(): List<Long>

    @Query("SELECT providerId FROM messages WHERE address IN (:addresses) AND providerId IS NOT NULL")
    suspend fun providerIdsForAddresses(addresses: List<String>): List<Long>

    @Query("DELETE FROM messages WHERE providerId IN (:providerIds)")
    suspend fun deleteByProviderIds(providerIds: List<Long>)

    @Query(
        """
        UPDATE messages SET
            providerId = :providerId,
            threadId = :threadId,
            address = :address,
            body = :body,
            timestamp = :timestamp,
            read = :read,
            incoming = :incoming,
            status = :status,
            subscriptionId = :subscriptionId,
            errorCode = :errorCode,
            fingerprint = :fingerprint
        WHERE id = :id
        """
    )
    suspend fun updateFromProvider(
        id: Long,
        providerId: Long,
        threadId: Long,
        address: String,
        body: String,
        timestamp: Long,
        read: Boolean,
        incoming: Boolean,
        status: String,
        subscriptionId: Int?,
        errorCode: Int?,
        fingerprint: String,
    )

    @Query("UPDATE messages SET status = :status, errorCode = :errorCode WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorCode: Int?)

    /**
     * Optimistic SENT once the message is handed to the radio. Only a row that
     * is still PENDING is promoted: the sent/delivery broadcasts can arrive
     * while the send call is still returning, and their result (FAILED or
     * DELIVERED) is more accurate than this guess.
     */
    @Query(
        "UPDATE messages SET status = 'SENT', errorCode = NULL " +
            "WHERE id = :id AND status = 'PENDING'"
    )
    suspend fun markSent(id: Long)

    /**
     * SENT because the radio reported at least one part went out (or a
     * delivery report arrived), so it may also repair a FAILED row. A delivery
     * report is still the final word and is never overwritten here.
     */
    @Query(
        "UPDATE messages SET status = 'SENT', errorCode = NULL " +
            "WHERE id = :id AND status != 'DELIVERED'"
    )
    suspend fun confirmSent(id: Long)

    /**
     * A delivery report is proof the message arrived, so it also clears a
     * FAILED status written from a spurious send result.
     */
    @Query(
        "UPDATE messages SET status = 'DELIVERED', errorCode = NULL " +
            "WHERE id = :id AND status != 'DELIVERED'"
    )
    suspend fun markDelivered(id: Long)

    @Query(
        "UPDATE messages SET status = 'FAILED', errorCode = :errorCode " +
            "WHERE id = :id AND status != 'DELIVERED'"
    )
    suspend fun markFailed(id: Long, errorCode: Int?)

    @Query(
        "UPDATE messages SET providerId = :providerId, threadId = :threadId, " +
            "subscriptionId = :subscriptionId WHERE id = :id"
    )
    suspend fun linkProvider(id: Long, providerId: Long, threadId: Long, subscriptionId: Int?)

    @Query("SELECT address FROM messages WHERE threadId = :threadId ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun addressForThread(threadId: Long): String?

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): MessageEntity?

    @Query("UPDATE messages SET starred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "SELECT MIN(timestamp) FROM messages " +
            "WHERE incoming = 1 AND read = 0 AND address = :address"
    )
    suspend fun firstUnreadTimestamp(address: String): Long?

    @Query("SELECT COALESCE(MAX(isSpam), 0) FROM messages WHERE address = :address")
    fun observeIsSpam(address: String): Flow<Int>

    @Query("UPDATE messages SET isSpam = 0 WHERE address = :address")
    suspend fun unspamSender(address: String)

    @Query("UPDATE messages SET isSpam = :isSpam WHERE address = :address")
    suspend fun setSpamForAddress(address: String, isSpam: Boolean)

    @Query("UPDATE messages SET isSpam = :isSpam WHERE id = :id")
    suspend fun setSpam(id: Long, isSpam: Boolean)

    /** Batched rescore write; the caller chunks the ids to stay under SQLite's limit. */
    @Query("UPDATE messages SET isSpam = :isSpam WHERE id IN (:ids)")
    suspend fun setSpamByIds(ids: List<Long>, isSpam: Boolean)

    @Query("UPDATE messages SET read = :read WHERE address = :address")
    suspend fun setReadForAddress(address: String, read: Boolean)

    @Query("UPDATE messages SET read = 1 WHERE isSpam = :isSpam")
    suspend fun markAllRead(isSpam: Boolean)

    @Query("DELETE FROM messages WHERE address IN (:addresses)")
    suspend fun deleteByAddresses(addresses: List<String>)

    @Query("DELETE FROM messages WHERE isSpam = 1")
    suspend fun deleteAllSpam()

    @Query(
        "SELECT * FROM messages WHERE address = :address " +
            "ORDER BY timestamp DESC, id DESC LIMIT :limit"
    )
    suspend fun recentForAddress(address: String, limit: Int): List<MessageEntity>

    /**
     * The newest received message for a conversation. The spam explanation card
     * evaluates this message instead of an outgoing reply, which would not be
     * the one the rules sorted.
     */
    @Query(
        "SELECT * FROM messages WHERE address = :address AND incoming = 1 " +
            "ORDER BY timestamp DESC, id DESC LIMIT 1"
    )
    suspend fun latestIncoming(address: String): MessageEntity?

    @Query("SELECT COUNT(*) FROM messages WHERE read = 0 AND isSpam = 0")
    suspend fun unreadInboxCount(): Int

    /**
     * Every unread inbox message, newest first. The notification summary keeps
     * the ones the user has not dismissed yet, so it cannot ask the database to
     * cut the list down to a fixed number.
     */
    @Query(
        "SELECT id, address, timestamp FROM messages " +
            "WHERE incoming = 1 AND isSpam = 0 AND read = 0 " +
            "ORDER BY timestamp DESC, id DESC"
    )
    suspend fun unreadInboxHeaders(): List<UnreadMessageHeader>

    /** Full rows for [ids], used to build the notification summary's lines. */
    @Query("SELECT * FROM messages WHERE id IN (:ids)")
    suspend fun messagesByIds(ids: List<Long>): List<MessageEntity>

    @Query("SELECT DISTINCT address FROM messages WHERE isSpam = 0 ORDER BY timestamp DESC LIMIT 50")
    suspend fun recentInboxAddresses(): List<String>

    /** Most recent non-spam conversations, for direct-share targets. */
    @Query(
        "SELECT address FROM messages WHERE isSpam = 0 AND address != '' " +
            "GROUP BY address ORDER BY MAX(timestamp) DESC LIMIT :limit"
    )
    suspend fun recentConversationAddresses(limit: Int): List<String>

    @Query(
        "SELECT * FROM messages WHERE address = :address AND incoming = 0 " +
            "AND status = 'FAILED' ORDER BY timestamp DESC, id DESC LIMIT 1"
    )
    fun observeLatestFailed(address: String): Flow<MessageEntity?>

    @Query("DELETE FROM messages WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun messageCount(): Int

}
