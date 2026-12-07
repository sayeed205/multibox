package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unauthenticated TV/Anime series & episode metadata adapter powered by Sonarr's SkyHook proxy
 * (`skyhook.sonarr.tv`), returning cross-linked TVDB/TMDB/IMDb/AniList/MAL IDs, rich show
 * metadata, posters/fanart, and full season/episode lists with episode stills in one request.
 */
@Singleton
class SonarrSkyHookMetadataAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun resolve(tvdbId: String, fallbackIds: MediaExternalIds): ResolvedMediaMetadata? {
        val cleanTvdb = tvdbId.trim().takeIf { it.isNotEmpty() } ?: return null
        val obj = okHttpClient.executeJsonObject(
            Request.Builder().url("$BASE_URL/shows/en/$cleanTvdb").get().build(),
            json
        ).getOrNull() ?: return null
        return parseShowObject(obj, fallbackIds)
    }

    fun search(query: String, limit: Int = 10): List<MediaSearchHit> {
        val url = "$BASE_URL/search/en/".toHttpUrl().newBuilder()
            .addQueryParameter("term", query.trim())
            .build()
        val text = okHttpClient.executeText(Request.Builder().url(url).get().build()).getOrNull()
            ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return arr.take(limit).mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.strOrNull("title") ?: return@mapNotNull null
            val tvdbId = (obj["tvdbId"] as? JsonPrimitive)?.intOrNull?.toString()
            val tmdbId = (obj["tmdbId"] as? JsonPrimitive)?.intOrNull?.toString()
            val imdbId = obj.strOrNull("imdbId")
            val aniListId = firstIntString(obj["aniListIds"] as? JsonArray)
            val malId = firstIntString(obj["malIds"] as? JsonArray)
            if (tvdbId == null && tmdbId == null && imdbId == null) return@mapNotNull null
            MediaSearchHit(
                type = if (aniListId != null || malId != null) VideoMediaType.ANIME else VideoMediaType.SHOW,
                title = title,
                releaseYear = obj.strOrNull("firstAired")?.take(4)?.toIntOrNull(),
                posterUrl = extractImage(obj["images"] as? JsonArray, "Poster"),
                overview = obj.strOrNull("overview"),
                ids = MediaExternalIds(
                    tmdb = tmdbId,
                    imdb = imdbId,
                    anilist = aniListId,
                    mal = malId,
                    tvdb = tvdbId
                )
            )
        }
    }

    internal fun parseShowObject(
        obj: JsonObject,
        fallbackIds: MediaExternalIds
    ): ResolvedMediaMetadata? {
        val title = obj.strOrNull("title") ?: return null
        val images = obj["images"] as? JsonArray
        val episodes = (obj["episodes"] as? JsonArray)?.mapNotNull { elem ->
            val epObj = elem as? JsonObject ?: return@mapNotNull null
            val season = (epObj["seasonNumber"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val ep = (epObj["episodeNumber"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            ResolvedEpisodeMetadata(
                seasonNumber = season,
                episodeNumber = ep,
                episodeTitle = epObj.strOrNull("title"),
                overview = epObj.strOrNull("overview"),
                stillUrl = epObj.strOrNull("image"),
                airDate = epObj.strOrNull("airDate")?.take(10),
                runtimeMinutes = (epObj["runtime"] as? JsonPrimitive)?.intOrNull
            )
        }.orEmpty()

        val ratingObj = obj["rating"] as? JsonObject
        val rating = (ratingObj?.get("value") as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
        val ratingVotes = (ratingObj?.get("count") as? JsonPrimitive)?.intOrNull
        val year = obj.strOrNull("firstAired")?.take(4)?.toIntOrNull()
        val statusText = obj.strOrNull("status")
        val resolvedTvdbId = (obj["tvdbId"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tvdb
        val slug = obj.strOrNull("slug")
        val isContinuing = statusText.equals("continuing", ignoreCase = true) ||
            statusText.equals("upcoming", ignoreCase = true)
        val endYear = if (isContinuing) {
            null
        } else {
            episodes
                .filter { it.seasonNumber > 0 }
                .mapNotNull { it.airDate?.take(4)?.toIntOrNull() }
                .maxOrNull()
        }
        val tvdbUrl = when {
            !slug.isNullOrBlank() -> "https://thetvdb.com/series/$slug"
            !resolvedTvdbId.isNullOrBlank() -> "https://thetvdb.com/dereferrer/series/$resolvedTvdbId"
            else -> null
        }
        val regularEpisodeCount = episodes.count { it.seasonNumber > 0 }.takeIf { it > 0 }
        val poster = extractImage(images, "Poster")
        val fanart = extractImage(images, "Fanart")
        val banner = extractImage(images, "Banner")
        val logo = extractImage(images, "Clearlogo")
        val artworks = buildList {
            images?.forEach { elem ->
                val imgObj = elem as? JsonObject ?: return@forEach
                val url = imgObj.strOrNull("url") ?: return@forEach
                val kind = when (imgObj.strOrNull("coverType")?.lowercase(Locale.ROOT)) {
                    "poster" -> MediaArtworkKind.POSTER
                    "fanart" -> MediaArtworkKind.BACKDROP
                    "banner" -> MediaArtworkKind.BANNER
                    "clearlogo" -> MediaArtworkKind.LOGO
                    "thumb" -> MediaArtworkKind.THUMB
                    else -> null
                } ?: return@forEach
                add(MediaArtworkOption(kind = kind, source = "TVDB", url = url))
            }
        }
        val ratings = rating?.let { r ->
            listOf(
                MediaProviderRating(
                    provider = "tvdb",
                    scoreText = String.format(Locale.US, "%.1f", r),
                    normalizedTenScale = r,
                    voteCount = ratingVotes,
                    pageUrl = tvdbUrl
                )
            )
        }.orEmpty()

        val todayIso = java.time.LocalDate.now().toString()
        val airedMaxBySeason = episodes
            .filter { it.episodeNumber > 0 && (it.airDate.isNullOrBlank() || it.airDate <= todayIso) }
            .groupBy { it.seasonNumber }
            .mapValues { (_, eps) -> eps.maxOf { it.episodeNumber } }
        val firstAirBySeason = episodes
            .filter { !it.airDate.isNullOrBlank() }
            .groupBy { it.seasonNumber }
            .mapValues { (_, eps) -> eps.mapNotNull { it.airDate }.minOrNull() }
        val seasons = (obj["seasons"] as? JsonArray)?.mapNotNull { elem ->
            val sObj = elem as? JsonObject ?: return@mapNotNull null
            val seasonNum = (sObj["seasonNumber"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val airedMax = airedMaxBySeason[seasonNum].takeIf { seasonNum > 0 }
            val sImages = sObj["images"] as? JsonArray
            val sArtworks = buildList {
                sImages?.forEach { imgElem ->
                    val imgObj = imgElem as? JsonObject ?: return@forEach
                    val url = imgObj.strOrNull("url") ?: return@forEach
                    val kind = when (imgObj.strOrNull("coverType")?.lowercase(Locale.ROOT)) {
                        "poster" -> MediaArtworkKind.POSTER
                        "fanart", "backdrop" -> MediaArtworkKind.BACKDROP
                        "banner" -> MediaArtworkKind.BANNER
                        "thumb" -> MediaArtworkKind.THUMB
                        else -> null
                    } ?: return@forEach
                    add(MediaArtworkOption(kind = kind, source = "TVDB", url = url))
                }
            }
            val sPoster = sArtworks.firstOrNull { it.kind == MediaArtworkKind.POSTER }?.url
            val sBanner = sArtworks.firstOrNull { it.kind == MediaArtworkKind.BANNER }?.url
                ?: sArtworks.firstOrNull { it.kind == MediaArtworkKind.BACKDROP }?.url
            if (sPoster == null && sBanner == null && sArtworks.isEmpty() && firstAirBySeason[seasonNum] == null && airedMax == null) {
                return@mapNotNull null
            }
            MediaSeasonMetadata(
                seasonNumber = seasonNum,
                posterUrl = sPoster,
                bannerUrl = sBanner,
                airDate = firstAirBySeason[seasonNum],
                episodeCount = airedMax,
                artworkOptions = sArtworks
            )
        }.orEmpty()

        return ResolvedMediaMetadata(
            title = title,
            overview = obj.strOrNull("overview"),
            releaseYear = year,
            endYear = endYear,
            posterUrl = poster,
            backdropUrl = fanart ?: banner,
            bannerUrl = banner ?: fanart,
            logoUrl = logo,
            genres = obj.stringList("genres"),
            rating = rating,
            status = statusText,
            totalEpisodes = regularEpisodeCount,
            tmdbId = (obj["tmdbId"] as? JsonPrimitive)?.intOrNull?.toString() ?: fallbackIds.tmdb,
            imdbId = obj.strOrNull("imdbId") ?: fallbackIds.imdb,
            anilistId = firstIntString(obj["aniListIds"] as? JsonArray) ?: fallbackIds.anilist,
            malId = firstIntString(obj["malIds"] as? JsonArray) ?: fallbackIds.mal,
            tvdbId = resolvedTvdbId,
            episodes = episodes,
            seasons = seasons,
            providerRatings = ratings,
            artworkOptions = artworks
        )
    }

    private fun extractImage(images: JsonArray?, coverType: String): String? =
        images?.firstNotNullOfOrNull { elem ->
            val obj = elem as? JsonObject ?: return@firstNotNullOfOrNull null
            if (obj.strOrNull("coverType").equals(coverType, ignoreCase = true)) {
                obj.strOrNull("url")
            } else {
                null
            }
        }

    private fun firstIntString(arr: JsonArray?): String? =
        (arr?.firstOrNull() as? JsonPrimitive)?.intOrNull?.toString()

    private companion object {
        const val BASE_URL = "https://skyhook.sonarr.tv/v1/tvdb"
    }
}
