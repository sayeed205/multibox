package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "media_titles",
    indices = [
        Index(value = ["media_type"]),
        Index(value = ["title"]),
        Index(value = ["updated_at"])
    ]
)
data class MediaTitleEntity(
    @PrimaryKey
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "original_title")
    val originalTitle: String? = null,
    @ColumnInfo(name = "overview")
    val overview: String? = null,
    @ColumnInfo(name = "release_year")
    val releaseYear: Int? = null,
    @ColumnInfo(name = "end_year")
    val endYear: Int? = null,
    @ColumnInfo(name = "poster_url")
    val posterUrl: String? = null,
    @ColumnInfo(name = "backdrop_url")
    val backdropUrl: String? = null,
    @ColumnInfo(name = "banner_url")
    val bannerUrl: String? = null,
    @ColumnInfo(name = "logo_url")
    val logoUrl: String? = null,
    @ColumnInfo(name = "thumb_url")
    val thumbUrl: String? = null,
    @ColumnInfo(name = "genres_json")
    val genresJson: String = "[]",
    @ColumnInfo(name = "rating")
    val rating: Float? = null,
    @ColumnInfo(name = "ratings_json", defaultValue = "[]")
    val ratingsJson: String = "[]",
    @ColumnInfo(name = "artwork_options_json", defaultValue = "[]")
    val artworkOptionsJson: String = "[]",
    @ColumnInfo(name = "seasons_json", defaultValue = "[]")
    val seasonsJson: String = "[]",
    @ColumnInfo(name = "status")
    val status: String? = null,
    @ColumnInfo(name = "total_episodes")
    val totalEpisodes: Int? = null,
    @ColumnInfo(name = "tmdb_id")
    val tmdbId: String? = null,
    @ColumnInfo(name = "imdb_id")
    val imdbId: String? = null,
    @ColumnInfo(name = "anilist_id")
    val anilistId: String? = null,
    @ColumnInfo(name = "mal_id")
    val malId: String? = null,
    @ColumnInfo(name = "tvdb_id")
    val tvdbId: String? = null,
    @ColumnInfo(name = "kitsu_id")
    val kitsuId: String? = null,
    @ColumnInfo(name = "shikimori_id")
    val shikimoriId: String? = null,
    @ColumnInfo(name = "bangumi_id")
    val bangumiId: String? = null,
    @ColumnInfo(name = "is_favorite", defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "is_watchlist", defaultValue = "0")
    val isWatchlist: Boolean = false,
    @ColumnInfo(name = "metadata_fetched_at")
    val metadataFetchedAt: Long = 0L,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = 0L
)

@Entity(
    tableName = "media_title_tokens",
    primaryKeys = ["title_key", "token"],
    foreignKeys = [
        ForeignKey(
            entity = MediaTitleEntity::class,
            parentColumns = ["title_key"],
            childColumns = ["title_key"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["token"]),
        Index(value = ["title_key"])
    ]
)
data class MediaTitleTokenEntity(
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "token")
    val token: String
)

@Entity(
    tableName = "media_episodes",
    indices = [
        Index(value = ["title_key"]),
        Index(value = ["title_key", "season_number", "episode_number"])
    ]
)
data class MediaEpisodeEntity(
    @PrimaryKey
    @ColumnInfo(name = "episode_key")
    val episodeKey: String,
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "season_number")
    val seasonNumber: Int,
    @ColumnInfo(name = "episode_number")
    val episodeNumber: Int,
    @ColumnInfo(name = "episode_title")
    val episodeTitle: String? = null,
    @ColumnInfo(name = "overview")
    val overview: String? = null,
    @ColumnInfo(name = "still_url")
    val stillUrl: String? = null,
    @ColumnInfo(name = "air_date")
    val airDate: String? = null,
    @ColumnInfo(name = "runtime_minutes")
    val runtimeMinutes: Int? = null,
    @ColumnInfo(name = "rating")
    val rating: Float? = null,
    @ColumnInfo(name = "is_favorite", defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "is_extra", defaultValue = "0")
    val isExtra: Boolean = false,
    @ColumnInfo(name = "extra_category")
    val extraCategory: String? = null,
    @ColumnInfo(name = "metadata_fetched_at")
    val metadataFetchedAt: Long = 0L
)

@Entity(
    tableName = "telegram_media_streams",
    primaryKeys = ["telegram_chat_id", "telegram_message_id"],
    indices = [
        Index(value = ["episode_key"]),
        Index(value = ["title_key"]),
        Index(value = ["kind"])
    ]
)
data class TelegramMediaStreamEntity(
    @ColumnInfo(name = "episode_key")
    val episodeKey: String,
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "season_number")
    val seasonNumber: Int,
    @ColumnInfo(name = "episode_number")
    val episodeNumber: Int,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "lang")
    val lang: String? = null,
    @ColumnInfo(name = "font_title")
    val fontTitle: String? = null,
    @ColumnInfo(name = "telegram_chat_id")
    val telegramChatId: Long,
    @ColumnInfo(name = "telegram_message_id")
    val telegramMessageId: Long,
    @ColumnInfo(name = "file_id")
    val fileId: Int,
    @ColumnInfo(name = "unique_file_id")
    val uniqueFileId: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String? = null,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long = 0L,
    @ColumnInfo(name = "duration_sec")
    val durationSec: Int = 0,
    @ColumnInfo(name = "width")
    val width: Int = 0,
    @ColumnInfo(name = "height")
    val height: Int = 0,
    @ColumnInfo(name = "quality_label")
    val qualityLabel: String = "",
    @ColumnInfo(name = "segments_json", defaultValue = "")
    val segmentsJson: String = "",
    @ColumnInfo(name = "local_path")
    val localPath: String? = null,
    @ColumnInfo(name = "date_epoch_sec")
    val dateEpochSec: Long = 0L
)

