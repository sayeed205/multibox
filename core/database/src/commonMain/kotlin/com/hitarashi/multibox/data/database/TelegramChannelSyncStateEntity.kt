package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "telegram_channel_sync_state")
data class TelegramChannelSyncStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "chat_id")
    val chatId: Long,
    @ColumnInfo(name = "purpose")
    val purpose: String,
    @ColumnInfo(name = "channel_title")
    val channelTitle: String,
    @ColumnInfo(name = "head_scanned")
    val headScanned: Boolean = false,
    @ColumnInfo(name = "backfill_cursor_message_id")
    val backfillCursorMessageId: Long? = null,
    @ColumnInfo(name = "latest_message_id")
    val latestMessageId: Long? = null,
    @ColumnInfo(name = "scanned_messages_count")
    val scannedMessagesCount: Int = 0,
    @ColumnInfo(name = "backfill_completed")
    val backfillCompleted: Boolean = false,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = 0L
)
