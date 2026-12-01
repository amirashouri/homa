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

    /** Threads discovered by a provider import, inserted in one statement batch. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(threads: List<ThreadEntity>)

    @Query("SELECT * FROM threads")
    suspend fun allThreads(): List<ThreadEntity>

    @Query("UPDATE threads SET address = :address WHERE threadId = :threadId")
    suspend fun updateAddress(threadId: Long, address: String)

    @Query("UPDATE threads SET archived = :archived WHERE threadId = :threadId")
    suspend fun setArchived(threadId: Long, archived: Boolean)

    @Query("SELECT * FROM threads WHERE address = :address LIMIT 1")
    fun observeForAddress(address: String): Flow<ThreadEntity?>

    @Query("SELECT * FROM threads WHERE address = :address LIMIT 1")
    suspend fun findForAddress(address: String): ThreadEntity?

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

    @Query("SELECT address FROM threads WHERE blocked = 1 ORDER BY address")
    suspend fun blockedAddresses(): List<String>

    @Query("UPDATE threads SET notificationSound = :enabled WHERE address = :address")
    suspend fun setNotificationSoundForAddress(address: String, enabled: Boolean)

    @Query("UPDATE threads SET notificationVibration = :enabled WHERE address = :address")
    suspend fun setNotificationVibrationForAddress(address: String, enabled: Boolean)

    @Query("UPDATE threads SET notificationDndOverride = :enabled WHERE address = :address")
    suspend fun setNotificationDndOverrideForAddress(address: String, enabled: Boolean)

    @Query("UPDATE threads SET unreadOverride = :unreadOverride WHERE address = :address")
    suspend fun setUnreadOverrideForAddress(address: String, unreadOverride: Boolean?)

    @Query("UPDATE threads SET unreadOverride = NULL WHERE unreadOverride = 1")
    suspend fun clearUnreadOverrides()

    @Query("DELETE FROM threads WHERE address IN (:addresses)")
    suspend fun deleteForAddresses(addresses: List<String>)

    @Query(
        "DELETE FROM threads WHERE threadId NOT IN " +
            "(SELECT DISTINCT threadId FROM messages WHERE threadId > 0)"
    )
    suspend fun deleteOrphans()
}
