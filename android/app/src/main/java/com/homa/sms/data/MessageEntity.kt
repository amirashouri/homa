package com.homa.sms.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Message lifecycle states stored in [MessageEntity.status]. */
object MessageStatus {
    const val PENDING = "PENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val FAILED = "FAILED"
    const val RECEIVED = "RECEIVED"
}

@Entity(
    tableName = "messages",
    indices = [
        Index("threadId"),
        Index("address"),
        Index("timestamp"),
        Index(value = ["threadId", "timestamp"]),
        Index(value = ["isSpam", "address", "timestamp"]),
        Index(value = ["providerId"], unique = true),
        Index(value = ["fingerprint"], unique = true),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestamp: Long,
    val isSpam: Boolean,
    val incoming: Boolean = true,
    val read: Boolean = true,
    @ColumnInfo(defaultValue = "0") val starred: Boolean = false,
    val providerId: Long? = null,
    @ColumnInfo(defaultValue = "RECEIVED") val status: String = MessageStatus.RECEIVED,
    val subscriptionId: Int? = null,
    val errorCode: Int? = null,
    val fingerprint: String? = null,
)
