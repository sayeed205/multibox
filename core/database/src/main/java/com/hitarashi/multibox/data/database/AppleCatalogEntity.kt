package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import org.json.JSONArray

@Entity(
    tableName = "apple_tracks",
    indices = [
        Index(value = ["title"]),
        Index(value = ["artist_name"]),
        Index(value = ["album_catalog_id"])
    ]
)
data class AppleTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "album_name")
    val albumName: String,
    @ColumnInfo(name = "composer_name")
    val composerName: String? = null,
    @ColumnInfo(name = "work_name")
    val workName: String? = null,
    @ColumnInfo(name = "movement_name")
    val movementName: String? = null,
    @ColumnInfo(name = "movement_number")
    val movementNumber: Int? = null,
    @ColumnInfo(name = "movement_count")
    val movementCount: Int? = null,
    @ColumnInfo(name = "genres_json")
    val genresJson: String = "[]",
    @ColumnInfo(name = "release_date")
    val releaseDate: String? = null,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int = 0,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int = 1,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "isrc")
    val isrc: String? = null,
    @ColumnInfo(name = "artwork_url_template")
    val artworkUrlTemplate: String? = null,
    @ColumnInfo(name = "artwork_bg_color")
    val artworkBgColor: String? = null,
    @ColumnInfo(name = "artwork_text_color")
    val artworkTextColor: String? = null,
    @ColumnInfo(name = "audio_traits_json")
    val audioTraitsJson: String = "[]",
    @ColumnInfo(name = "content_rating")
    val contentRating: String? = null,
    @ColumnInfo(name = "has_lyrics")
    val hasLyrics: Boolean = false,
    @ColumnInfo(name = "is_apple_digital_master")
    val isAppleDigitalMaster: Boolean = false,
    @ColumnInfo(name = "album_catalog_id")
    val albumCatalogId: String? = null,
    @ColumnInfo(name = "artist_catalog_ids_json")
    val artistCatalogIdsJson: String = "[]",
    @ColumnInfo(name = "storefront")
    val storefront: String = "us",
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long = 0L,
    @ColumnInfo(name = "url")
    val url: String? = null
)

@Entity(
    tableName = "apple_artists",
    indices = [
        Index(value = ["name"]),
        Index(value = ["projection_artist_id"])
    ]
)
data class AppleArtistEntity(
    @PrimaryKey
    @ColumnInfo(name = "artist_id")
    val artistId: String,
    @ColumnInfo(name = "projection_artist_id")
    val projectionArtistId: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "artwork_url_template")
    val artworkUrlTemplate: String? = null,
    @ColumnInfo(name = "artwork_bg_color")
    val artworkBgColor: String? = null,
    @ColumnInfo(name = "artwork_text_color")
    val artworkTextColor: String? = null,
    @ColumnInfo(name = "genres_json")
    val genresJson: String = "[]",
    @ColumnInfo(name = "bio")
    val bio: String? = null,
    @ColumnInfo(name = "editorial_notes_short")
    val editorialNotesShort: String? = null,
    @ColumnInfo(name = "editorial_notes_standard")
    val editorialNotesStandard: String? = null,
    @ColumnInfo(name = "origin")
    val origin: String? = null,
    @ColumnInfo(name = "url")
    val url: String? = null,
    @ColumnInfo(name = "storefront")
    val storefront: String = "us",
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long = 0L
)

@Entity(
    tableName = "apple_albums",
    indices = [
        Index(value = ["title"]),
        Index(value = ["projection_album_id"])
    ]
)
data class AppleAlbumEntity(
    @PrimaryKey
    @ColumnInfo(name = "album_id")
    val albumId: String,
    @ColumnInfo(name = "projection_album_id")
    val projectionAlbumId: Long = 0L,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "artist_catalog_ids_json")
    val artistCatalogIdsJson: String = "[]",
    @ColumnInfo(name = "artwork_url_template")
    val artworkUrlTemplate: String? = null,
    @ColumnInfo(name = "artwork_bg_color")
    val artworkBgColor: String? = null,
    @ColumnInfo(name = "artwork_text_color")
    val artworkTextColor: String? = null,
    @ColumnInfo(name = "release_date")
    val releaseDate: String? = null,
    @ColumnInfo(name = "track_count")
    val trackCount: Int = 0,
    @ColumnInfo(name = "genres_json")
    val genresJson: String = "[]",
    @ColumnInfo(name = "record_label")
    val recordLabel: String? = null,
    @ColumnInfo(name = "copyright")
    val copyright: String? = null,
    @ColumnInfo(name = "editorial_notes_short")
    val editorialNotesShort: String? = null,
    @ColumnInfo(name = "editorial_notes_standard")
    val editorialNotesStandard: String? = null,
    @ColumnInfo(name = "audio_traits_json")
    val audioTraitsJson: String = "[]",
    @ColumnInfo(name = "is_single")
    val isSingle: Boolean = false,
    @ColumnInfo(name = "is_compilation")
    val isCompilation: Boolean = false,
    @ColumnInfo(name = "is_complete")
    val isComplete: Boolean = true,
    @ColumnInfo(name = "is_mastered_for_itunes")
    val isMasteredForItunes: Boolean = false,
    @ColumnInfo(name = "content_rating")
    val contentRating: String? = null,
    @ColumnInfo(name = "upc")
    val upc: String? = null,
    @ColumnInfo(name = "url")
    val url: String? = null,
    @ColumnInfo(name = "storefront")
    val storefront: String = "us",
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long = 0L
)

