package com.homa.sms.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Homa-only metadata for a Telephony thread. Message content stays in the
 * provider and is mirrored into [MessageEntity]; these flags never leave the
 * device.
 */
@Entity(tableName = "threads", indices = [Index("address")])
data class ThreadEntity(
    @PrimaryKey val threadId: Long,
    val address: String,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val muted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val blocked: Boolean = false,
    val unreadOverride: Boolean? = null,
    @ColumnInfo(defaultValue = "1") val notificationSound: Boolean = true,
    @ColumnInfo(defaultValue = "1") val notificationVibration: Boolean = true,
    @ColumnInfo(defaultValue = "0") val notificationDndOverride: Boolean = false,
)
