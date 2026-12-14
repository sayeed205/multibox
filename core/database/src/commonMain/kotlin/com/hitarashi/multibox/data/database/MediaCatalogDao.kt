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
    suspend fun upsertTitleTokens(tokens: List<MediaTitleTokenEntity>)

    @Transaction
    suspend fun upsertTitlesWithTokens(titles: List<MediaTitleEntity>) {
        if (titles.isEmpty()) return
        upsertTitles(titles)
        val tokens = titles.flatMap { it.toTokenEntities() }
        if (tokens.isNotEmpty()) {
            tokens.chunked(900).forEach { chunk -> upsertTitleTokens(chunk) }
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisodes(episodes: List<MediaEpisodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStreams(streams: List<TelegramMediaStreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgress(progress: MediaWatchProgressEntity)

    @Query("SELECT * FROM media_titles ORDER BY updated_at DESC")
    suspend fun getAllTitles(): List<MediaTitleEntity>

    @Query("SELECT * FROM media_titles ORDER BY updated_at DESC")
    fun observeAllTitles(): Flow<List<MediaTitleEntity>>

    @Query("SELECT MAX(updated_at) FROM media_titles")
    suspend fun getLatestTitleUpdatedAt(): Long?

    @Query("SELECT * FROM media_titles WHERE title_key = :titleKey LIMIT 1")
    suspend fun getTitleByKey(titleKey: String): MediaTitleEntity?

    @Query(
        """
        SELECT * FROM media_titles
        WHERE metadata_fetched_at = 0
           OR EXISTS (
               SELECT 1 FROM media_episodes
               WHERE media_episodes.title_key = media_titles.title_key
                 AND media_episodes.is_extra = 0
                 AND media_episodes.metadata_fetched_at = 0
           )
        ORDER BY updated_at DESC
        """
    )
    suspend fun getTitlesPendingMetadata(): List<MediaTitleEntity>

    @Query("SELECT * FROM media_episodes WHERE title_key = :titleKey ORDER BY is_extra ASC, season_number ASC, episode_number ASC, episode_title ASC")
    suspend fun getEpisodesForTitle(titleKey: String): List<MediaEpisodeEntity>

    @Query("SELECT * FROM media_episodes WHERE title_key IN (:titleKeys) ORDER BY is_extra ASC, season_number ASC, episode_number ASC, episode_title ASC")
    suspend fun getEpisodesForTitles(titleKeys: List<String>): List<MediaEpisodeEntity>

    @Query(
        """
        SELECT mt.* FROM media_titles mt
        INNER JOIN media_title_tokens mtt ON mt.title_key = mtt.title_key
        WHERE mtt.token IN (:tokens)
        LIMIT 1
        """
    )
    suspend fun findTitleByAnyToken(tokens: List<String>): MediaTitleEntity?

    @Query(
        """
        SELECT DISTINCT mt.* FROM media_titles mt
        INNER JOIN media_title_tokens mtt ON mt.title_key = mtt.title_key
        WHERE mtt.token IN (:tokens)
        """
    )
    suspend fun findTitlesByTokens(tokens: List<String>): List<MediaTitleEntity>

    @Query("SELECT * FROM media_episodes WHERE episode_key = :episodeKey LIMIT 1")
    suspend fun getEpisodeByKey(episodeKey: String): MediaEpisodeEntity?

    @Query("SELECT * FROM telegram_media_streams WHERE telegram_chat_id = :chatId ORDER BY telegram_message_id DESC")
    suspend fun getStreamsForChat(chatId: Long): List<TelegramMediaStreamEntity>

    @Query("SELECT telegram_message_id FROM telegram_media_streams WHERE telegram_chat_id = :chatId")
    suspend fun getMessageIdsForChat(chatId: Long): List<Long>

    @Query("SELECT * FROM telegram_media_streams WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun getStreamsByMessages(chatId: Long, messageIds: List<Long>): List<TelegramMediaStreamEntity>

    @Query("SELECT MAX(telegram_message_id) FROM telegram_media_streams WHERE telegram_chat_id = :chatId")
    suspend fun getLatestMessageIdForChat(chatId: Long): Long?

    @Query("DELETE FROM telegram_media_streams WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun deleteStreamsByMessages(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM telegram_media_streams WHERE telegram_chat_id = :chatId")
    suspend fun deleteStreamsForChat(chatId: Long)

    @Query("DELETE FROM telegram_media_streams WHERE telegram_chat_id NOT IN (:chatIds)")
    suspend fun deleteStreamsNotInChats(chatIds: List<Long>)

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

    @Query("SELECT * FROM media_watch_progress WHERE is_watched = 1")
    suspend fun getAllWatchedProgress(): List<MediaWatchProgressEntity>

    @Query("DELETE FROM telegram_media_streams WHERE kind = 'font'")
    suspend fun deleteFontStreams()

    @Query("DELETE FROM telegram_media_streams WHERE kind = 'video' AND quality_label LIKE '%MJPEG%'")
    suspend fun deleteImageVideoStreams()

    @Query("DELETE FROM telegram_media_streams WHERE local_path IS NULL OR local_path = ''")
    suspend fun deleteRemoteOnlyStreams()

    @Transaction
    suspend fun pruneInvalidAndOrphanRecords(activeChatIds: List<Long>) {
        if (activeChatIds.isEmpty()) {
            deleteRemoteOnlyStreams()
        } else {
            deleteStreamsNotInChats(activeChatIds)
        }
        deleteFontStreams()
        deleteImageVideoStreams()
        deleteOrphanEpisodes()
        deleteOrphanTitles()
        deleteOrphanCreditsCache()
    }

    @Transaction
    suspend fun deleteStreamsByMessagesAndPrune(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        messageIds.chunked(900).forEach { chunk -> deleteStreamsByMessages(chatId, chunk) }
        deleteOrphanEpisodes()
        deleteOrphanTitles()
        deleteOrphanCreditsCache()
    }

    @Transaction
    suspend fun clearRemoteIndex() {
        deleteRemoteOnlyStreams()
        deleteOrphanEpisodes()
        deleteOrphanTitles()
        deleteOrphanCreditsCache()
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueuePendingScrobble(item: PendingMediaScrobbleEntity): Long

    @Query("SELECT * FROM pending_media_scrobbles ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getPendingScrobbles(limit: Int = 50): List<PendingMediaScrobbleEntity>

    @Query("DELETE FROM pending_media_scrobbles WHERE id = :id")
    suspend fun deletePendingScrobble(id: Long)

    @Query("UPDATE pending_media_scrobbles SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementPendingScrobbleAttempts(id: Long)

    @Query("UPDATE media_titles SET is_favorite = :favorite WHERE title_key = :titleKey")
    suspend fun setTitleFavorite(titleKey: String, favorite: Boolean)

    @Query("UPDATE media_titles SET is_watchlist = :watchlist WHERE title_key = :titleKey")
    suspend fun setTitleWatchlist(titleKey: String, watchlist: Boolean)

    @Query("UPDATE media_episodes SET is_favorite = :favorite WHERE episode_key = :episodeKey")
    suspend fun setEpisodeFavorite(episodeKey: String, favorite: Boolean)

    @Query(
        """
        UPDATE media_titles
        SET poster_url = :posterUrl,
            backdrop_url = :backdropUrl,
            banner_url = :bannerUrl,
            logo_url = :logoUrl,
            thumb_url = :thumbUrl
        WHERE title_key = :titleKey
        """
    )
    suspend fun updateTitleArtwork(
        titleKey: String,
        posterUrl: String?,
        backdropUrl: String?,
        bannerUrl: String?,
        logoUrl: String?,
        thumbUrl: String?
    )

    @Query("SELECT * FROM telegram_media_streams WHERE episode_key = :episodeKey")
    suspend fun getStreamsForEpisode(episodeKey: String): List<TelegramMediaStreamEntity>

    @Transaction
    @Query("SELECT * FROM video_lists ORDER BY updated_at DESC")
    fun observeVideoListsWithItems(): Flow<List<VideoListWithItemsRelation>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideoList(list: VideoListEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTitleToVideoList(item: VideoListItemEntity)

    @Query("DELETE FROM video_list_items WHERE list_key = :listKey AND title_key = :titleKey")
    suspend fun removeTitleFromVideoList(listKey: String, titleKey: String)

    @Query("DELETE FROM video_list_items WHERE list_key = :listKey")
    suspend fun clearVideoListItems(listKey: String)

    @Query("DELETE FROM video_lists WHERE list_key = :listKey")
    suspend fun deleteVideoList(listKey: String)

    @Query("SELECT * FROM media_credits_cache WHERE title_key = :titleKey AND scope_key = :scopeKey LIMIT 1")
    suspend fun getCreditsCache(titleKey: String, scopeKey: String): MediaCreditsCacheEntity?

    @Query("SELECT * FROM media_credits_cache WHERE title_key = :titleKey AND scope_key = :scopeKey LIMIT 1")
    fun observeCreditsCache(titleKey: String, scopeKey: String): Flow<MediaCreditsCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditsCache(item: MediaCreditsCacheEntity)

    @Query("DELETE FROM media_credits_cache WHERE title_key = :titleKey")
    suspend fun deleteCreditsCacheForTitle(titleKey: String)

    @Query("DELETE FROM media_credits_cache WHERE title_key NOT IN (SELECT DISTINCT title_key FROM media_titles)")
    suspend fun deleteOrphanCreditsCache()

    @Query("SELECT * FROM person_profiles_cache WHERE person_key = :personKey LIMIT 1")
    suspend fun getPersonProfileCache(personKey: String): PersonProfileCacheEntity?

    @Query("SELECT * FROM person_profiles_cache WHERE person_key = :personKey LIMIT 1")
    fun observePersonProfileCache(personKey: String): Flow<PersonProfileCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonProfileCache(item: PersonProfileCacheEntity)

    @Query("DELETE FROM person_profiles_cache WHERE fetched_at < :cutoffMs")
    suspend fun pruneExpiredPersonProfiles(cutoffMs: Long)
}