@Entity(
    tableName = "telegram_track_variants",
    primaryKeys = ["apple_track_id", "codec"],
    indices = [
        Index(value = ["apple_track_id"]),
        Index(value = ["telegram_chat_id"])
    ]
)
data class TelegramTrackVariantEntity(
    @ColumnInfo(name = "apple_track_id")
    val appleTrackId: String,
    @ColumnInfo(name = "codec")
    val codec: String,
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
    @ColumnInfo(name = "local_path")
    val localPath: String? = null,
    @ColumnInfo(name = "added_at")
    val addedAt: Long = 0L
)

@Entity(
    tableName = "apple_playlists",
    indices = [
        Index(value = ["local_playlist_id"], unique = true)
    ]
)
data class ApplePlaylistEntity(
    @PrimaryKey
    @ColumnInfo(name = "apple_playlist_id")
    val applePlaylistId: String,
    @ColumnInfo(name = "local_playlist_id")
    val localPlaylistId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "curator_name")
    val curatorName: String? = null,
    @ColumnInfo(name = "curator_id")
    val curatorId: String? = null,
    @ColumnInfo(name = "artwork_url_template")
    val artworkUrlTemplate: String? = null,
    @ColumnInfo(name = "description")
    val description: String? = null,
    @ColumnInfo(name = "storefront")
    val storefront: String = "us",
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long = 0L
)

@Entity(
    tableName = "apple_playlist_tracks",
    primaryKeys = ["apple_playlist_id", "sort_order"],
    indices = [
        Index(value = ["apple_playlist_id"]),
        Index(value = ["apple_track_id"])
    ]
)
data class ApplePlaylistTrackEntity(
    @ColumnInfo(name = "apple_playlist_id")
    val applePlaylistId: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "apple_track_id")
    val appleTrackId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "album_name")
    val albumName: String,
    @ColumnInfo(name = "album_catalog_id")
    val albumCatalogId: String? = null,
    @ColumnInfo(name = "composer_name")
    val composerName: String? = null,
    @ColumnInfo(name = "work_name")
    val workName: String? = null,
    @ColumnInfo(name = "movement_name")
    val movementName: String? = null,
    @ColumnInfo(name = "isrc")
    val isrc: String? = null,
    @ColumnInfo(name = "artwork_url_template")
    val artworkUrlTemplate: String? = null,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "content_rating")
    val contentRating: String? = null
)

data class AppleTrackWithVariantsRelation(
    @Embedded val track: AppleTrackEntity,
    @Relation(
        parentColumn = "track_id",
        entityColumn = "apple_track_id"
    )
    val variants: List<TelegramTrackVariantEntity>
)

private fun parseStringArray(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
}.getOrDefault(emptyList())

private fun encodeStringArray(values: List<String>): String =
    JSONArray().apply { values.forEach { put(it) } }.toString()

fun AppleTrackEntity.toDomainModel(): AppleMusicTrackMetadata = AppleMusicTrackMetadata(
    trackId = trackId,
    title = title,
    artistName = artistName,
    albumName = albumName,
    composerName = composerName,
    workName = workName,
    movementName = movementName,
    movementNumber = movementNumber,
    movementCount = movementCount,
    genres = parseStringArray(genresJson),
    releaseDate = releaseDate,
    trackNumber = trackNumber,
    discNumber = discNumber,
    durationMs = durationMs,
    isrc = isrc,
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    audioTraits = parseStringArray(audioTraitsJson),
    contentRating = contentRating,
    hasLyrics = hasLyrics,
    isAppleDigitalMaster = isAppleDigitalMaster,
    albumCatalogId = albumCatalogId,
    artistCatalogIds = parseStringArray(artistCatalogIdsJson),
    storefront = storefront,
    fetchedAt = fetchedAt,
    url = url
)

