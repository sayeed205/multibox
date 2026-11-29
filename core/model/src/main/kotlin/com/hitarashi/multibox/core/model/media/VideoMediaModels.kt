package com.hitarashi.multibox.core.model.media

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

@Serializable
enum class VideoMediaType(val wireValue: String, val displayLabel: String) {
    MOVIE("movie", "Movie"),
    SHOW("show", "TV Show"),
    ANIME("anime", "Anime");

    val isEpisodic: Boolean
        get() = this == SHOW || this == ANIME

    companion object {
        fun fromWire(raw: String?): VideoMediaType? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "movie", "movies", "film" -> MOVIE
                "show", "shows", "tv", "series" -> SHOW
                "anime" -> ANIME
                else -> null
            }
    }
}

@Serializable
enum class MediaStreamKind(val wireValue: String, val displayLabel: String) {
    VIDEO("video", "Video"),
    AUDIO("audio", "Audio"),
    SUBTITLE("sub", "Subtitle"),
    FONT("font", "Font");

    companion object {
        fun fromWire(raw: String?): MediaStreamKind? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "video", "v" -> VIDEO
                "audio", "a", "dub" -> AUDIO
                "sub", "subs", "subtitle", "subtitles", "s" -> SUBTITLE
                "font", "fonts", "f" -> FONT
                else -> null
            }
    }
}

@Serializable
data class MediaExternalIds(
    val tmdb: String? = null,
    val imdb: String? = null,
    val anilist: String? = null,
    val mal: String? = null,
    val tvdb: String? = null
) {
    val hasAnyId: Boolean
        get() = listOf(tmdb, imdb, anilist, mal, tvdb).any { !it.isNullOrBlank() }

    /**
     * Produces a stable primary key grouping all split streams (video, audio, sub, font) that
     * belong to the same Movie, Show, or Anime.
     */
    fun canonicalTitleKey(type: VideoMediaType): String {
        val cleanAnilist = anilist?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTmdb = tmdb?.trim()?.takeIf { it.isNotEmpty() }
        val cleanImdb = imdb?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val cleanMal = mal?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTvdb = tvdb?.trim()?.takeIf { it.isNotEmpty() }

        return when {
            type == VideoMediaType.ANIME && cleanAnilist != null -> "anilist:$cleanAnilist"
            type == VideoMediaType.ANIME && cleanMal != null -> "mal:$cleanMal"
            cleanTmdb != null -> "tmdb:${if (type == VideoMediaType.MOVIE) "movie" else "tv"}:$cleanTmdb"
            cleanImdb != null -> "imdb:$cleanImdb"
            cleanAnilist != null -> "anilist:$cleanAnilist"
            cleanTvdb != null -> "tvdb:$cleanTvdb"
            cleanMal != null -> "mal:$cleanMal"
            else -> error("Cannot build canonical title key without at least one external ID")
        }
    }

    /**
     * All alternate ID tokens indexed on a title so posts carrying overlapping ID subsets
     * (e.g. a video post with `{tmdb, imdb}` and a sub post with `{imdb}` or `{anilist, mal}`)
     * resolve to the same catalog title.
     */
    fun lookupTokens(type: VideoMediaType): List<String> = buildList {
        val tmdbScope = if (type == VideoMediaType.MOVIE) "movie" else "tv"
        tmdb?.trim()?.takeIf { it.isNotEmpty() }?.let { add("tmdb:$tmdbScope:$it") }
        imdb?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }?.let { add("imdb:$it") }
        anilist?.trim()?.takeIf { it.isNotEmpty() }?.let { add("anilist:$it") }
        mal?.trim()?.takeIf { it.isNotEmpty() }?.let { add("mal:$it") }
        tvdb?.trim()?.takeIf { it.isNotEmpty() }?.let { add("tvdb:$it") }
    }
}

