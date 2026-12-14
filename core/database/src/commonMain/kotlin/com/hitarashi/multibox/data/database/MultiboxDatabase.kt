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
    version = 3,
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
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE apple_tracks ADD COLUMN url TEXT")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS apple_artists (
                        artist_id TEXT NOT NULL PRIMARY KEY,
                        projection_artist_id INTEGER NOT NULL DEFAULT 0,
                        name TEXT NOT NULL,
                        artwork_url_template TEXT,
                        artwork_bg_color TEXT,
                        artwork_text_color TEXT,
                        genres_json TEXT NOT NULL DEFAULT '[]',
                        bio TEXT,
                        editorial_notes_short TEXT,
                        editorial_notes_standard TEXT,
                        origin TEXT,
                        url TEXT,
                        storefront TEXT NOT NULL DEFAULT 'us',
                        fetched_at INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_apple_artists_name ON apple_artists(name)")
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_apple_artists_projection_artist_id ON apple_artists(projection_artist_id)"
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS apple_albums (
                        album_id TEXT NOT NULL PRIMARY KEY,
                        projection_album_id INTEGER NOT NULL DEFAULT 0,
                        title TEXT NOT NULL,
                        artist_name TEXT NOT NULL,
                        artist_catalog_ids_json TEXT NOT NULL DEFAULT '[]',
                        artwork_url_template TEXT,
                        artwork_bg_color TEXT,
                        artwork_text_color TEXT,
                        release_date TEXT,
                        track_count INTEGER NOT NULL DEFAULT 0,
                        genres_json TEXT NOT NULL DEFAULT '[]',
                        record_label TEXT,
                        copyright TEXT,
                        editorial_notes_short TEXT,
                        editorial_notes_standard TEXT,
                        audio_traits_json TEXT NOT NULL DEFAULT '[]',
                        is_single INTEGER NOT NULL DEFAULT 0,
                        is_compilation INTEGER NOT NULL DEFAULT 0,
                        is_complete INTEGER NOT NULL DEFAULT 1,
                        is_mastered_for_itunes INTEGER NOT NULL DEFAULT 0,
                        content_rating TEXT,
                        upc TEXT,
                        url TEXT,
                        storefront TEXT NOT NULL DEFAULT 'us',
                        fetched_at INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_apple_albums_title ON apple_albums(title)")
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_apple_albums_projection_album_id ON apple_albums(projection_album_id)"
                )
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE apple_tracks ADD COLUMN work_name TEXT")
                connection.execSQL("ALTER TABLE apple_tracks ADD COLUMN movement_name TEXT")
                connection.execSQL("ALTER TABLE apple_tracks ADD COLUMN movement_number INTEGER")
                connection.execSQL("ALTER TABLE apple_tracks ADD COLUMN movement_count INTEGER")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS apple_playlists (
                        apple_playlist_id TEXT NOT NULL PRIMARY KEY,
                        local_playlist_id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        curator_name TEXT,
                        curator_id TEXT,
                        artwork_url_template TEXT,
                        description TEXT,
                        storefront TEXT NOT NULL DEFAULT 'us',
                        last_synced_at INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_apple_playlists_local_playlist_id ON apple_playlists(local_playlist_id)"
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS apple_playlist_tracks (
                        apple_playlist_id TEXT NOT NULL,
                        sort_order INTEGER NOT NULL,
                        apple_track_id TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist_name TEXT NOT NULL,
                        album_name TEXT NOT NULL,
                        album_catalog_id TEXT,
                        composer_name TEXT,
                        work_name TEXT,
                        movement_name TEXT,
                        isrc TEXT,
                        artwork_url_template TEXT,
                        duration_ms INTEGER NOT NULL DEFAULT 0,
                        content_rating TEXT,
                        PRIMARY KEY(apple_playlist_id, sort_order)
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_apple_playlist_tracks_apple_playlist_id ON apple_playlist_tracks(apple_playlist_id)"
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_apple_playlist_tracks_apple_track_id ON apple_playlist_tracks(apple_track_id)"
                )
            }
        }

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