@Entity(
    tableName = "media_watch_progress",
    indices = [
        Index(value = ["title_key"]),
        Index(value = ["last_watched_at"])
    ]
)
data class MediaWatchProgressEntity(
    @PrimaryKey
    @ColumnInfo(name = "episode_key")
    val episodeKey: String,
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "season_number")
    val seasonNumber: Int,
    @ColumnInfo(name = "episode_number")
    val episodeNumber: Int,
    @ColumnInfo(name = "position_ms")
    val positionMs: Long = 0L,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "is_watched")
    val isWatched: Boolean = false,
    @ColumnInfo(name = "last_watched_at")
    val lastWatchedAt: Long = 0L,
    @ColumnInfo(name = "preferred_video_quality")
    val preferredVideoQuality: String? = null,
    @ColumnInfo(name = "preferred_audio_lang")
    val preferredAudioLang: String? = null,
    @ColumnInfo(name = "preferred_sub_lang")
    val preferredSubLang: String? = null
)

data class MediaTitleWithEpisodesRelation(
    @Embedded
    val title: MediaTitleEntity,
    @Relation(
        parentColumn = "title_key",
        entityColumn = "title_key"
    )
    val episodes: List<MediaEpisodeEntity>,
    @Relation(
        parentColumn = "title_key",
        entityColumn = "title_key"
    )
    val streams: List<TelegramMediaStreamEntity>,
    @Relation(
        parentColumn = "title_key",
        entityColumn = "title_key"
    )
    val progress: List<MediaWatchProgressEntity>
)

@Entity(
    tableName = "pending_media_scrobbles",
    indices = [
        Index(value = ["provider", "created_at_ms"])
    ]
)
data class PendingMediaScrobbleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "provider")
    val provider: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "tmdb_id")
    val tmdbId: String? = null,
    @ColumnInfo(name = "imdb_id")
    val imdbId: String? = null,
    @ColumnInfo(name = "anilist_id")
    val anilistId: String? = null,
    @ColumnInfo(name = "mal_id")
    val malId: String? = null,
    @ColumnInfo(name = "tvdb_id")
    val tvdbId: String? = null,
    @ColumnInfo(name = "season_number")
    val seasonNumber: Int = 0,
    @ColumnInfo(name = "episode_number")
    val episodeNumber: Int = 0,
    @ColumnInfo(name = "progress_percent")
    val progressPercent: Float = 100f,
    @ColumnInfo(name = "watched_at_epoch_sec")
    val watchedAtEpochSec: Long,
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean = true,
    @ColumnInfo(name = "attempts", defaultValue = "0")
    val attempts: Int = 0,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long
)

@Entity(
    tableName = "video_lists",
    indices = [
        Index(value = ["updated_at"])
    ]
)
data class VideoListEntity(
    @PrimaryKey
    @ColumnInfo(name = "list_key")
    val listKey: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "media_type_scope", defaultValue = "all")
    val mediaTypeScope: String = "all",
    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "video_list_items",
    primaryKeys = ["list_key", "title_key"],
    indices = [
        Index(value = ["title_key"]),
        Index(value = ["list_key", "added_at"])
    ]
)
data class VideoListItemEntity(
    @ColumnInfo(name = "list_key")
    val listKey: String,
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "added_at")
    val addedAt: Long = System.currentTimeMillis()
)

data class VideoListWithItemsRelation(
    @Embedded
    val list: VideoListEntity,
    @Relation(
        parentColumn = "list_key",
        entityColumn = "list_key"
    )
    val items: List<VideoListItemEntity>
)

@Entity(
    tableName = "media_credits_cache",
    primaryKeys = ["title_key", "scope_key"],
    indices = [
        Index(value = ["title_key"]),
        Index(value = ["fetched_at"])
    ]
)
data class MediaCreditsCacheEntity(
    @ColumnInfo(name = "title_key")
    val titleKey: String,
    @ColumnInfo(name = "scope_key")
    val scopeKey: String,
    @ColumnInfo(name = "bundle_json")
    val bundleJson: String,
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "person_profiles_cache",
    indices = [
        Index(value = ["fetched_at"])
    ]
)
data class PersonProfileCacheEntity(
    @PrimaryKey
    @ColumnInfo(name = "person_key")
    val personKey: String,
    @ColumnInfo(name = "profile_json")
    val profileJson: String,
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long = System.currentTimeMillis()
)
