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

    @Query("SELECT DISTINCT apple_track_id FROM telegram_track_variants WHERE apple_track_id IN (:trackIds)")
    suspend fun getExistingVariantTrackIds(trackIds: List<String>): List<String>

    @Query("SELECT DISTINCT apple_track_id FROM telegram_track_variants WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun getTrackIdsByMessageIds(chatId: Long, messageIds: List<Long>): List<String>

    @Query("SELECT apple_track_id FROM telegram_track_variants GROUP BY apple_track_id ORDER BY MAX(added_at) DESC LIMIT :limit")
    suspend fun getRecentVariantTrackIds(limit: Int): List<String>

    @Query("UPDATE telegram_track_variants SET local_path = :localPath WHERE apple_track_id = :trackId AND codec = :codec")
    suspend fun updateVariantLocalPath(trackId: String, codec: String, localPath: String)

    @Query("UPDATE telegram_track_variants SET local_path = NULL WHERE apple_track_id = :trackId AND codec = :codec")
    suspend fun clearVariantLocalPath(trackId: String, codec: String)

    @Query("UPDATE telegram_track_variants SET local_path = NULL WHERE local_path IS NOT NULL")
    suspend fun clearAllLocalPaths()

    @Query("SELECT local_path FROM telegram_track_variants WHERE local_path IS NOT NULL AND local_path != ''")
    suspend fun getDownloadedLocalPaths(): List<String>

    @Query("SELECT local_path FROM telegram_track_variants WHERE local_path IS NOT NULL AND local_path != ''")
    fun observeDownloadedLocalPaths(): Flow<List<String>>

    @Query("SELECT * FROM telegram_track_variants WHERE telegram_chat_id = :chatId")
    suspend fun getVariantsForChat(chatId: Long): List<TelegramTrackVariantEntity>

    @Query("SELECT * FROM telegram_track_variants WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun getVariantsByMessages(chatId: Long, messageIds: List<Long>): List<TelegramTrackVariantEntity>

    @Query("SELECT MAX(telegram_message_id) FROM telegram_track_variants WHERE telegram_chat_id = :chatId")
    suspend fun getLatestMessageIdForChat(chatId: Long): Long?

    @Query("DELETE FROM telegram_track_variants WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun deleteVariantsByMessages(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM telegram_track_variants WHERE apple_track_id = :trackId AND codec = :codec")
    suspend fun deleteVariant(trackId: String, codec: String)

    @Query("DELETE FROM apple_tracks WHERE track_id NOT IN (SELECT DISTINCT apple_track_id FROM telegram_track_variants)")
    suspend fun deleteOrphanAppleTracks()

    @Transaction
    @Query("SELECT * FROM apple_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeCachedTracksWithVariants(): Flow<List<AppleTrackWithVariantsRelation>>

    @Transaction
    @Query(
        """
        SELECT * FROM apple_tracks
        WHERE track_id IN (
            SELECT DISTINCT apple_track_id
            FROM telegram_track_variants
            WHERE local_path IS NOT NULL AND local_path != ''
        )
        ORDER BY title COLLATE NOCASE ASC
        """
    )
    fun observeDownloadedTracksWithVariants(): Flow<List<AppleTrackWithVariantsRelation>>

    @Query("SELECT * FROM apple_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllCachedTracks(): Flow<List<AppleTrackEntity>>

    @Query("SELECT DISTINCT apple_track_id FROM telegram_track_variants")
    fun observeDistinctVariantTrackIds(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT t.album_catalog_id FROM apple_tracks t
        INNER JOIN telegram_track_variants v ON t.track_id = v.apple_track_id
        WHERE t.album_catalog_id IS NOT NULL AND t.album_catalog_id != ''
        """
    )
    fun observeOwnedAlbumIdsSql(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT t.artist_catalog_ids_json FROM apple_tracks t
        INNER JOIN telegram_track_variants v ON t.track_id = v.apple_track_id
        WHERE t.artist_catalog_ids_json != '' AND t.artist_catalog_ids_json != '[]'
        """
    )
    fun observeOwnedArtistCatalogIdsJsonSql(): Flow<List<String>>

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

    @Query("DELETE FROM telegram_track_variants WHERE local_path IS NULL OR local_path = ''")
    suspend fun deleteRemoteOnlyVariants()

    @Transaction
    suspend fun deleteVariantsByMessagesAndPrune(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        messageIds.chunked(900).forEach { chunk -> deleteVariantsByMessages(chatId, chunk) }
        deleteOrphanAppleTracks()
    }

    @Transaction
    suspend fun clearRemoteIndex() {
        deleteRemoteOnlyVariants()
        deleteOrphanAppleTracks()
    }

    @Query(
        """
        SELECT t.* FROM apple_tracks t
        INNER JOIN telegram_track_variants v ON t.track_id = v.apple_track_id
        WHERE v.telegram_chat_id = :chatId AND v.telegram_message_id = :messageId
        LIMIT 1
        """
    )
    suspend fun findTrackByTelegramMessage(chatId: Long, messageId: Long): AppleTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtists(artists: List<AppleArtistEntity>)

    @Query("SELECT * FROM apple_artists")
    suspend fun getAllAppleArtists(): List<AppleArtistEntity>

    @Query("SELECT * FROM apple_artists WHERE artist_id = :artistId LIMIT 1")
    suspend fun getAppleArtistById(artistId: String): AppleArtistEntity?

    @Query("SELECT * FROM apple_artists WHERE projection_artist_id = :projectionArtistId LIMIT 1")
    suspend fun getAppleArtistByProjectionId(projectionArtistId: Long): AppleArtistEntity?

    @Query("SELECT * FROM apple_artists WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findAppleArtistByExactName(name: String): AppleArtistEntity?

    @Query("SELECT * FROM apple_artists WHERE artist_id IN (:artistIds)")
    suspend fun getAppleArtistsByIds(artistIds: List<String>): List<AppleArtistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbums(albums: List<AppleAlbumEntity>)

    @Query("SELECT * FROM apple_albums")
    suspend fun getAllAppleAlbums(): List<AppleAlbumEntity>

    @Query("SELECT * FROM apple_albums WHERE album_id = :albumId LIMIT 1")
    suspend fun getAppleAlbumById(albumId: String): AppleAlbumEntity?

    @Query("SELECT * FROM apple_albums WHERE album_id IN (:albumIds)")
    suspend fun getAppleAlbumsByIds(albumIds: List<String>): List<AppleAlbumEntity>

    @Query("SELECT * FROM apple_albums WHERE projection_album_id = :projectionAlbumId LIMIT 1")
    suspend fun getAppleAlbumByProjectionId(projectionAlbumId: Long): AppleAlbumEntity?

    @Query("SELECT * FROM apple_tracks WHERE album_catalog_id = :albumId")
    suspend fun getTracksByAlbumCatalogId(albumId: String): List<AppleTrackEntity>

    @Query("SELECT * FROM telegram_track_variants WHERE apple_track_id IN (:trackIds)")
    suspend fun getVariantsForTrackIds(trackIds: List<String>): List<TelegramTrackVariantEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApplePlaylist(entity: ApplePlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApplePlaylistTracks(tracks: List<ApplePlaylistTrackEntity>)

    @Query("DELETE FROM apple_playlist_tracks WHERE apple_playlist_id = :applePlaylistId")
    suspend fun deleteApplePlaylistTracks(applePlaylistId: String)

    @Transaction
    suspend fun replaceApplePlaylistWithTracks(
        playlist: ApplePlaylistEntity,
        tracks: List<ApplePlaylistTrackEntity>
    ) {
        upsertApplePlaylist(playlist)
        deleteApplePlaylistTracks(playlist.applePlaylistId)
        if (tracks.isNotEmpty()) {
            tracks.chunked(250).forEach { chunk -> insertApplePlaylistTracks(chunk) }
        }
    }

    @Query("SELECT * FROM apple_playlists ORDER BY last_synced_at DESC")
    suspend fun getAllApplePlaylists(): List<ApplePlaylistEntity>

    @Query("SELECT * FROM apple_playlists WHERE local_playlist_id = :localPlaylistId LIMIT 1")
    fun observeApplePlaylistByLocalId(localPlaylistId: String): Flow<ApplePlaylistEntity?>

    @Query("SELECT * FROM apple_playlists WHERE local_playlist_id = :localPlaylistId LIMIT 1")
    suspend fun getApplePlaylistByLocalId(localPlaylistId: String): ApplePlaylistEntity?

    @Query("SELECT * FROM apple_playlist_tracks WHERE apple_playlist_id = :applePlaylistId ORDER BY sort_order ASC")
    fun observeApplePlaylistTracks(applePlaylistId: String): Flow<List<ApplePlaylistTrackEntity>>

    @Query("SELECT * FROM apple_playlist_tracks WHERE apple_playlist_id = :applePlaylistId ORDER BY sort_order ASC")
    suspend fun getApplePlaylistTracks(applePlaylistId: String): List<ApplePlaylistTrackEntity>

    @Query("DELETE FROM apple_playlists WHERE apple_playlist_id = :applePlaylistId")
    suspend fun deleteApplePlaylist(applePlaylistId: String)

    @Transaction
    suspend fun deleteApplePlaylistAndTracks(applePlaylistId: String) {
        deleteApplePlaylistTracks(applePlaylistId)
        deleteApplePlaylist(applePlaylistId)
    }
}
