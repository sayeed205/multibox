package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.internal.buildUrl
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.executeText
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

class TraktCreditsAdapter(
    private val httpClient: HttpClient,
    private val clientIdProvider: TraktClientIdProvider,
    private val json: Json
) {
    private val slugCacheMutex = Mutex()
    private val slugCache = mutableMapOf<String, String>()

    suspend fun getTitleCredits(type: VideoMediaType, ids: MediaExternalIds): MediaCreditsBundle? {
        val clientId = cleanClientId() ?: return null
        val isMovie = type == VideoMediaType.MOVIE
        val slugOrId = resolveSlugOrId(ids, isMovie, clientId) ?: return null
        val seg = if (isMovie) "movies" else "shows"
        val obj = httpClient.executeJsonObject(
            url = "$API_BASE/$seg/$slugOrId/people?extended=full",
            json = json,
            headers = traktHeaders(clientId)
        ).getOrNull() ?: return null
        return parsePeopleBundle(obj)
    }

    suspend fun getSeasonCredits(ids: MediaExternalIds, seasonNumber: Int): MediaCreditsBundle? {
        val clientId = cleanClientId() ?: return null
        val slugOrId = resolveSlugOrId(ids, isMovie = false, clientId = clientId) ?: return null
        val obj = httpClient.executeJsonObject(
            url = "$API_BASE/shows/$slugOrId/seasons/$seasonNumber/people?extended=full",
            json = json,
            headers = traktHeaders(clientId)
        ).getOrNull() ?: return null
        return parsePeopleBundle(obj)
    }

    suspend fun getEpisodeCredits(
        ids: MediaExternalIds,
        seasonNumber: Int,
        episodeNumber: Int
    ): MediaCreditsBundle? {
        val clientId = cleanClientId() ?: return null
        val slugOrId = resolveSlugOrId(ids, isMovie = false, clientId = clientId) ?: return null
        val obj = httpClient.executeJsonObject(
            url = "$API_BASE/shows/$slugOrId/seasons/$seasonNumber/episodes/$episodeNumber/people?extended=full",
            json = json,
            headers = traktHeaders(clientId)
        ).getOrNull() ?: return null
        return parsePeopleBundle(obj)
    }

    suspend fun getPersonProfile(personKey: String, ids: MediaPersonIds?): PersonProfile? = coroutineScope {
        val clientId = cleanClientId() ?: return@coroutineScope null
        val lookupId = resolvePersonLookupId(personKey, ids, clientId) ?: return@coroutineScope null

        val profileDeferred = async {
            httpClient.executeJsonObject(
                url = "$API_BASE/people/$lookupId?extended=full",
                json = json,
                headers = traktHeaders(clientId)
            ).getOrNull()
        }
        val showsDeferred = async {
            httpClient.executeJsonObject(
                url = "$API_BASE/people/$lookupId/shows?extended=full",
                json = json,
                headers = traktHeaders(clientId)
            ).getOrNull()
        }
        val moviesDeferred = async {
            httpClient.executeJsonObject(
                url = "$API_BASE/people/$lookupId/movies?extended=full",
                json = json,
                headers = traktHeaders(clientId)
            ).getOrNull()
        }

        val profileObj = profileDeferred.await() ?: return@coroutineScope null
        val showsObj = showsDeferred.await()
        val moviesObj = moviesDeferred.await()
        parsePersonProfile(profileObj, showsObj, moviesObj)
    }

    internal fun parsePeopleBundle(obj: JsonObject): MediaCreditsBundle? {
        val castEntries = LinkedHashMap<String, MutableCastAccumulator>()
        (obj["cast"] as? JsonArray).orEmpty().forEachIndexed { idx, elem ->
            val entry = elem as? JsonObject ?: return@forEachIndexed
            val personObj = entry["person"] as? JsonObject ?: return@forEachIndexed
            val name = personObj.strOrNull("name") ?: return@forEachIndexed
            val pIds = parsePersonIds(personObj["ids"] as? JsonObject)
            val key = pIds.canonicalKey(name)
            val characters = entry.stringList("characters").ifEmpty {
                listOfNotNull(entry.strOrNull("character"))
            }.filter { it.isNotBlank() }
            val headshot = extractImage(personObj["images"] as? JsonObject, "headshot")
            val acc = castEntries.getOrPut(key) {
                MutableCastAccumulator(
                    personKey = key,
                    ids = pIds,
                    name = name,
                    headshotUrl = headshot,
                    billingOrder = idx
                )
            }
            characters.forEach { ch -> if (ch !in acc.roles) acc.roles += ch }
            if (acc.headshotUrl == null && headshot != null) acc.headshotUrl = headshot
        }

        val cast = castEntries.values.map { acc ->
            MediaCreditPerson(
                personKey = acc.personKey,
                ids = acc.ids,
                name = acc.name,
                roleOrJob = acc.roles.firstOrNull().orEmpty(),
                secondaryRoles = acc.roles.drop(1),
                department = "Acting",
                headshotUrl = acc.headshotUrl,
                billingOrder = acc.billingOrder
            )
        }

        val crewObj = obj["crew"] as? JsonObject
        val crewAccumulators = LinkedHashMap<String, MutableCrewAccumulator>()
        val orderedDepartments = buildList {
            val existingKeys = crewObj?.keys.orEmpty()
            CREW_DEPARTMENT_PRIORITY.forEach { dept ->
                if (dept in existingKeys) add(dept)
            }
            existingKeys.filterNotTo(this) { it in CREW_DEPARTMENT_PRIORITY }
        }

        var billingIdx = 0
        orderedDepartments.forEach { deptKey ->
            val arr = crewObj?.get(deptKey) as? JsonArray ?: return@forEach
            val deptDisplay = formatDepartmentName(deptKey)
            arr.forEach { elem ->
                val entry = elem as? JsonObject ?: return@forEach
                val personObj = entry["person"] as? JsonObject ?: return@forEach
                val name = personObj.strOrNull("name") ?: return@forEach
                val pIds = parsePersonIds(personObj["ids"] as? JsonObject)
                val key = pIds.canonicalKey(name)
                val jobs = entry.stringList("jobs").ifEmpty {
                    listOfNotNull(entry.strOrNull("job"))
                }.filter { it.isNotBlank() }
                val headshot = extractImage(personObj["images"] as? JsonObject, "headshot")
                val acc = crewAccumulators.getOrPut(key) {
                    MutableCrewAccumulator(
                        personKey = key,
                        ids = pIds,
                        name = name,
                        primaryDepartment = deptDisplay,
                        headshotUrl = headshot,
                        billingOrder = billingIdx++
                    )
                }
                jobs.forEach { job -> if (job !in acc.jobs) acc.jobs += job }
                if (acc.headshotUrl == null && headshot != null) acc.headshotUrl = headshot
            }
        }

        val crew = crewAccumulators.values.map { acc ->
            MediaCreditPerson(
                personKey = acc.personKey,
                ids = acc.ids,
                name = acc.name,
                roleOrJob = acc.jobs.firstOrNull() ?: acc.primaryDepartment,
                secondaryRoles = acc.jobs.drop(1),
                department = acc.primaryDepartment,
                headshotUrl = acc.headshotUrl,
                billingOrder = acc.billingOrder
            )
        }

        val bundle = MediaCreditsBundle(cast = cast, crew = crew, source = "trakt")
        return bundle.takeUnless { it.isEmpty }
    }

    internal fun parsePersonProfile(
        profileObj: JsonObject,
        showsObj: JsonObject?,
        moviesObj: JsonObject?
    ): PersonProfile? {
        val name = profileObj.strOrNull("name") ?: return null
        val ids = parsePersonIds(profileObj["ids"] as? JsonObject)
        val personKey = ids.canonicalKey(name)
        val imagesObj = profileObj["images"] as? JsonObject
        val socialIds = buildMap {
            val rawSocial = profileObj["social_ids"] as? JsonObject
            rawSocial?.entries?.forEach { (k, v) ->
                val str = (v as? JsonPrimitive)?.content?.trim()
                if (!str.isNullOrEmpty() && !str.equals("null", ignoreCase = true)) {
                    put(k, str)
                }
            }
        }
        val knownDept = profileObj.strOrNull("known_for_department")
            ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        val credits = buildList {
            showsObj?.let { addAll(parseMediaCreditsSection(it, mediaKey = "show", VideoMediaType.SHOW)) }
            moviesObj?.let { addAll(parseMediaCreditsSection(it, mediaKey = "movie", VideoMediaType.MOVIE)) }
        }.sortedWith(
            compareByDescending<PersonCreditEntry> { it.seriesRegular }
                .thenByDescending { !it.isCrew }
                .thenByDescending { it.episodeCount ?: 0 }
                .thenByDescending { it.releaseYear ?: 0 }
        )

        return PersonProfile(
            personKey = personKey,
            ids = ids,
            name = name,
            knownForDepartment = knownDept,
            biography = profileObj.strOrNull("biography"),
            birthday = profileObj.strOrNull("birthday")?.take(10),
            deathday = profileObj.strOrNull("death")?.take(10),
            birthplace = profileObj.strOrNull("birthplace"),
            headshotUrl = extractImage(imagesObj, "headshot"),
            fanartUrl = extractImage(imagesObj, "fanart"),
            homepageUrl = profileObj.strOrNull("homepage"),
            socialIds = socialIds,
            credits = credits
        )
    }

    private fun parseMediaCreditsSection(
        root: JsonObject,
        mediaKey: String,
        defaultType: VideoMediaType
    ): List<PersonCreditEntry> {
        val grouped = LinkedHashMap<String, MutableTitleCreditAccumulator>()

        fun obtainEntry(itemObj: JsonObject): MutableTitleCreditAccumulator? {
            val title = itemObj.strOrNull("title") ?: return null
            val idsObj = itemObj["ids"] as? JsonObject
            val extIds = MediaExternalIds(
                tmdb = (idsObj?.get("tmdb") as? JsonPrimitive)?.intOrNull?.toString(),
                imdb = idsObj?.strOrNull("imdb"),
                tvdb = (idsObj?.get("tvdb") as? JsonPrimitive)?.intOrNull?.toString()
            )
            val traktSlugOrId = idsObj?.strOrNull("slug")
                ?: (idsObj?.get("trakt") as? JsonPrimitive)?.intOrNull?.toString()
                ?: extIds.imdb
                ?: extIds.tmdb
                ?: title.lowercase()
            val mapKey = "${defaultType.wireValue}:$traktSlugOrId"
            return grouped.getOrPut(mapKey) {
                val imagesObj = itemObj["images"] as? JsonObject
                val genres = itemObj.stringList("genres")
                val resolvedType = if (
                    defaultType == VideoMediaType.SHOW &&
                    genres.any { it.equals("anime", ignoreCase = true) }
                ) {
                    VideoMediaType.ANIME
                } else {
                    defaultType
                }
                MutableTitleCreditAccumulator(
                    title = title,
                    mediaType = resolvedType,
                    ids = extIds,
                    releaseYear = (itemObj["year"] as? JsonPrimitive)?.intOrNull,
                    posterUrl = extractImage(imagesObj, "poster"),
                    backdropUrl = extractImage(imagesObj, "fanart") ?: extractImage(imagesObj, "thumb"),
                    rating = (itemObj["rating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it > 0f }
                )
            }
        }

        (root["cast"] as? JsonArray).orEmpty().forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val itemObj = obj[mediaKey] as? JsonObject ?: return@forEach
            val acc = obtainEntry(itemObj) ?: return@forEach
            val roles = obj.stringList("characters").ifEmpty { listOfNotNull(obj.strOrNull("character")) }
            roles.forEach { role -> if (role.isNotBlank() && role !in acc.castRoles) acc.castRoles += role }
            val epCount = (obj["episode_count"] as? JsonPrimitive)?.intOrNull
            if (epCount != null) {
                acc.episodeCount = maxOf(acc.episodeCount ?: 0, epCount)
            }
            if ((obj["series_regular"] as? JsonPrimitive)?.booleanOrNull == true) {
                acc.seriesRegular = true
            }
        }

        val crewObj = root["crew"] as? JsonObject
        crewObj?.entries?.forEach { (deptKey, elem) ->
            val deptDisplay = formatDepartmentName(deptKey)
            (elem as? JsonArray).orEmpty().forEach { itemElem ->
                val obj = itemElem as? JsonObject ?: return@forEach
                val itemObj = obj[mediaKey] as? JsonObject ?: return@forEach
                val acc = obtainEntry(itemObj) ?: return@forEach
                val jobs = obj.stringList("jobs").ifEmpty { listOfNotNull(obj.strOrNull("job")) }
                jobs.forEach { job -> if (job.isNotBlank() && job !in acc.crewJobs) acc.crewJobs += job }
                if (acc.primaryDepartment == null) acc.primaryDepartment = deptDisplay
                val epCount = (obj["episode_count"] as? JsonPrimitive)?.intOrNull
                if (epCount != null) {
                    acc.episodeCount = maxOf(acc.episodeCount ?: 0, epCount)
                }
            }
        }

        return grouped.values.map { acc ->
            val combinedRoles = (acc.castRoles + acc.crewJobs).distinct()
            PersonCreditEntry(
                title = acc.title,
                mediaType = acc.mediaType,
                ids = acc.ids,
                roleOrJob = combinedRoles.joinToString(" · ").ifEmpty {
                    acc.primaryDepartment ?: if (acc.castRoles.isNotEmpty()) "Actor" else "Crew"
                },
                isCrew = acc.castRoles.isEmpty(),
                department = if (acc.castRoles.isNotEmpty()) "Acting" else acc.primaryDepartment,
                releaseYear = acc.releaseYear,
                episodeCount = acc.episodeCount,
                seriesRegular = acc.seriesRegular,
                posterUrl = acc.posterUrl,
                backdropUrl = acc.backdropUrl,
                rating = acc.rating
            )
        }
    }

    private suspend fun resolveSlugOrId(
        ids: MediaExternalIds,
        isMovie: Boolean,
        clientId: String
    ): String? {
        val seg = if (isMovie) "movies" else "shows"
        val cacheKey = "$seg:${ids.imdb.orEmpty()}|${ids.tmdb.orEmpty()}|${ids.tvdb.orEmpty()}"
        slugCacheMutex.withLock { slugCache[cacheKey] }?.let { return it }

        val directImdb = ids.imdb?.trim()?.takeIf { it.isNotEmpty() }
        if (directImdb != null) {
            slugCacheMutex.withLock { slugCache[cacheKey] = directImdb }
            return directImdb
        }

        val expectedKey = if (isMovie) "movie" else "show"
        val lookupPairs = listOfNotNull(
            ids.tmdb?.trim()?.takeIf { it.isNotEmpty() }?.let { "tmdb" to it },
            ids.tvdb?.trim()?.takeIf { it.isNotEmpty() }?.let { "tvdb" to it }
        )
        for ((idType, value) in lookupPairs) {
            val url = buildUrl("$API_BASE/search/$idType/$value", "type" to expectedKey)
            val text = httpClient.executeText(url, headers = traktHeaders(clientId)).getOrNull()
                ?: continue
            val arr = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull()
                ?: continue
            val itemObj = (arr.firstOrNull() as? JsonObject)?.get(expectedKey) as? JsonObject ?: continue
            val idObj = itemObj["ids"] as? JsonObject ?: continue
            val resolved = idObj.strOrNull("slug")
                ?: (idObj["trakt"] as? JsonPrimitive)?.intOrNull?.toString()
            if (!resolved.isNullOrBlank()) {
                slugCacheMutex.withLock { slugCache[cacheKey] = resolved }
                return resolved
            }
        }
        return null
    }

    private suspend fun resolvePersonLookupId(
        personKey: String,
        ids: MediaPersonIds?,
        clientId: String
    ): String? {
        ids?.trakt?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        ids?.traktSlug?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        ids?.imdb?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        when {
            personKey.startsWith("trakt:") -> return personKey.removePrefix("trakt:").trim()
            personKey.startsWith("trakt_slug:") -> return personKey.removePrefix("trakt_slug:").trim()
            personKey.startsWith("imdb:") -> return personKey.removePrefix("imdb:").trim()
        }

        val tmdbPerson = ids?.tmdb?.trim()?.takeIf { it.isNotEmpty() }
            ?: personKey.removePrefix("tmdb:").takeIf { personKey.startsWith("tmdb:") }
        if (!tmdbPerson.isNullOrBlank()) {
            val url = "$API_BASE/search/tmdb/$tmdbPerson?type=person"
            val text = httpClient.executeText(url, headers = traktHeaders(clientId)).getOrNull()
            val arr = text?.let { runCatching { json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
            val personIds = ((arr?.firstOrNull() as? JsonObject)?.get("person") as? JsonObject)
                ?.get("ids") as? JsonObject
            val resolved = personIds?.strOrNull("slug")
                ?: (personIds?.get("trakt") as? JsonPrimitive)?.intOrNull?.toString()
            if (!resolved.isNullOrBlank()) return resolved
        }
        return null
    }

    private fun parsePersonIds(idsObj: JsonObject?): MediaPersonIds = MediaPersonIds(
        trakt = (idsObj?.get("trakt") as? JsonPrimitive)?.intOrNull?.toString(),
        traktSlug = idsObj?.strOrNull("slug"),
        tmdb = (idsObj?.get("tmdb") as? JsonPrimitive)?.intOrNull?.toString(),
        imdb = idsObj?.strOrNull("imdb")
    )

    private fun extractImage(imagesObj: JsonObject?, key: String): String? {
        val arr = imagesObj?.get(key) as? JsonArray ?: return null
        val raw = arr.firstOrNull()?.let { elem ->
            (elem as? JsonPrimitive)?.content?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        } ?: return null
        return if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
    }

    private fun cleanClientId(): String? =
        clientIdProvider.getClientId().trim().takeIf { it.isNotEmpty() }

    private fun traktHeaders(clientId: String): Map<String, String> = mapOf(
        "Content-Type" to "application/json",
        "trakt-api-version" to "2",
        "trakt-api-key" to clientId
    )

    private class MutableCastAccumulator(
        val personKey: String,
        val ids: MediaPersonIds,
        val name: String,
        var headshotUrl: String?,
        val billingOrder: Int,
        val roles: MutableList<String> = mutableListOf()
    )

    private class MutableCrewAccumulator(
        val personKey: String,
        val ids: MediaPersonIds,
        val name: String,
        val primaryDepartment: String,
        var headshotUrl: String?,
        val billingOrder: Int,
        val jobs: MutableList<String> = mutableListOf()
    )

    private class MutableTitleCreditAccumulator(
        val title: String,
        val mediaType: VideoMediaType,
        val ids: MediaExternalIds,
        val releaseYear: Int?,
        val posterUrl: String?,
        val backdropUrl: String?,
        val rating: Float?,
        val castRoles: MutableList<String> = mutableListOf(),
        val crewJobs: MutableList<String> = mutableListOf(),
        var primaryDepartment: String? = null,
        var episodeCount: Int? = null,
        var seriesRegular: Boolean = false
    )

    private companion object {
        const val API_BASE = "https://api.trakt.tv"

        val CREW_DEPARTMENT_PRIORITY = listOf(
            "created by",
            "directing",
            "writing",
            "production",
            "camera",
            "editing",
            "sound",
            "art",
            "costume & make-up",
            "visual effects",
            "lighting",
            "crew"
        )

        fun formatDepartmentName(deptKey: String): String =
            deptKey.split(" ").joinToString(" ") { part ->
                if (part == "&") "&"
                else part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
}
