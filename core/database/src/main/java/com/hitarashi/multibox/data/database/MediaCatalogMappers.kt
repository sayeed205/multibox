package com.hitarashi.multibox.data.database

import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.serialization.json.Json
import org.json.JSONArray

object MediaCatalogMappers {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun encodeProviderRatings(ratings: List<MediaProviderRating>): String =
        json.encodeToString(ratings)

    fun decodeProviderRatings(raw: String): List<MediaProviderRating> =
        if (raw.isBlank() || raw == "[]") emptyList()
        else runCatching { json.decodeFromString<List<MediaProviderRating>>(raw) }.getOrDefault(emptyList())

    fun encodeArtworkOptions(options: List<MediaArtworkOption>): String =
        json.encodeToString(options)

    fun decodeArtworkOptions(raw: String): List<MediaArtworkOption> =
        if (raw.isBlank() || raw == "[]") emptyList()
        else runCatching { json.decodeFromString<List<MediaArtworkOption>>(raw) }.getOrDefault(emptyList())

    fun encodeSeasons(seasons: List<MediaSeasonMetadata>): String =
        json.encodeToString(seasons)

    fun decodeSeasons(raw: String): List<MediaSeasonMetadata> =
        if (raw.isBlank() || raw == "[]") emptyList()
        else runCatching { json.decodeFromString<List<MediaSeasonMetadata>>(raw) }.getOrDefault(emptyList())

    fun encodeChapterTitles(titles: Map<String, String>): String =
        if (titles.isEmpty()) "{}" else json.encodeToString(titles)

    fun decodeChapterTitles(raw: String): Map<String, String> =
        if (raw.isBlank() || raw == "{}") emptyMap()
        else runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())

    fun encodeGenres(genres: List<String>): String =
        JSONArray(genres).toString()

    fun decodeGenres(raw: String): List<String> =
        if (raw.isBlank() || raw == "[]") emptyList()
        else runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

    fun encodeDelimitedCsv(values: List<String>): String =
        values.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("|")

    fun decodeDelimitedCsv(raw: String): List<String> =
        if (raw.isBlank()) emptyList() else raw.split('|').mapNotNull { it.trim().takeIf(String::isNotEmpty) }
}

fun MediaTitleEntity.toExternalIds(): MediaExternalIds = MediaExternalIds(
    tmdb = tmdbId,
    imdb = imdbId,
    anilist = anilistId,
    mal = malId,
    tvdb = tvdbId,
    kitsu = kitsuId,
    shikimori = shikimoriId,
    bangumi = bangumiId
)

fun MediaTitleEntity.lookupTokens(): List<String> {
    val type = VideoMediaType.fromWire(mediaType) ?: VideoMediaType.SHOW
    return toExternalIds().lookupTokens(type)
}

fun MediaTitleEntity.toTokenEntities(): List<MediaTitleTokenEntity> =
    lookupTokens().map { token -> MediaTitleTokenEntity(titleKey = titleKey, token = token) }

fun ReadingSeriesEntity.toExternalIds(): MediaExternalIds = MediaExternalIds(
    anilist = anilistId,
    mal = malId,
    kitsu = kitsuId,
    mu = muId,
    md = mdId,
    cv = cvId,
    metron = metronId,
    nu = nuId,
    shikimori = shikimoriId,
    bangumi = bangumiId,
    isbn = isbn,
    ol = olId
)
