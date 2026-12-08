package com.hitarashi.multibox.core.model.applemusic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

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

data class AppleMusicTrackMetadata(
    val trackId: String,
    val title: String,
    val artistName: String,
    val albumName: String,
    val composerName: String? = null,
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
    val fullAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val singlesAndEps: List<AppleMusicAlbumSummary> = emptyList(),
    val liveAlbums: List<AppleMusicAlbumSummary> = emptyList(),
    val compilations: List<AppleMusicAlbumSummary> = emptyList(),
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
        val cleaned = raw.trim().lowercase(Locale.ROOT).replace('_', '-')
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
        val lowerName = fileName.orEmpty().trim().lowercase(Locale.ROOT)
        val lowerMime = mimeType.orEmpty().trim().lowercase(Locale.ROOT)
        return lowerMime in ARCHIVE_MIME_TYPES ||
            ARCHIVE_EXTENSIONS.any { ext -> lowerName.endsWith(ext) }
    }

    fun isAudioFile(fileName: String?, mimeType: String? = null): Boolean {
        if (isArchiveFile(fileName, mimeType)) return false
        val lowerMime = mimeType.orEmpty().trim().lowercase(Locale.ROOT)
        if (lowerMime.startsWith("audio/")) return true
        val lowerName = fileName.orEmpty().trim().lowercase(Locale.ROOT)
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
        else -> codec.uppercase(Locale.ROOT)
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace('_', '-').replace("ec3", "ec-3")
}
