package com.homa.sms.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledMessageDao {

    @Insert
    suspend fun insert(message: ScheduledMessageEntity): Long

    @Query("SELECT * FROM scheduled_messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ScheduledMessageEntity?

    @Query("SELECT * FROM scheduled_messages ORDER BY scheduledAt ASC")
    suspend fun all(): List<ScheduledMessageEntity>

    @Query(
        "SELECT * FROM scheduled_messages WHERE address = :address " +
            "ORDER BY scheduledAt ASC"
    )
    fun observeForAddress(address: String): Flow<List<ScheduledMessageEntity>>

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_messages WHERE scheduledAt <= :now")
    suspend fun deletePast(now: Long)
}
