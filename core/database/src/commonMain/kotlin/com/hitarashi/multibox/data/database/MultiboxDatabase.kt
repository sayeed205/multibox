package com.hitarashi.multibox.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object MultiboxDatabaseConstructor : RoomDatabaseConstructor<MultiboxDatabase> {
    override fun initialize(): MultiboxDatabase
}

@Database(
    entities = [
        AlbumArtThemeEntity::class,
        SearchHistoryEntity::class,
        SongEntity::class,
        SongSearchFtsEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        TransitionRuleEntity::class,
        SongArtistCrossRef::class,
        SongEngagementEntity::class,
        FavoritesEntity::class,
        LyricsEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        ListenBrainzPendingListenEntity::class,
        AudioBookmarkEntity::class,
        AppleTrackEntity::class,
        AppleArtistEntity::class,
        AppleAlbumEntity::class,
        ApplePlaylistEntity::class,
        ApplePlaylistTrackEntity::class,
        TelegramTrackVariantEntity::class,
        MediaTitleEntity::class,
        MediaTitleTokenEntity::class,
        MediaEpisodeEntity::class,
        TelegramMediaStreamEntity::class,
        MediaWatchProgressEntity::class,
        PendingMediaScrobbleEntity::class,
        VideoListEntity::class,
        VideoListItemEntity::class,
        MediaCreditsCacheEntity::class,
        PersonProfileCacheEntity::class,
        ReadingSeriesEntity::class,
        ReadingChapterEntity::class,
        ReadingProgressEntity::class,
        TelegramChannelSyncStateEntity::class
    ],
    version = 1,
    exportSchema = true
)
@ConstructedBy(MultiboxDatabaseConstructor::class)
abstract class MultiboxDatabase : RoomDatabase() {
    abstract fun albumArtThemeDao(): AlbumArtThemeDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun musicDao(): MusicDao
    abstract fun transitionDao(): TransitionDao
    abstract fun engagementDao(): EngagementDao
    abstract fun favoritesDao(): FavoritesDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun localPlaylistDao(): LocalPlaylistDao
    abstract fun listenBrainzDao(): ListenBrainzDao
    abstract fun audioBookmarkDao(): AudioBookmarkDao
    abstract fun appleCatalogDao(): AppleCatalogDao
    abstract fun mediaCatalogDao(): MediaCatalogDao
    abstract fun readingDao(): ReadingDao
    abstract fun telegramChannelSyncDao(): TelegramChannelSyncDao

    companion object {
        fun installFavoriteSyncTriggers(connection: SQLiteConnection) {
            connection.execSQL("DROP TRIGGER IF EXISTS trg_favorites_insert_sync_song")
            connection.execSQL("DROP TRIGGER IF EXISTS trg_favorites_update_sync_song")
            connection.execSQL("DROP TRIGGER IF EXISTS trg_favorites_delete_sync_song")

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_favorites_insert_sync_song
                    AFTER INSERT ON favorites
                    BEGIN
                        UPDATE songs SET is_favorite = NEW.isFavorite WHERE id = NEW.songId;
                    END
                """.trimIndent()
            )

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_favorites_update_sync_song
                    AFTER UPDATE ON favorites
                    BEGIN
                        UPDATE songs SET is_favorite = NEW.isFavorite WHERE id = NEW.songId;
                    END
                """.trimIndent()
            )

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_favorites_delete_sync_song
                    AFTER DELETE ON favorites
                    BEGIN
                        UPDATE songs SET is_favorite = 0 WHERE id = OLD.songId;
                    END
                """.trimIndent()
            )
        }

        private fun createSongsSearchVirtualTable(connection: SQLiteConnection) {
            connection.execSQL(
                """
                    CREATE VIRTUAL TABLE IF NOT EXISTS songs_fts
                    USING fts4(
                        title,
                        artist_name,
                        tokenize=unicode61
                    )
                """.trimIndent()
            )
        }

        fun installSongsSearchSyncTriggers(connection: SQLiteConnection) {
            createSongsSearchVirtualTable(connection)

            connection.execSQL("DROP TRIGGER IF EXISTS trg_songs_fts_insert")
            connection.execSQL("DROP TRIGGER IF EXISTS trg_songs_fts_update")
            connection.execSQL("DROP TRIGGER IF EXISTS trg_songs_fts_delete")

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_songs_fts_insert
                    AFTER INSERT ON songs
                    BEGIN
                        INSERT INTO songs_fts(rowid, title, artist_name)
                        VALUES (NEW.id, NEW.title, NEW.artist_name);
                    END
                """.trimIndent()
            )

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_songs_fts_update
                    AFTER UPDATE ON songs
                    BEGIN
                        DELETE FROM songs_fts WHERE rowid = OLD.id;
                        INSERT INTO songs_fts(rowid, title, artist_name)
                        VALUES (NEW.id, NEW.title, NEW.artist_name);
                    END
                """.trimIndent()
            )

            connection.execSQL(
                """
                    CREATE TRIGGER IF NOT EXISTS trg_songs_fts_delete
                    AFTER DELETE ON songs
                    BEGIN
                        DELETE FROM songs_fts WHERE rowid = OLD.id;
                    END
                """.trimIndent()
            )
        }

        fun createRuntimeArtifactsCallback(): RoomDatabase.Callback {
            return object : RoomDatabase.Callback() {
                override fun onCreate(connection: SQLiteConnection) {
                    super.onCreate(connection)
                    installFavoriteSyncTriggers(connection)
                    installSongsSearchSyncTriggers(connection)
                }
            }
        }
    }
}