data class ParsedMediaCaption(
    val type: VideoMediaType,
    val ids: MediaExternalIds,
    val season: Int?,
    val episode: Int?,
    val kind: MediaStreamKind,
    val lang: String?,
    val title: String?
) {
    val effectiveSeason: Int
        get() = if (type == VideoMediaType.MOVIE) 0 else (season ?: 1).coerceAtLeast(0)

    val effectiveEpisode: Int
        get() = if (type == VideoMediaType.MOVIE) 0 else (episode ?: 1).coerceAtLeast(0)

    fun episodeKey(resolvedTitleKey: String): String =
        if (type == VideoMediaType.MOVIE) {
            "$resolvedTitleKey|movie"
        } else {
            "$resolvedTitleKey|s${effectiveSeason}e$effectiveEpisode"
        }
}

@Serializable
enum class MediaArtworkKind(val wireValue: String, val displayLabel: String) {
    POSTER("poster", "Primary Poster"),
    BANNER("banner", "Banner"),
    BACKDROP("backdrop", "Backdrop"),
    LOGO("logo", "Logo"),
    THUMB("thumb", "Thumb");

    companion object {
        fun fromWire(raw: String?): MediaArtworkKind? =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Serializable
data class MediaArtworkOption(
    val kind: MediaArtworkKind,
    val source: String,
    val url: String
)

@Serializable
data class MediaProviderRating(
    val provider: String,
    val scoreText: String,
    val normalizedTenScale: Float? = null,
    val voteCount: Int? = null,
    val pageUrl: String? = null
)

/**
 * Parses compact JSON captions attached to Telegram video/audio/subtitle/font uploads:
 * `{"type":"anime","ids":{"tmdb":1429,"anilist":16498},"s":1,"e":1,"kind":"video","lang":"ja"}`
 * Fonts may omit season/episode or include `"title":"FontFamily.ttf"`.
 */
object MediaStreamCaptionParser {
    private val lenientJson = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    fun parse(caption: String?): ParsedMediaCaption? {
        if (caption.isNullOrBlank()) return null
        val start = caption.indexOf('{')
        val end = caption.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching {
            lenientJson.parseToJsonElement(caption.substring(start, end + 1)) as? JsonObject
        }.getOrNull() ?: return null

        val type = VideoMediaType.fromWire((obj["type"] as? JsonPrimitive)?.contentOrNull)
            ?: return null
        val kind = MediaStreamKind.fromWire((obj["kind"] as? JsonPrimitive)?.contentOrNull)
            ?: return null

        val idsObj = obj["ids"] as? JsonObject ?: obj
        val ids = MediaExternalIds(
            tmdb = readId(idsObj, "tmdb"),
            imdb = readId(idsObj, "imdb"),
            anilist = readId(idsObj, "anilist"),
            mal = readId(idsObj, "mal"),
            tvdb = readId(idsObj, "tvdb")
        )
        if (!ids.hasAnyId) return null

        val rawSeason = (obj["s"] as? JsonPrimitive)?.intOrNull
            ?: (obj["season"] as? JsonPrimitive)?.intOrNull
        val rawEpisode = (obj["e"] as? JsonPrimitive)?.intOrNull
            ?: (obj["episode"] as? JsonPrimitive)?.intOrNull

        if (type.isEpisodic && kind != MediaStreamKind.FONT && rawEpisode == null && rawSeason == null) {
            return null
        }

        val lang = (obj["lang"] as? JsonPrimitive)?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.lowercase(Locale.ROOT)
        val fontTitle = if (kind == MediaStreamKind.FONT) {
            (obj["title"] as? JsonPrimitive)?.contentOrNull
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        return ParsedMediaCaption(
            type = type,
            ids = ids,
            season = rawSeason,
            episode = rawEpisode,
            kind = kind,
            lang = lang,
            title = fontTitle
        )
    }

    private fun readId(obj: JsonObject, key: String): String? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        val text = primitive.contentOrNull?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text
    }
}
