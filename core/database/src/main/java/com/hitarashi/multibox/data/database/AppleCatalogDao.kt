package com.hitarashi.multibox.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppleCatalogDao {

    @Query("SELECT track_id FROM apple_tracks WHERE track_id IN (:trackIds)")
    suspend fun getCachedTrackIds(trackIds: List<String>): List<String>

    @Query("SELECT * FROM apple_tracks WHERE track_id IN (:trackIds)")
    suspend fun getTracksByIds(trackIds: List<String>): List<AppleTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<AppleTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVariants(variants: List<TelegramTrackVariantEntity>)

    @Query("SELECT DISTINCT apple_track_id FROM telegram_track_variants")
    suspend fun getAllVariantTrackIds(): List<String>

    @Query("UPDATE telegram_track_variants SET local_path = :localPath WHERE apple_track_id = :trackId AND codec = :codec")
    suspend fun updateVariantLocalPath(trackId: String, codec: String, localPath: String)

    @Transaction
    @Query("SELECT * FROM apple_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeCachedTracksWithVariants(): Flow<List<AppleTrackWithVariantsRelation>>

    @Transaction
    @Query("SELECT * FROM apple_tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getCachedTracksWithVariants(): List<AppleTrackWithVariantsRelation>

    @Query("SELECT * FROM telegram_track_variants ORDER BY added_at DESC")
    fun observeAllVariants(): Flow<List<TelegramTrackVariantEntity>>

    @Query("SELECT * FROM telegram_track_variants ORDER BY added_at DESC")
    suspend fun getAllVariants(): List<TelegramTrackVariantEntity>

    @Query("SELECT COUNT(*) FROM apple_tracks")
    fun observeCachedTrackCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM telegram_track_variants")
    fun observeVariantCount(): Flow<Int>

    @Query("DELETE FROM telegram_track_variants WHERE telegram_chat_id = :chatId")
    suspend fun deleteVariantsForChat(chatId: Long)

    @Query(
        """
        SELECT t.* FROM apple_tracks t
        INNER JOIN telegram_track_variants v ON t.track_id = v.apple_track_id
        WHERE v.telegram_chat_id = :chatId AND v.telegram_message_id = :messageId
        LIMIT 1
        """
    )
    suspend fun findTrackByTelegramMessage(chatId: Long, messageId: Long): AppleTrackEntity?
}
