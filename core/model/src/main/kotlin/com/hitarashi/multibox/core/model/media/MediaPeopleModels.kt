package com.hitarashi.multibox.core.model.media

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

object MediaCreditScopes {
    const val SERIES_SCOPE = "title"

    fun forTitle(): String = SERIES_SCOPE

    fun forSeason(seasonNumber: Int): String = "season:$seasonNumber"

    fun forEpisode(seasonNumber: Int, episodeNumber: Int): String = "episode:s${seasonNumber}e${episodeNumber}"
}

@Serializable
data class MediaPersonIds(
    val trakt: String? = null,
    val traktSlug: String? = null,
    val tmdb: String? = null,
    val imdb: String? = null,
    val anilist: String? = null,
    val mal: String? = null
) {
    fun canonicalKey(fallbackName: String? = null): String {
        val cleanTrakt = trakt?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSlug = traktSlug?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAniList = anilist?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTmdb = tmdb?.trim()?.takeIf { it.isNotEmpty() }
        val cleanImdb = imdb?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val cleanMal = mal?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            cleanTrakt != null -> "trakt:$cleanTrakt"
            cleanSlug != null -> "trakt_slug:$cleanSlug"
            cleanAniList != null -> "anilist:$cleanAniList"
            cleanTmdb != null -> "tmdb:$cleanTmdb"
            cleanImdb != null -> "imdb:$cleanImdb"
            cleanMal != null -> "mal:$cleanMal"
            else -> {
                val norm = fallbackName.orEmpty()
                    .trim()
                    .lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifEmpty { "unknown" }
                "name:$norm"
            }
        }
    }

    fun mergeWith(other: MediaPersonIds?): MediaPersonIds {
        if (other == null) return this
        return MediaPersonIds(
            trakt = trakt ?: other.trakt,
            traktSlug = traktSlug ?: other.traktSlug,
            tmdb = tmdb ?: other.tmdb,
            imdb = imdb ?: other.imdb,
            anilist = anilist ?: other.anilist,
            mal = mal ?: other.mal
        )
    }
}

@Serializable
data class MediaCreditPerson(
    val personKey: String,
    val ids: MediaPersonIds,
    val name: String,
    val roleOrJob: String,
    val secondaryRoles: List<String> = emptyList(),
    val department: String? = null,
    val headshotUrl: String? = null,
    val characterImageUrl: String? = null,
    val billingOrder: Int = Int.MAX_VALUE
) {
    fun displaySubtitle(): String =
        (listOf(roleOrJob) + secondaryRoles)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" · ")
}

@Serializable
data class MediaCreditsBundle(
    val cast: List<MediaCreditPerson> = emptyList(),
    val crew: List<MediaCreditPerson> = emptyList(),
    val source: String? = null
) {
    val isEmpty: Boolean
        get() = cast.isEmpty() && crew.isEmpty()

    companion object {
        private val codecJson = Json { ignoreUnknownKeys = true }

        fun encode(bundle: MediaCreditsBundle): String = codecJson.encodeToString(bundle)

        fun decode(raw: String?): MediaCreditsBundle? {
            if (raw.isNullOrBlank()) return null
            return runCatching { codecJson.decodeFromString<MediaCreditsBundle>(raw) }.getOrNull()
        }
    }
}

@Serializable
data class PersonCreditEntry(
    val title: String,
    val mediaType: VideoMediaType,
    val ids: MediaExternalIds,
    val roleOrJob: String,
    val isCrew: Boolean,
    val department: String? = null,
    val releaseYear: Int? = null,
    val episodeCount: Int? = null,
    val seriesRegular: Boolean = false,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Float? = null,
    val matchedLibraryTitleKey: String? = null,
    val matchedLibraryMediaType: String? = null
) {
    val isInLibrary: Boolean
        get() = !matchedLibraryTitleKey.isNullOrBlank()
}

@Serializable
data class PersonProfile(
    val personKey: String,
    val ids: MediaPersonIds,
    val name: String,
    val knownForDepartment: String? = null,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    val birthplace: String? = null,
    val headshotUrl: String? = null,
    val fanartUrl: String? = null,
    val homepageUrl: String? = null,
    val socialIds: Map<String, String> = emptyMap(),
    val credits: List<PersonCreditEntry> = emptyList()
) {
    fun withMatchedLibrary(
        resolveMatch: (type: VideoMediaType, ids: MediaExternalIds) -> Pair<String, String>?
    ): PersonProfile = copy(
        credits = credits.map { entry ->
            val matched = resolveMatch(entry.mediaType, entry.ids)
            entry.copy(
                matchedLibraryTitleKey = matched?.first,
                matchedLibraryMediaType = matched?.second
            )
        }
    )

    companion object {
        private val codecJson = Json { ignoreUnknownKeys = true }

        fun encode(profile: PersonProfile): String = codecJson.encodeToString(profile)

        fun decode(raw: String?): PersonProfile? {
            if (raw.isNullOrBlank()) return null
            return runCatching { codecJson.decodeFromString<PersonProfile>(raw) }.getOrNull()
        }
    }
}
