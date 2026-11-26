package com.homa.sms.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ThreadDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(thread: ThreadEntity): Long

    @Query("UPDATE threads SET address = :address WHERE threadId = :threadId")
    suspend fun updateAddress(threadId: Long, address: String)

    @Query("SELECT * FROM threads WHERE threadId = :threadId")
    fun observe(threadId: Long): Flow<ThreadEntity?>

    @Query("UPDATE threads SET archived = :archived WHERE threadId = :threadId")
    suspend fun setArchived(threadId: Long, archived: Boolean)

    @Query("UPDATE threads SET pinned = :pinned WHERE threadId = :threadId")
    suspend fun setPinned(threadId: Long, pinned: Boolean)

    @Query("UPDATE threads SET muted = :muted WHERE threadId = :threadId")
    suspend fun setMuted(threadId: Long, muted: Boolean)

    @Query("UPDATE threads SET blocked = :blocked WHERE threadId = :threadId")
    suspend fun setBlocked(threadId: Long, blocked: Boolean)

    @Query("UPDATE threads SET unreadOverride = :unreadOverride WHERE threadId = :threadId")
    suspend fun setUnreadOverride(threadId: Long, unreadOverride: Boolean?)

    // Address-keyed variants: the conversation list groups by address and a
    // provider write failure can leave threadId = 0, so actions must not depend
    // on a single thread id.

    @Query("UPDATE threads SET archived = :archived WHERE address = :address")
    suspend fun setArchivedForAddress(address: String, archived: Boolean)

    @Query("UPDATE threads SET pinned = :pinned WHERE address = :address")
    suspend fun setPinnedForAddress(address: String, pinned: Boolean)

    @Query("UPDATE threads SET muted = :muted WHERE address = :address")
    suspend fun setMutedForAddress(address: String, muted: Boolean)

    @Query("UPDATE threads SET blocked = :blocked WHERE address = :address")
    suspend fun setBlockedForAddress(address: String, blocked: Boolean)

    @Query("UPDATE threads SET unreadOverride = :unreadOverride WHERE address = :address")
    suspend fun setUnreadOverrideForAddress(address: String, unreadOverride: Boolean?)

    @Query("UPDATE threads SET unreadOverride = NULL WHERE unreadOverride = 1")
    suspend fun clearUnreadOverrides()

    @Query("UPDATE threads SET archived = 0 WHERE threadId = :threadId")
    suspend fun unarchive(threadId: Long)

    @Query("DELETE FROM threads WHERE address IN (:addresses)")
    suspend fun deleteForAddresses(addresses: List<String>)

    @Query(
        "DELETE FROM threads WHERE threadId NOT IN " +
            "(SELECT DISTINCT threadId FROM messages WHERE threadId > 0)"
    )
    suspend fun deleteOrphans()
}