fun AppleMusicTrackMetadata.toEntity(): AppleTrackEntity = AppleTrackEntity(
    trackId = trackId,
    title = title,
    artistName = artistName,
    albumName = albumName,
    composerName = composerName,
    workName = workName,
    movementName = movementName,
    movementNumber = movementNumber,
    movementCount = movementCount,
    genresJson = encodeStringArray(genres),
    releaseDate = releaseDate,
    trackNumber = trackNumber,
    discNumber = discNumber,
    durationMs = durationMs,
    isrc = isrc,
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    audioTraitsJson = encodeStringArray(audioTraits),
    contentRating = contentRating,
    hasLyrics = hasLyrics,
    isAppleDigitalMaster = isAppleDigitalMaster,
    albumCatalogId = albumCatalogId,
    artistCatalogIdsJson = encodeStringArray(artistCatalogIds),
    storefront = storefront,
    fetchedAt = fetchedAt,
    url = url
)

fun AppleArtistEntity.toDomainModel(): AppleMusicArtistSummary = AppleMusicArtistSummary(
    artistId = artistId,
    name = name,
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    genres = parseStringArray(genresJson),
    bio = bio,
    editorialNotesShort = editorialNotesShort,
    editorialNotesStandard = editorialNotesStandard,
    origin = origin,
    url = url,
    storefront = storefront,
    fetchedAt = fetchedAt
)

fun AppleMusicArtistSummary.toEntity(projectionArtistId: Long): AppleArtistEntity = AppleArtistEntity(
    artistId = artistId,
    projectionArtistId = projectionArtistId,
    name = name,
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    genresJson = encodeStringArray(genres),
    bio = bio,
    editorialNotesShort = editorialNotesShort,
    editorialNotesStandard = editorialNotesStandard,
    origin = origin,
    url = url,
    storefront = storefront,
    fetchedAt = fetchedAt
)

fun AppleAlbumEntity.toDomainModel(): AppleMusicAlbumSummary = AppleMusicAlbumSummary(
    albumId = albumId,
    title = title,
    artistName = artistName,
    artistCatalogIds = parseStringArray(artistCatalogIdsJson),
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    releaseDate = releaseDate,
    trackCount = trackCount,
    genres = parseStringArray(genresJson),
    recordLabel = recordLabel,
    copyright = copyright,
    editorialNotesShort = editorialNotesShort,
    editorialNotesStandard = editorialNotesStandard,
    audioTraits = parseStringArray(audioTraitsJson),
    isSingle = isSingle,
    isCompilation = isCompilation,
    isComplete = isComplete,
    isMasteredForItunes = isMasteredForItunes,
    contentRating = contentRating,
    upc = upc,
    url = url,
    storefront = storefront,
    fetchedAt = fetchedAt
)

fun AppleMusicAlbumSummary.toEntity(projectionAlbumId: Long): AppleAlbumEntity = AppleAlbumEntity(
    albumId = albumId,
    projectionAlbumId = projectionAlbumId,
    title = title,
    artistName = artistName,
    artistCatalogIdsJson = encodeStringArray(artistCatalogIds),
    artworkUrlTemplate = artworkUrlTemplate,
    artworkBgColor = artworkBgColor,
    artworkTextColor = artworkTextColor,
    releaseDate = releaseDate,
    trackCount = trackCount,
    genresJson = encodeStringArray(genres),
    recordLabel = recordLabel,
    copyright = copyright,
    editorialNotesShort = editorialNotesShort,
    editorialNotesStandard = editorialNotesStandard,
    audioTraitsJson = encodeStringArray(audioTraits),
    isSingle = isSingle,
    isCompilation = isCompilation,
    isComplete = isComplete,
    isMasteredForItunes = isMasteredForItunes,
    contentRating = contentRating,
    upc = upc,
    url = url,
    storefront = storefront,
    fetchedAt = fetchedAt
)

fun TelegramTrackVariantEntity.toDomainModel(): AppleMusicAudioVariant = AppleMusicAudioVariant(
    appleTrackId = appleTrackId,
    codec = codec,
    telegramChatId = telegramChatId,
    telegramMessageId = telegramMessageId,
    fileId = fileId,
    uniqueFileId = uniqueFileId,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    durationSec = durationSec,
    localPath = localPath,
    addedAt = addedAt
)

fun AppleMusicAudioVariant.toEntity(): TelegramTrackVariantEntity = TelegramTrackVariantEntity(
    appleTrackId = appleTrackId,
    codec = codec,
    telegramChatId = telegramChatId,
    telegramMessageId = telegramMessageId,
    fileId = fileId,
    uniqueFileId = uniqueFileId,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    durationSec = durationSec,
    localPath = localPath,
    addedAt = addedAt
)

fun AppleTrackWithVariantsRelation.toDomainModel(
    dolbySupported: Boolean,
    preferredCodec: TelegramPreferredCodec = TelegramPreferredCodec.AUTO
): AppleMusicTrackWithVariants {
    val domainVariants = variants.map { it.toDomainModel() }
        .sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
    return AppleMusicTrackWithVariants(
        appleTrackId = track.trackId,
        metadata = track.toDomainModel(),
        variants = domainVariants,
        preferredVariant = AudioCodecVariantSelector.selectDefault(domainVariants, dolbySupported, preferredCodec)
    )
}
