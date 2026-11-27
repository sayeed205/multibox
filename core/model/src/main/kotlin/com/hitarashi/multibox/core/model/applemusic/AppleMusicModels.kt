package com.hitarashi.multibox.core.model.applemusic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/** Normalized caption payload parsed from a Telegram media message. */
data class ParsedTrackCaption(
    val trackId: String,
    val codec: String
)

/** One downloadable/streamable Telegram audio message variant for an Apple Music [appleTrackId]. */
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

/** Cached Apple Music catalog metadata scraped via MusicKit web developer token. */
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
    val fetchedAt: Long = 0L
) {
    fun artworkUrl(sizePx: Int = 1200): String? {
        val raw = artworkUrlTemplate?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val dim = sizePx.coerceIn(64, 3000).toString()
        return raw
            .replace("{w}", dim, ignoreCase = true)
            .replace("{h}", dim, ignoreCase = true)
            .replace("{f}", "jpg", ignoreCase = true)
    }
}

/** Logical library entry combining cached Apple Music metadata and all Telegram codec variants. */
data class AppleMusicTrackWithVariants(
    val appleTrackId: String,
    val metadata: AppleMusicTrackMetadata?,
    val variants: List<AppleMusicAudioVariant>,
    val preferredVariant: AppleMusicAudioVariant?
)

/** Parses `{"codec": "alac|ec-3|aac", "track_id": "xxxx"}` payloads from Telegram captions. */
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

/**
 * Selects the optimal playback/download variant matching device capability:
 * `ec-3` (iff Dolby E-AC-3 supported natively) -> `alac` -> `aac`.
 */
object AudioCodecVariantSelector {
    private val DOLBY_CODECS = setOf("ec-3", "e-ac-3", "dolby", "dolby-atmos", "atmos")

    fun selectDefault(
        variants: List<AppleMusicAudioVariant>,
        dolbySupported: Boolean
    ): AppleMusicAudioVariant? {
        return variants
            .asSequence()
            .filterNot { !dolbySupported && isDolbyCodec(it.codec) }
            .maxByOrNull { preferenceScore(it.codec) }
            ?: variants.maxByOrNull { preferenceScore(it.codec) }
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
