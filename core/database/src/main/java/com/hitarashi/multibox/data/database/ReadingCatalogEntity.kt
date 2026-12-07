package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "reading_series",
    indices = [
        Index(value = ["title"]),
        Index(value = ["anilist_id"]),
        Index(value = ["mal_id"]),
        Index(value = ["md_id"]),
        Index(value = ["mu_id"]),
        Index(value = ["updated_at"])
    ]
)
data class ReadingSeriesEntity(
    @PrimaryKey
    @ColumnInfo(name = "series_key")
    val seriesKey: String,
    @ColumnInfo(name = "reading_type")
    val readingType: String,
    @ColumnInfo(name = "anilist_id")
    val anilistId: String? = null,
    @ColumnInfo(name = "mal_id")
    val malId: String? = null,
    @ColumnInfo(name = "kitsu_id")
    val kitsuId: String? = null,
    @ColumnInfo(name = "mu_id")
    val muId: String? = null,
    @ColumnInfo(name = "md_id")
    val mdId: String? = null,
    @ColumnInfo(name = "cv_id")
    val cvId: String? = null,
    @ColumnInfo(name = "metron_id")
    val metronId: String? = null,
    @ColumnInfo(name = "nu_id")
    val nuId: String? = null,
    @ColumnInfo(name = "shikimori_id")
    val shikimoriId: String? = null,
    @ColumnInfo(name = "bangumi_id")
    val bangumiId: String? = null,
    @ColumnInfo(name = "isbn")
    val isbn: String? = null,
    @ColumnInfo(name = "ol_id")
    val olId: String? = null,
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
    @ColumnInfo(name = "cover_url")
    val coverUrl: String? = null,
    @ColumnInfo(name = "banner_url")
    val bannerUrl: String? = null,
    @ColumnInfo(name = "authors_csv")
    val authorsCsv: String = "",
    @ColumnInfo(name = "artists_csv")
    val artistsCsv: String = "",
    @ColumnInfo(name = "publishers_csv")
    val publishersCsv: String = "",
    @ColumnInfo(name = "genres_csv")
    val genresCsv: String = "",
    @ColumnInfo(name = "tags_csv")
    val tagsCsv: String = "",
    @ColumnInfo(name = "status")
    val status: String? = null,
    @ColumnInfo(name = "chapters_count")
    val chaptersCount: Int? = null,
    @ColumnInfo(name = "volumes_count")
    val volumesCount: Int? = null,
    @ColumnInfo(name = "rating")
    val rating: Float? = null,
    @ColumnInfo(name = "provider_ratings_json")
    val providerRatingsJson: String = "",
    @ColumnInfo(name = "artwork_options_json")
    val artworkOptionsJson: String = "",
    @ColumnInfo(name = "chapter_titles_json", defaultValue = "{}")
    val chapterTitlesJson: String = "{}",
    @ColumnInfo(name = "recommended_direction")
    val recommendedDirection: String = "rtl",
    @ColumnInfo(name = "user_direction_override")
    val userDirectionOverride: String? = null,
    @ColumnInfo(name = "is_in_library")
    val isInLibrary: Boolean = false,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "user_rating")
    val userRating: Int? = null,
    @ColumnInfo(name = "metadata_fetched_at", defaultValue = "0")
    val metadataFetchedAt: Long = 0L,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reading_chapters",
    indices = [
        Index(value = ["series_key"]),
        Index(value = ["telegram_chat_id", "telegram_message_id"], unique = true)
    ]
)
data class ReadingChapterEntity(
    @PrimaryKey
    @ColumnInfo(name = "chapter_key")
    val chapterKey: String,
    @ColumnInfo(name = "series_key")
    val seriesKey: String,
    @ColumnInfo(name = "telegram_chat_id")
    val telegramChatId: Long,
    @ColumnInfo(name = "telegram_message_id")
    val telegramMessageId: Long,
    @ColumnInfo(name = "telegram_file_id")
    val telegramFileId: Int,
    @ColumnInfo(name = "telegram_unique_file_id")
    val telegramUniqueFileId: String = "",
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String? = null,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long = 0L,
    @ColumnInfo(name = "reading_type")
    val readingType: String,
    @ColumnInfo(name = "volume_number")
    val volumeNumber: Float? = null,
    @ColumnInfo(name = "chapter_number")
    val chapterNumber: Float? = null,
    @ColumnInfo(name = "chapter_range_start")
    val chapterRangeStart: Float? = null,
    @ColumnInfo(name = "chapter_range_end")
    val chapterRangeEnd: Float? = null,
    @ColumnInfo(name = "title")
    val title: String? = null,
    @ColumnInfo(name = "color_mode")
    val colorMode: String? = null,
    @ColumnInfo(name = "lang")
    val lang: String? = null,
    @ColumnInfo(name = "release_group")
    val releaseGroup: String? = null,
    @ColumnInfo(name = "edition")
    val edition: String? = null,
    @ColumnInfo(name = "direction")
    val direction: String = "rtl",
    @ColumnInfo(name = "page_layout")
    val pageLayout: String = "single",
    @ColumnInfo(name = "page_count")
    val pageCount: Int? = null,
    @ColumnInfo(name = "extra_category")
    val extraCategory: String? = null,
    @ColumnInfo(name = "extra_name")
    val extraName: String? = null,
    @ColumnInfo(name = "extra_id")
    val extraId: String? = null,
    @ColumnInfo(name = "local_path")
    val localPath: String? = null,
    @ColumnInfo(name = "date_epoch_sec")
    val dateEpochSec: Long = 0L,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reading_progress",
    indices = [
        Index(value = ["series_key", "last_read_at"])
    ]
)
data class ReadingProgressEntity(
    @PrimaryKey
    @ColumnInfo(name = "chapter_key")
    val chapterKey: String,
    @ColumnInfo(name = "series_key")
    val seriesKey: String,
    @ColumnInfo(name = "chapter_number")
    val chapterNumber: Float = 0f,
    @ColumnInfo(name = "current_page")
    val currentPage: Int = 0,
    @ColumnInfo(name = "total_pages")
    val totalPages: Int = 0,
    @ColumnInfo(name = "is_read")
    val isRead: Boolean = false,
    @ColumnInfo(name = "last_read_at")
    val lastReadAt: Long = System.currentTimeMillis()
)

data class ReadingSeriesWithChapters(
    @Embedded
    val series: ReadingSeriesEntity,
    @Relation(
        parentColumn = "series_key",
        entityColumn = "series_key"
    )
    val chapters: List<ReadingChapterEntity>,
    @Relation(
        parentColumn = "series_key",
        entityColumn = "series_key"
    )
    val progress: List<ReadingProgressEntity>
)
