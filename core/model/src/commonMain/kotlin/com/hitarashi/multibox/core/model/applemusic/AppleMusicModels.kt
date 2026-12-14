package com.hitarashi.multibox.core.model.applemusic

import io.ktor.http.parseUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class ParsedTrackCaption(
    val trackId: String,
    val codec: String
)

data class AppleMusicAudioVariant(
    val appleTrackId: String,
    val codec: String,
    val telegramChatId: Long,
    val telegramMessageId: Long,
    val fileId: Int,
    val uniqueFileId: String,
    val fileName: String,
    val mimeType: String? = null,
    val fileSizeBytes: Long = 0L,
    val durationSec: Int = 0,
    val localPath: String? = null,
    val addedAt: Long = 0L
) {
    val codecBadge: String
        get() = AudioCodecVariantSelector.displayLabel(codec)
}

fun formatAppleArtworkUrl(template: String?, sizePx: Int = 1200): String? {
    val raw = template?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val dim = sizePx.coerceIn(64, 3000).toString()
    return raw
        .replace("{w}", dim, ignoreCase = true)
        .replace("{h}", dim, ignoreCase = true)
        .replace("{f}", "jpg", ignoreCase = true)
}

data class AppleMusicArtistSummary(
    val artistId: String,
    val name: String,
    val artworkUrlTemplate: String? = null,
    val artworkBgColor: String? = null,
    val artworkTextColor: String? = null,
    val genres: List<String> = emptyList(),
    val bio: String? = null,
    val editorialNotesShort: String? = null,
    val editorialNotesStandard: String? = null,
    val origin: String? = null,
    val url: String? = null,
    val storefront: String = "us",
    val fetchedAt: Long = 0L
) {
    fun artworkUrl(sizePx: Int = 800): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

data class AppleMusicAlbumSummary(
    val albumId: String,
    val title: String,
    val artistName: String,
    val artistCatalogIds: List<String> = emptyList(),
    val artworkUrlTemplate: String? = null,
    val artworkBgColor: String? = null,
    val artworkTextColor: String? = null,
    val releaseDate: String? = null,
    val trackCount: Int = 0,
    val genres: List<String> = emptyList(),
    val recordLabel: String? = null,
    val copyright: String? = null,
    val editorialNotesShort: String? = null,
    val editorialNotesStandard: String? = null,
    val audioTraits: List<String> = emptyList(),
    val isSingle: Boolean = false,
    val isCompilation: Boolean = false,
    val isComplete: Boolean = true,
    val isMasteredForItunes: Boolean = false,
    val contentRating: String? = null,
    val upc: String? = null,
    val url: String? = null,
    val storefront: String = "us",
    val fetchedAt: Long = 0L
) {
    fun artworkUrl(sizePx: Int = 1200): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

data class AppleMusicCuratorSummary(
    val curatorId: String,
    val name: String,
    val isAppleCurator: Boolean = true,
    val artworkUrlTemplate: String? = null,
    val editorialNotesShort: String? = null,
    val editorialNotesStandard: String? = null,
    val url: String? = null,
    val storefront: String = "us"
) {
    fun artworkUrl(sizePx: Int = 900): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

data class AppleMusicPlaylistSummary(
    val playlistId: String,
    val name: String,
    val curatorName: String? = null,
    val curatorId: String? = null,
    val artworkUrlTemplate: String? = null,
    val descriptionShort: String? = null,
    val descriptionStandard: String? = null,
    val lastModifiedDate: String? = null,
    val isChart: Boolean = false,
    val audioTraits: List<String> = emptyList(),
    val url: String? = null,
    val storefront: String = "us"
) {
    fun artworkUrl(sizePx: Int = 1000): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

data class AppleMusicPlaylistDetail(
    val playlist: AppleMusicPlaylistSummary,
    val curator: AppleMusicCuratorSummary? = null,
    val tracks: List<AppleMusicTrackMetadata> = emptyList()
)

data class AppleMusicCuratorDetail(
    val curator: AppleMusicCuratorSummary,
    val playlists: List<AppleMusicPlaylistSummary> = emptyList()
)

data class AppleMusicGenre(
    val genreId: String,
    val name: String
)

data class AppleMusicChartsResult(
    val storefront: String = "us",
    val genreId: String? = null,
    val songs: List<AppleMusicTrackMetadata> = emptyList(),
    val albums: List<AppleMusicAlbumSummary> = emptyList(),
    val playlists: List<AppleMusicPlaylistSummary> = emptyList()
)

data class AppleMusicStationDetail(
    val stationId: String,
    val name: String,
    val providerName: String? = null,
    val isLive: Boolean = false,
    val requiresSubscription: Boolean = true,
    val artworkUrlTemplate: String? = null,
    val editorialNotesShort: String? = null,
    val editorialNotesStandard: String? = null,
    val url: String? = null,
    val storefront: String = "us"
) {
    fun artworkUrl(sizePx: Int = 1000): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

sealed interface AppleMusicLinkTarget {
    val rawUrl: String
    val storefront: String?
    val isClassical: Boolean

    data class Song(
        val trackId: String,
        val albumId: String? = null,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Album(
        val albumId: String,
        val highlightTrackId: String? = null,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Artist(
        val artistId: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Playlist(
        val playlistId: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Curator(
        val curatorId: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Station(
        val stationId: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Charts(
        val genreId: String? = null,
        val genreSlug: String? = null,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Search(
        val query: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget

    data class Unsupported(
        val reason: String,
        override val storefront: String? = null,
        override val isClassical: Boolean = false,
        override val rawUrl: String
    ) : AppleMusicLinkTarget
}

object AppleMusicLinkParser {
    private val APPLE_HOSTS = setOf(
        "music.apple.com",
        "geo.music.apple.com",
        "embed.music.apple.com",
        "classical.music.apple.com",
        "itunes.apple.com"
    )
    private val STOREFRONT_REGEX = Regex("^[a-z]{2}$")
    private val NUMERIC_ID_REGEX = Regex("^\\d+$")

    fun isAppleMusicUrl(raw: String?): Boolean {
        val candidate = raw?.trim() ?: return false
        val lower = candidate.lowercase()
        if (lower.startsWith("music://") || lower.startsWith("musics://")) return true
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val uri = parseUrl(candidate) ?: return false
        return uri.host.lowercase() in APPLE_HOSTS
    }

    fun parse(raw: String?): AppleMusicLinkTarget? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!isAppleMusicUrl(trimmed)) return null

        val normalized = when {
            trimmed.startsWith("musics://", ignoreCase = true) ->
                "https://" + trimmed.substring("musics://".length).trimStart('/')
            trimmed.startsWith("music://", ignoreCase = true) ->
                "https://" + trimmed.substring("music://".length).trimStart('/')
            else -> trimmed
        }
        val uri = parseUrl(normalized) ?: return null
        val host = uri.host.lowercase().takeIf { it.isNotBlank() } ?: return null
        if (host !in APPLE_HOSTS) return null

        val isClassical = host == "classical.music.apple.com"
        val rawSegments = uri.encodedPath
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val storefront = rawSegments.firstOrNull()
            ?.lowercase()
            ?.takeIf { STOREFRONT_REGEX.matches(it) }
        val segments = if (storefront != null) rawSegments.drop(1) else rawSegments
        val trackParam = uri.parameters["i"]?.takeIf { NUMERIC_ID_REGEX.matches(it) }

        val head = segments.firstOrNull()?.lowercase() ?: return AppleMusicLinkTarget.Charts(
            genreId = if (isClassical) "5" else null,
            storefront = storefront,
            isClassical = isClassical,
            rawUrl = trimmed
        )

        return when (head) {
            "music-video" -> AppleMusicLinkTarget.Unsupported(
                reason = "Music videos are not supported in MultiBox.",
                storefront = storefront,
                isClassical = isClassical,
                rawUrl = trimmed
            )
            "album", "recording" -> {
                val id = segments.lastOrNull()?.takeIf { NUMERIC_ID_REGEX.matches(it) }
                if (id != null && trackParam != null) {
                    AppleMusicLinkTarget.Song(
                        trackId = trackParam,
                        albumId = id,
                        storefront = storefront,
                        isClassical = isClassical,
                        rawUrl = trimmed
                    )
                } else if (id != null) {
                    AppleMusicLinkTarget.Album(
                        albumId = id,
                        storefront = storefront,
                        isClassical = isClassical,
                        rawUrl = trimmed
                    )
                } else {
                    AppleMusicLinkTarget.Unsupported("Missing album ID", storefront, isClassical, trimmed)
                }
            }
            "song" -> {
                val id = segments.lastOrNull()?.takeIf { NUMERIC_ID_REGEX.matches(it) }
                    ?: trackParam
                if (id != null) {
                    AppleMusicLinkTarget.Song(
                        trackId = id,
                        albumId = null,
                        storefront = storefront,
                        isClassical = isClassical,
                        rawUrl = trimmed
                    )
                } else {
                    AppleMusicLinkTarget.Unsupported("Missing track ID", storefront, isClassical, trimmed)
                }
            }
            "artist", "composer" -> {
                val id = segments.lastOrNull()?.takeIf { NUMERIC_ID_REGEX.matches(it) }
                if (id != null) {
                    AppleMusicLinkTarget.Artist(id, storefront, isClassical || head == "composer", trimmed)
                } else {
                    AppleMusicLinkTarget.Unsupported("Missing artist ID", storefront, isClassical, trimmed)
                }
            }
            "playlist" -> {
                val id = segments.lastOrNull()?.takeIf { it.startsWith("pl.") || it.isNotBlank() }
                if (id != null) {
                    AppleMusicLinkTarget.Playlist(id, storefront, isClassical, trimmed)
                } else {
                    AppleMusicLinkTarget.Unsupported("Missing playlist ID", storefront, isClassical, trimmed)
                }
            }
            "curator", "multi", "room", "grouping" -> {
                val id = segments.lastOrNull()?.takeIf { it.isNotBlank() }
                if (id != null && NUMERIC_ID_REGEX.matches(id)) {
                    AppleMusicLinkTarget.Curator(id, storefront, isClassical, trimmed)
                } else {
                    AppleMusicLinkTarget.Charts(
                        genreId = if (isClassical) "5" else null,
                        storefront = storefront,
                        isClassical = isClassical,
                        rawUrl = trimmed
                    )
                }
            }
            "station" -> {
                val id = segments.lastOrNull()?.takeIf { it.startsWith("ra.") || it.isNotBlank() }
                if (id != null) {
                    AppleMusicLinkTarget.Station(id, storefront, isClassical, trimmed)
                } else {
                    AppleMusicLinkTarget.Unsupported("Missing station ID", storefront, isClassical, trimmed)
                }
            }
            "charts", "browse", "new", "listen-now", "radio", "classical" -> {
                AppleMusicLinkTarget.Charts(
                    genreId = if (isClassical || head == "classical") "5" else null,
                    storefront = storefront,
                    isClassical = isClassical || head == "classical",
                    rawUrl = trimmed
                )
            }
            "genre" -> {
                val maybeId = segments.lastOrNull()?.takeIf { NUMERIC_ID_REGEX.matches(it) }
                val slug = segments.getOrNull(1)
                AppleMusicLinkTarget.Charts(
                    genreId = maybeId,
                    genreSlug = slug,
                    storefront = storefront,
                    isClassical = isClassical || maybeId == "5",
                    rawUrl = trimmed
                )
            }
            "search" -> {
                val decodedTerm = uri.parameters["term"].orEmpty()
                AppleMusicLinkTarget.Search(
                    query = decodedTerm,
                    storefront = storefront,
                    isClassical = isClassical,
                    rawUrl = trimmed
                )
            }
            "work", "works" -> {
                val slug = segments.lastOrNull()?.takeIf { it.isNotBlank() }?.replace('-', ' ') ?: "classical"
                AppleMusicLinkTarget.Search(
                    query = slug,
                    storefront = storefront,
                    isClassical = true,
                    rawUrl = trimmed
                )
            }
            "profile" -> AppleMusicLinkTarget.Unsupported(
                reason = "Apple Music user profiles require signing in on Apple Music.",
                storefront = storefront,
                isClassical = isClassical,
                rawUrl = trimmed
            )
            else -> AppleMusicLinkTarget.Charts(
                genreId = if (isClassical) "5" else null,
                storefront = storefront,
                isClassical = isClassical,
                rawUrl = trimmed
            )
        }
    }
}

data class AppleMusicTrackMetadata(
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumName: String,
    val composerName: String? = null,
    val workName: String? = null,
    val movementName: String? = null,
    val movementNumber: Int? = null,
    val movementCount: Int? = null,
    val genres: List<String> = emptyList(),
    val releaseDate: String? = null,
    val trackNumber: Int = 0,
    val discNumber: Int = 1,
    val durationMs: Long = 0L,
    val isrc: String? = null,
    val artworkUrlTemplate: String? = null,
    val artworkBgColor: String? = null,
    val artworkTextColor: String? = null,
    val audioTraits: List<String> = emptyList(),
    val contentRating: String? = null,
    val hasLyrics: Boolean = false,
    val isAppleDigitalMaster: Boolean = false,
    val albumCatalogId: String? = null,
    val artistCatalogIds: List<String> = emptyList(),
    val storefront: String = "us",
    val fetchedAt: Long = 0L,
    val url: String? = null,
    val artists: List<AppleMusicArtistSummary> = emptyList(),
    val albumSummary: AppleMusicAlbumSummary? = null
) {
    val isClassicalWork: Boolean
        get() = !workName.isNullOrBlank() || genres.any { it.contains("Classical", ignoreCase = true) }

    fun artworkUrl(sizePx: Int = 1200): String? = formatAppleArtworkUrl(artworkUrlTemplate, sizePx)
}

data class AppleMusicAlbumDetail(
    val album: AppleMusicAlbumSummary,
    val artists: List<AppleMusicArtistSummary> = emptyList(),
    val tracks: List<AppleMusicTrackMetadata> = emptyList()
)

data class AppleMusicArtistDetail(
    val artist: AppleMusicArtistSummary,
    val latestRelease: AppleMusicAlbumSummary? = null,
    val topSongs: List<AppleMusicTrackMetadata> = emptyList(),
    val essentialAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val fullAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val singlesAndEps: List<AppleMusicAlbumSummary> = emptyList(),
    val playlists: List<AppleMusicPlaylistSummary> = emptyList(),
    val liveAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val compilations: List<AppleMusicAlbumSummary> = emptyList(),
    val appearsOnAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val similarArtists: List<AppleMusicArtistSummary> = emptyList()
)

data class AppleMusicCatalogSearchResults(
    val songs: List<AppleMusicTrackMetadata> = emptyList(),
    val albums: List<AppleMusicAlbumSummary> = emptyList(),
    val artists: List<AppleMusicArtistSummary> = emptyList()
)

data class AppleMusicTrackWithVariants(
    val appleTrackId: String,
    val metadata: AppleMusicTrackMetadata?,
    val variants: List<AppleMusicAudioVariant>,
    val preferredVariant: AppleMusicAudioVariant?
)

object TrackCaptionParser {
    private val lenientJson = Json { isLenient = true; ignoreUnknownKeys = true }
    private val trackIdRegex = Regex("^[A-Za-z0-9._-]{1,64}$")

    fun normalizeCodec(raw: String): String? {
        val cleaned = raw.trim().lowercase().replace('_', '-')
        return when (cleaned) {
            "alac" -> "alac"
            "ec-3", "ec3", "e-ac-3", "eac3", "atmos", "dolby", "dolby-atmos" -> "ec-3"
            "aac", "m4a" -> "aac"
            else -> cleaned.takeIf { it.isNotBlank() }
        }
    }

    fun parse(caption: String?): ParsedTrackCaption? {
        if (caption.isNullOrBlank()) return null
        val start = caption.indexOf('{')
        val end = caption.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val candidate = caption.substring(start, end + 1)
        val obj = runCatching { lenientJson.parseToJsonElement(candidate) as? JsonObject }.getOrNull()
            ?: return null

        val rawTrackId = (obj["track_id"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?: (obj["trackId"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?: return null
        if (!trackIdRegex.matches(rawTrackId)) return null

        val rawCodec = (obj["codec"] as? JsonPrimitive)?.contentOrNull ?: return null
        val normalizedCodec = normalizeCodec(rawCodec) ?: return null

        return ParsedTrackCaption(trackId = rawTrackId, codec = normalizedCodec)
    }
}

object MusicChannelFileFilter {
    private val ARCHIVE_MIME_TYPES = setOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/x-rar-compressed",
        "application/vnd.rar",
        "application/x-7z-compressed",
        "application/x-tar",
        "application/gzip"
    )
    private val ARCHIVE_EXTENSIONS = listOf(".zip", ".rar", ".7z", ".tar", ".gz", ".bz2", ".xz")
    private val AUDIO_EXTENSIONS = listOf(".m4a", ".alac", ".aac", ".ec3", ".eac3", ".flac", ".mp3")

    fun isArchiveFile(fileName: String?, mimeType: String? = null): Boolean {
        val lowerName = fileName.orEmpty().trim().lowercase()
        val lowerMime = mimeType.orEmpty().trim().lowercase()
        return lowerMime in ARCHIVE_MIME_TYPES ||
            ARCHIVE_EXTENSIONS.any { ext -> lowerName.endsWith(ext) }
    }

    fun isAudioFile(fileName: String?, mimeType: String? = null): Boolean {
        if (isArchiveFile(fileName, mimeType)) return false
        val lowerMime = mimeType.orEmpty().trim().lowercase()
        if (lowerMime.startsWith("audio/")) return true
        val lowerName = fileName.orEmpty().trim().lowercase()
        return AUDIO_EXTENSIONS.any { ext -> lowerName.endsWith(ext) }
    }
}

enum class TelegramPreferredCodec(
    val storageKey: String,
    val label: String,
    val shortLabel: String
) {
    AUTO("auto", "Auto (Device Best)", "Auto"),
    ALAC("alac", "ALAC Lossless", "ALAC"),
    AAC("aac", "AAC High Quality", "AAC"),
    EC3("ec-3", "Dolby Atmos (E-AC-3)", "Atmos");

    companion object {
        fun fromStorageKey(key: String?): TelegramPreferredCodec =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: AUTO
    }
}

object AudioCodecVariantSelector {
    private val DOLBY_CODECS = setOf("ec-3", "e-ac-3", "dolby", "dolby-atmos", "atmos")

    fun selectDefault(
        variants: List<AppleMusicAudioVariant>,
        dolbySupported: Boolean,
        preferredCodec: TelegramPreferredCodec = TelegramPreferredCodec.AUTO
    ): AppleMusicAudioVariant? {
        if (variants.isEmpty()) return null
        when (preferredCodec) {
            TelegramPreferredCodec.ALAC -> {
                variants.firstOrNull { normalizeKey(it.codec) == "alac" }?.let { return it }
            }
            TelegramPreferredCodec.AAC -> {
                variants.firstOrNull { normalizeKey(it.codec) == "aac" }?.let { return it }
            }
            TelegramPreferredCodec.EC3 -> {
                if (dolbySupported) {
                    variants.firstOrNull { isDolbyCodec(it.codec) }?.let { return it }
                }
            }
            TelegramPreferredCodec.AUTO -> Unit
        }
        return variants
            .asSequence()
            .filterNot { !dolbySupported && isDolbyCodec(it.codec) }
            .maxByOrNull { preferenceScore(it.codec) }
            ?: variants.maxByOrNull { preferenceScore(it.codec) }
    }

    fun selectPreferredForPlayback(
        variants: List<AppleMusicAudioVariant>,
        dolbySupported: Boolean,
        preferredCodec: TelegramPreferredCodec = TelegramPreferredCodec.AUTO,
        isLocalFileAvailable: (String) -> Boolean = { true }
    ): AppleMusicAudioVariant? {
        val offline = variants.filter { path ->
            val local = path.localPath?.takeIf { it.isNotBlank() } ?: return@filter false
            isLocalFileAvailable(local)
        }
        if (offline.isNotEmpty()) {
            val matchingOffline = selectDefault(offline, dolbySupported, preferredCodec)
            if (matchingOffline != null &&
                (preferredCodec == TelegramPreferredCodec.AUTO || matchesPreference(matchingOffline.codec, preferredCodec))
            ) {
                return matchingOffline
            }
        }
        return selectDefault(variants, dolbySupported, preferredCodec)
    }

    fun matchesPreference(codec: String, preferredCodec: TelegramPreferredCodec): Boolean =
        when (preferredCodec) {
            TelegramPreferredCodec.AUTO -> true
            TelegramPreferredCodec.ALAC -> normalizeKey(codec) == "alac"
            TelegramPreferredCodec.AAC -> normalizeKey(codec) == "aac"
            TelegramPreferredCodec.EC3 -> isDolbyCodec(codec)
        }

    fun isDolbyCodec(codec: String): Boolean = normalizeKey(codec) in DOLBY_CODECS

    fun preferenceScore(codec: String): Int = when (normalizeKey(codec)) {
        "ec-3", "e-ac-3", "dolby", "dolby-atmos", "atmos" -> 3
        "alac" -> 2
        "aac" -> 1
        else -> 0
    }

    fun displayLabel(codec: String): String = when (normalizeKey(codec)) {
        "ec-3", "e-ac-3", "dolby", "dolby-atmos", "atmos" -> "Atmos"
        "alac" -> "ALAC"
        "aac" -> "AAC"
        else -> codec.uppercase()
    }

    /** Maps a variant codec key to an elementary stream MIME type before falling back to container MIME. */
    fun preferredMimeType(codec: String): String? = when (normalizeKey(codec)) {
        "ec-3", "e-ac-3", "dolby", "dolby-atmos", "atmos" -> "audio/eac3-joc"
        "alac" -> "audio/alac"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "opus" -> "audio/opus"
        else -> null
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase().replace('_', '-').replace("ec3", "ec-3")
}
