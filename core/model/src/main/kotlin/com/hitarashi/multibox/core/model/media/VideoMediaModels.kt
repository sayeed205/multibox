package com.hitarashi.multibox.core.model.media

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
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
    SUBTITLE("sub", "Subtitle");

    companion object {
        fun fromWire(raw: String?): MediaStreamKind? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "video", "v" -> VIDEO
                "audio", "a", "dub" -> AUDIO
                "sub", "subs", "subtitle", "subtitles", "s" -> SUBTITLE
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
    val tvdb: String? = null,
    val kitsu: String? = null,
    val mu: String? = null,
    val md: String? = null,
    val cv: String? = null,
    val metron: String? = null,
    val nu: String? = null,
    val shikimori: String? = null,
    val bangumi: String? = null,
    val isbn: String? = null,
    val ol: String? = null
) {
    val hasAnyId: Boolean
        get() = listOf(
            tmdb, imdb, anilist, mal, tvdb,
            kitsu, mu, md, cv, metron, nu, shikimori, bangumi, isbn, ol
        ).any { !it.isNullOrBlank() }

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
        val cleanKitsu = kitsu?.trim()?.takeIf { it.isNotEmpty() }

        return when {
            type == VideoMediaType.ANIME && cleanAnilist != null -> "anilist:$cleanAnilist"
            type == VideoMediaType.ANIME && cleanMal != null -> "mal:$cleanMal"
            type == VideoMediaType.ANIME && cleanKitsu != null -> "kitsu:$cleanKitsu"
            cleanTmdb != null -> "tmdb:${if (type == VideoMediaType.MOVIE) "movie" else "tv"}:$cleanTmdb"
            cleanImdb != null -> "imdb:$cleanImdb"
            cleanAnilist != null -> "anilist:$cleanAnilist"
            cleanTvdb != null -> "tvdb:$cleanTvdb"
            cleanMal != null -> "mal:$cleanMal"
            cleanKitsu != null -> "kitsu:$cleanKitsu"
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
        kitsu?.trim()?.takeIf { it.isNotEmpty() }?.let { add("kitsu:$it") }
        shikimori?.trim()?.takeIf { it.isNotEmpty() }?.let { add("shikimori:$it") }
        bangumi?.trim()?.takeIf { it.isNotEmpty() }?.let { add("bangumi:$it") }
    }

    fun mergeWith(extra: MediaExternalIds?): MediaExternalIds {
        if (extra == null) return this
        return MediaExternalIds(
            tmdb = tmdb ?: extra.tmdb,
            imdb = imdb ?: extra.imdb,
            anilist = anilist ?: extra.anilist,
            mal = mal ?: extra.mal,
            tvdb = tvdb ?: extra.tvdb,
            kitsu = kitsu ?: extra.kitsu,
            mu = mu ?: extra.mu,
            md = md ?: extra.md,
            cv = cv ?: extra.cv,
            metron = metron ?: extra.metron,
            nu = nu ?: extra.nu,
            shikimori = shikimori ?: extra.shikimori,
            bangumi = bangumi ?: extra.bangumi,
            isbn = isbn ?: extra.isbn,
            ol = ol ?: extra.ol
        )
    }
}

