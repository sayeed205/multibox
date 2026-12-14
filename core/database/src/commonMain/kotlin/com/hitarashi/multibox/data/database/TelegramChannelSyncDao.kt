package com.hitarashi.multibox.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TelegramChannelSyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: TelegramChannelSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<TelegramChannelSyncStateEntity>)

    @Query("SELECT * FROM telegram_channel_sync_state ORDER BY chat_id ASC")
    suspend fun getAll(): List<TelegramChannelSyncStateEntity>

    @Query("SELECT * FROM telegram_channel_sync_state ORDER BY chat_id ASC")
    fun observeAll(): Flow<List<TelegramChannelSyncStateEntity>>

    @Query("SELECT * FROM telegram_channel_sync_state WHERE chat_id = :chatId LIMIT 1")
    suspend fun getForChat(chatId: Long): TelegramChannelSyncStateEntity?

    @Query("DELETE FROM telegram_channel_sync_state WHERE chat_id NOT IN (:activeChatIds)")
    suspend fun deleteNotInChats(activeChatIds: List<Long>)

    @Query("DELETE FROM telegram_channel_sync_state")
    suspend fun clearAll()
}
