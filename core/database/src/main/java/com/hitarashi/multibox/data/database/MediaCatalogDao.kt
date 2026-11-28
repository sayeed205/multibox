package com.hitarashi.multibox.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaCatalogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTitles(titles: List<MediaTitleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisodes(episodes: List<MediaEpisodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStreams(streams: List<TelegramMediaStreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgress(progress: MediaWatchProgressEntity)

    @Query("SELECT * FROM media_titles ORDER BY updated_at DESC")
    suspend fun getAllTitles(): List<MediaTitleEntity>

    @Query("SELECT * FROM media_titles WHERE title_key = :titleKey LIMIT 1")
    suspend fun getTitleByKey(titleKey: String): MediaTitleEntity?

    @Query("SELECT * FROM media_titles WHERE metadata_fetched_at = 0 ORDER BY updated_at DESC")
    suspend fun getTitlesPendingMetadata(): List<MediaTitleEntity>

    @Query("SELECT * FROM media_episodes WHERE title_key = :titleKey ORDER BY season_number ASC, episode_number ASC")
    suspend fun getEpisodesForTitle(titleKey: String): List<MediaEpisodeEntity>

    @Query("SELECT * FROM telegram_media_streams WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun getStreamsByMessages(chatId: Long, messageIds: List<Long>): List<TelegramMediaStreamEntity>

    @Query("DELETE FROM telegram_media_streams WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun deleteStreamsByMessages(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM telegram_media_streams WHERE telegram_chat_id = :chatId")
    suspend fun deleteStreamsForChat(chatId: Long)

    @Query("DELETE FROM media_episodes WHERE episode_key NOT IN (SELECT DISTINCT episode_key FROM telegram_media_streams)")
    suspend fun deleteOrphanEpisodes()

    @Query("DELETE FROM media_titles WHERE title_key NOT IN (SELECT DISTINCT title_key FROM telegram_media_streams)")
    suspend fun deleteOrphanTitles()

    @Query("UPDATE telegram_media_streams SET local_path = :localPath WHERE telegram_chat_id = :chatId AND telegram_message_id = :messageId")
    suspend fun updateStreamLocalPath(chatId: Long, messageId: Long, localPath: String?)

    @Transaction
    @Query("SELECT * FROM media_titles ORDER BY updated_at DESC")
    fun observeAllTitlesWithDetails(): Flow<List<MediaTitleWithEpisodesRelation>>

    @Transaction
    @Query("SELECT * FROM media_titles WHERE title_key = :titleKey LIMIT 1")
    fun observeTitleWithDetails(titleKey: String): Flow<MediaTitleWithEpisodesRelation?>

    @Query("SELECT * FROM media_watch_progress WHERE episode_key = :episodeKey LIMIT 1")
    suspend fun getProgressForEpisode(episodeKey: String): MediaWatchProgressEntity?

    @Query("SELECT * FROM media_watch_progress WHERE title_key = :titleKey ORDER BY last_watched_at DESC LIMIT 1")
    suspend fun getLatestProgressForTitle(titleKey: String): MediaWatchProgressEntity?

    @Query("SELECT * FROM telegram_media_streams WHERE title_key = :titleKey AND kind = 'font'")
    suspend fun getFontStreamsForTitle(titleKey: String): List<TelegramMediaStreamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueuePendingScrobble(item: PendingMediaScrobbleEntity): Long

    @Query("SELECT * FROM pending_media_scrobbles ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getPendingScrobbles(limit: Int = 50): List<PendingMediaScrobbleEntity>

    @Query("DELETE FROM pending_media_scrobbles WHERE id = :id")
    suspend fun deletePendingScrobble(id: Long)

    @Query("UPDATE pending_media_scrobbles SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementPendingScrobbleAttempts(id: Long)
}