@Serializable
enum class MediaExtraCategory(
    val wireValue: String,
    val displayLabel: String,
    val pluralLabel: String
) {
    FEATURETTE("featurette", "Featurette", "Featurettes"),
    DELETED_SCENE("deleted_scene", "Deleted Scene", "Deleted Scenes"),
    INTERVIEW("interview", "Interview", "Interviews"),
    BEHIND_THE_SCENES("behind_the_scenes", "Behind the Scenes", "Behind the Scenes"),
    TRAILER("trailer", "Trailer", "Trailers"),
    SHORT("short", "Short", "Shorts"),
    GAG_REEL("gag_reel", "Gag Reel", "Gag Reels"),
    OTHER("other", "Extra", "Extras");

    companion object {
        fun fromWire(raw: String?): MediaExtraCategory? =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Serializable
data class MediaExtraInfo(
    val category: MediaExtraCategory,
    val name: String,
    val id: String
)

data class ParsedMediaCaption(
    val type: VideoMediaType,
    val ids: MediaExternalIds,
    val season: Int?,
    val episode: Int?,
    val kind: MediaStreamKind,
    val lang: String?,
    val title: String?,
    val res: String? = null,
    val codec: String? = null,
    val bitDepth: Int? = null,
    val hdr: String? = null,
    val channels: String? = null,
    val langs: List<String> = emptyList(),
    val subs: List<String> = emptyList(),
    val group: String? = null,
    val segments: List<MediaSegment> = emptyList(),
    val extra: MediaExtraInfo? = null,
    val edition: String? = null
) {
    val isExtra: Boolean
        get() = extra != null

    val effectiveSeason: Int
        get() = if (type == VideoMediaType.MOVIE) 0 else (season ?: 1).coerceAtLeast(0)

    val effectiveEpisode: Int
        get() = if (type == VideoMediaType.MOVIE || extra != null) 0 else (episode ?: 1).coerceAtLeast(0)

    fun episodeKey(resolvedTitleKey: String): String =
        when {
            extra != null -> "$resolvedTitleKey|s${effectiveSeason}|extra|${extra.id}"
            type == VideoMediaType.MOVIE && !edition.isNullOrBlank() ->
                "$resolvedTitleKey|movie|cut|${normalizeSlug(edition, fallback = "cut")}"
            type == VideoMediaType.MOVIE -> "$resolvedTitleKey|movie"
            else -> "$resolvedTitleKey|s${effectiveSeason}e$effectiveEpisode"
        }
}

@Serializable
data class MediaExpectedEpisode(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val airDate: String? = null,
    val runtimeMinutes: Int? = null,
    val rating: Float? = null
)

@Serializable
data class MediaSeasonMetadata(
    val seasonNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val airDate: String? = null,
    val rating: Float? = null,
    val episodeCount: Int? = null,
    val episodes: List<MediaExpectedEpisode> = emptyList(),
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList()
)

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

@Serializable
enum class MediaSegmentKind(val wireValue: String, val displayLabel: String) {
    OP("op", "Intro"),
    ED("ed", "Outro"),
    RECAP("recap", "Recap"),
    PREVIEW("preview", "Preview"),
    CREDITS("credits", "Credits"),
    POST("post", "Post-Credits");

    val isSkippable: Boolean
        get() = this != POST

    companion object {
        fun fromWire(raw: String?): MediaSegmentKind? =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Serializable
data class MediaSegment(
    val type: MediaSegmentKind,
    val startSec: Float,
    val endSec: Float
) {
    val startMs: Long get() = (startSec * 1000f).toLong().coerceAtLeast(0L)
    val endMs: Long get() = (endSec * 1000f).toLong().coerceAtLeast(startMs)

    companion object {
        private val codecJson = Json { ignoreUnknownKeys = true }

        fun encodeList(segments: List<MediaSegment>): String =
            if (segments.isEmpty()) "" else codecJson.encodeToString(segments)

        fun decodeList(raw: String?): List<MediaSegment> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                codecJson.decodeFromString<List<MediaSegment>>(raw)
                    .filter { it.startSec.isFinite() && it.endSec.isFinite() && it.startSec >= 0f && it.endSec > it.startSec }
                    .sortedBy { it.startSec }
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Parses compact JSON captions attached to Telegram split-media uploads:
 * - Video: `{"type":"anime","ids":{"anilist":16498,...},"s":1,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"group":"Judas"}`
 * - Audio: `{"type":"anime","ids":{...},"s":1,"e":1,"kind":"audio","lang":"eng","codec":"opus","ch":"2.0","group":"Judas"}`
 * - Subtitle (.mks): `{"type":"anime","ids":{...},"s":1,"e":1,"kind":"sub","lang":"eng","group":"Judas","subs":["Signs-Songs","Full"]}`
 */
object MediaStreamCaptionParser {
    private val STILL_IMAGE_CODECS = setOf("mjpeg", "png", "webp", "bmp", "gif", "tiff")
    private val lenientJson = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    fun parse(caption: String?): ParsedMediaCaption? {
        val obj = parseCaptionJsonObject(caption) ?: return null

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
        val extra = (obj["extra"] as? JsonObject)?.let { ext ->
            val name = readString(ext, "name") ?: return@let null
            val category = MediaExtraCategory.fromWire(readString(ext, "cat"))
                ?: MediaExtraCategory.OTHER
            val id = readString(ext, "id") ?: normalizeSlug(name, fallback = "extra")
            MediaExtraInfo(category = category, name = name, id = id)
        }
        val edition = (readString(obj, "cut") ?: readString(obj, "edition"))
            ?.takeIf { type == VideoMediaType.MOVIE && extra == null }

        if (type.isEpisodic && extra == null && rawEpisode == null && rawSeason == null) {
            return null
        }

        val lang = readString(obj, "lang")?.lowercase(Locale.ROOT)
        val title = readString(obj, "title")
        val res = readString(obj, "res")
        val codec = readString(obj, "codec")?.lowercase(Locale.ROOT)
        if (kind == MediaStreamKind.VIDEO && codec in STILL_IMAGE_CODECS) {
            return null
        }
        val bitDepth = (obj["bit"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val hdr = readString(obj, "hdr")
        val channels = readChannels(obj["ch"])
        val langs = readStringList(obj["langs"]).map { it.lowercase(Locale.ROOT) }.distinct()
        val subs = readStringList(obj["subs"])
        val group = readString(obj, "group")
        val segments = if (kind == MediaStreamKind.VIDEO) readSegments(obj["seg"]) else emptyList()

        return ParsedMediaCaption(
            type = type,
            ids = ids,
            season = rawSeason,
            episode = rawEpisode,
            kind = kind,
            lang = lang,
            title = title,
            res = res,
            codec = codec,
            bitDepth = bitDepth,
            hdr = hdr,
            channels = channels,
            langs = langs,
            subs = subs,
            group = group,
            segments = segments,
            extra = extra,
            edition = edition
        )
    }

    private fun parseCaptionJsonObject(caption: String?): JsonObject? {
        if (caption.isNullOrBlank()) return null
        val candidates = extractBalancedJsonObjects(caption)
        val parsedCandidates = candidates.mapNotNull { candidate ->
            runCatching { lenientJson.parseToJsonElement(candidate) as? JsonObject }.getOrNull()
        }
        parsedCandidates.firstOrNull { obj ->
            obj.containsKey("type") && obj.containsKey("kind")
        }?.let { return it }
        parsedCandidates.firstOrNull()?.let { return it }

        val start = caption.indexOf('{')
        val end = caption.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching {
            lenientJson.parseToJsonElement(caption.substring(start, end + 1)) as? JsonObject
        }.getOrNull()
    }

    private fun extractBalancedJsonObjects(text: String): List<String> {
        val results = mutableListOf<String>()
        var depth = 0
        var startIndex = -1
        var inString = false
        var escaped = false

        for (i in text.indices) {
            val ch = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> if (depth > 0) inString = true
                '{' -> {
                    if (depth == 0) startIndex = i
                    depth++
                }
                '}' -> if (depth > 0) {
                    depth--
                    if (depth == 0 && startIndex >= 0) {
                        results += text.substring(startIndex, i + 1)
                        startIndex = -1
                    }
                }
            }
        }
        return results
    }

    private fun readSegments(element: kotlinx.serialization.json.JsonElement?): List<MediaSegment> {
        val obj = element as? JsonObject ?: return emptyList()
        return obj.entries.mapNotNull { (key, value) ->
            val segType = MediaSegmentKind.fromWire(key) ?: return@mapNotNull null
            val arr = value as? JsonArray ?: return@mapNotNull null
            if (arr.size < 2) return@mapNotNull null
            val start = (arr[0] as? JsonPrimitive)?.floatOrNull ?: return@mapNotNull null
            val end = (arr[1] as? JsonPrimitive)?.floatOrNull ?: return@mapNotNull null
            if (!start.isFinite() || !end.isFinite() || start < 0f || end <= start) return@mapNotNull null
            MediaSegment(type = segType, startSec = start, endSec = end)
        }.sortedBy { it.startSec }
    }

    private fun readString(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun readStringList(element: kotlinx.serialization.json.JsonElement?): List<String> {
        val arr = element as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
    }

    private fun readChannels(element: kotlinx.serialization.json.JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        val intVal = primitive.intOrNull
        if (intVal != null) {
            return when (intVal) {
                1 -> "1.0"
                2 -> "2.0"
                3 -> "2.1"
                4 -> "4.0"
                5 -> "5.0"
                6 -> "5.1"
                7 -> "6.1"
                8 -> "7.1"
                else -> "${intVal}ch"
            }
        }
        return primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun readId(obj: JsonObject, key: String): String? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        val text = primitive.contentOrNull?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text
    }
}

internal fun normalizeSlug(raw: String, fallback: String): String =
    raw.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifEmpty { fallback }
