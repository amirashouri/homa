package com.homa.sms.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scheduled_messages",
    indices = [Index("address"), Index("scheduledAt")],
)
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val address: String,
    val body: String,
    val scheduledAt: Long,
    val subscriptionId: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
