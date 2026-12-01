package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.internal.JSON_MEDIA_TYPE
import com.hitarashi.multibox.core.clients.internal.executeJsonObject
import com.hitarashi.multibox.core.clients.internal.strOrNull
import com.hitarashi.multibox.core.clients.internal.stringList
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AniListCreditsAdapter @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun getAnimeCredits(ids: MediaExternalIds): MediaCreditsBundle? {
        val idNum = ids.anilist?.trim()?.toIntOrNull()
        val malNum = ids.mal?.trim()?.toIntOrNull()
        if (idNum == null && malNum == null) return null

        val query = """
            query (${if (idNum != null) "${'$'}id: Int" else "${'$'}mal: Int"}) {
              Media(${if (idNum != null) "id: ${'$'}id" else "idMal: ${'$'}mal"}, type: ANIME) {
                characters(sort: [ROLE, RELEVANCE, ID], page: 1, perPage: 30) {
                  edges {
                    role
                    node {
                      id
                      name { full }
                      image { large medium }
                    }
                    voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) {
                      id
                      name { full }
                      image { large medium }
                    }
                  }
                }
                staff(sort: [RELEVANCE, ID], page: 1, perPage: 25) {
                  edges {
                    role
                    node {
                      id
                      name { full }
                      image { large medium }
                      primaryOccupations
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val root = executeGraphQl(
            query = query,
            variables = buildJsonObject {
                if (idNum != null) put("id", idNum) else put("mal", malNum!!)
            }
        ) ?: return null
        return parseAnimeCreditsResponse(root)
    }

    fun getStaffProfile(personKey: String, ids: MediaPersonIds?): PersonProfile? {
        val staffId = ids?.anilist?.trim()?.toIntOrNull()
            ?: personKey.removePrefix("anilist:").takeIf { personKey.startsWith("anilist:") }?.toIntOrNull()
            ?: return null

        val query = """
            query (${'$'}id: Int) {
              Staff(id: ${'$'}id) {
                id
                name { full native }
                description(asHtml: false)
                homeTown
                primaryOccupations
                siteUrl
                image { large medium }
                dateOfBirth { year month day }
                dateOfDeath { year month day }
                characterMedia(sort: [POPULARITY_DESC], page: 1, perPage: 30) {
                  edges {
                    characterRole
                    characters {
                      name { full }
                    }
                    node {
                      id
                      idMal
                      type
                      title { english romaji }
                      seasonYear
                      startDate { year }
                      averageScore
                      episodes
                      coverImage { extraLarge large }
                      bannerImage
                    }
                  }
                }
                staffMedia(sort: [POPULARITY_DESC], type: ANIME, page: 1, perPage: 30) {
                  edges {
                    staffRole
                    node {
                      id
                      idMal
                      type
                      title { english romaji }
                      seasonYear
                      startDate { year }
                      averageScore
                      episodes
                      coverImage { extraLarge large }
                      bannerImage
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val root = executeGraphQl(
            query = query,
            variables = buildJsonObject { put("id", staffId) }
        ) ?: return null
        return parseStaffProfileResponse(root)
    }

    internal fun parseAnimeCreditsResponse(root: JsonObject): MediaCreditsBundle? {
        val media = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null

        val castByKey = LinkedHashMap<String, MutableVaAccumulator>()
        val charEdges = ((media["characters"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty()
        var idx = 0
        charEdges.forEach { elem ->
            val edge = elem as? JsonObject ?: return@forEach
            val charNode = edge["node"] as? JsonObject ?: return@forEach
            val charName = (charNode["name"] as? JsonObject)?.strOrNull("full") ?: return@forEach
            val charImage = extractAniImage(charNode["image"] as? JsonObject)
            val vaArr = (edge["voiceActors"] as? JsonArray).orEmpty()
            val va = vaArr.firstOrNull() as? JsonObject ?: return@forEach
            val vaId = (va["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: return@forEach
            val vaName = (va["name"] as? JsonObject)?.strOrNull("full") ?: return@forEach
            val vaImage = extractAniImage(va["image"] as? JsonObject)
            val pIds = MediaPersonIds(anilist = vaId)
            val key = pIds.canonicalKey(vaName)
            val acc = castByKey.getOrPut(key) {
                MutableVaAccumulator(
                    personKey = key,
                    ids = pIds,
                    name = vaName,
                    headshotUrl = vaImage,
                    characterImageUrl = charImage,
                    billingOrder = idx++
                )
            }
            if (charName !in acc.characters) acc.characters += charName
        }

        val cast = castByKey.values.map { acc ->
            MediaCreditPerson(
                personKey = acc.personKey,
                ids = acc.ids,
                name = acc.name,
                roleOrJob = acc.characters.firstOrNull().orEmpty(),
                secondaryRoles = acc.characters.drop(1),
                department = "Voice Cast",
                headshotUrl = acc.headshotUrl,
                characterImageUrl = acc.characterImageUrl,
                billingOrder = acc.billingOrder
            )
        }

        val staffByKey = LinkedHashMap<String, MutableStaffAccumulator>()
        val staffEdges = ((media["staff"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty()
        var staffIdx = 0
        staffEdges.forEach { elem ->
            val edge = elem as? JsonObject ?: return@forEach
            val role = edge.strOrNull("role") ?: return@forEach
            val node = edge["node"] as? JsonObject ?: return@forEach
            val staffId = (node["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: return@forEach
            val name = (node["name"] as? JsonObject)?.strOrNull("full") ?: return@forEach
            val image = extractAniImage(node["image"] as? JsonObject)
            val occupations = node.stringList("primaryOccupations")
            val pIds = MediaPersonIds(anilist = staffId)
            val key = pIds.canonicalKey(name)
            val acc = staffByKey.getOrPut(key) {
                MutableStaffAccumulator(
                    personKey = key,
                    ids = pIds,
                    name = name,
                    department = occupations.firstOrNull() ?: "Staff",
                    headshotUrl = image,
                    billingOrder = staffIdx++
                )
            }
            if (role !in acc.roles) acc.roles += role
        }

        val crew = staffByKey.values.map { acc ->
            MediaCreditPerson(
                personKey = acc.personKey,
                ids = acc.ids,
                name = acc.name,
                roleOrJob = acc.roles.firstOrNull() ?: acc.department,
                secondaryRoles = acc.roles.drop(1),
                department = acc.department,
                headshotUrl = acc.headshotUrl,
                billingOrder = acc.billingOrder
            )
        }

        return MediaCreditsBundle(cast = cast, crew = crew, source = "anilist").takeUnless { it.isEmpty }
    }

    internal fun parseStaffProfileResponse(root: JsonObject): PersonProfile? {
        val staff = (root["data"] as? JsonObject)?.get("Staff") as? JsonObject ?: return null
        val staffId = (staff["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: return null
        val name = (staff["name"] as? JsonObject)?.strOrNull("full") ?: return null
        val ids = MediaPersonIds(anilist = staffId)
        val occupations = staff.stringList("primaryOccupations")

        val mergedCredits = LinkedHashMap<String, MutableAnimeCreditAccumulator>()

        fun obtainCredit(node: JsonObject): MutableAnimeCreditAccumulator? {
            if (node.strOrNull("type")?.equals("ANIME", ignoreCase = true) == false) return null
            val aniId = (node["id"] as? JsonPrimitive)?.intOrNull?.toString() ?: return null
            val malId = (node["idMal"] as? JsonPrimitive)?.intOrNull?.toString()
            val titleObj = node["title"] as? JsonObject
            val title = titleObj?.strOrNull("english") ?: titleObj?.strOrNull("romaji") ?: return null
            val coverObj = node["coverImage"] as? JsonObject
            val score10 = (node["averageScore"] as? JsonPrimitive)?.intOrNull?.let { it / 10f }?.takeIf { it > 0f }
            val startYear = (node["seasonYear"] as? JsonPrimitive)?.intOrNull
                ?: ((node["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull
            return mergedCredits.getOrPut(aniId) {
                MutableAnimeCreditAccumulator(
                    title = title,
                    ids = MediaExternalIds(anilist = aniId, mal = malId),
                    releaseYear = startYear,
                    episodeCount = (node["episodes"] as? JsonPrimitive)?.intOrNull,
                    posterUrl = coverObj?.strOrNull("extraLarge") ?: coverObj?.strOrNull("large"),
                    backdropUrl = node.strOrNull("bannerImage"),
                    rating = score10
                )
            }
        }

        val charEdges = ((staff["characterMedia"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty()
        charEdges.forEach { elem ->
            val edge = elem as? JsonObject ?: return@forEach
            val node = edge["node"] as? JsonObject ?: return@forEach
            val acc = obtainCredit(node) ?: return@forEach
            val names = (edge["characters"] as? JsonArray).orEmpty().mapNotNull { ch ->
                ((ch as? JsonObject)?.get("name") as? JsonObject)?.strOrNull("full")
            }
            if (names.isNotEmpty()) {
                names.forEach { n -> if (n !in acc.castRoles) acc.castRoles += n }
            } else {
                acc.castRoles += "Voice Cast"
            }
            if (edge.strOrNull("characterRole")?.equals("MAIN", ignoreCase = true) == true) {
                acc.seriesRegular = true
            }
        }

        val staffEdges = ((staff["staffMedia"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty()
        staffEdges.forEach { elem ->
            val edge = elem as? JsonObject ?: return@forEach
            val node = edge["node"] as? JsonObject ?: return@forEach
            val acc = obtainCredit(node) ?: return@forEach
            edge.strOrNull("staffRole")?.let { r -> if (r !in acc.crewRoles) acc.crewRoles += r }
        }

        val credits = mergedCredits.values.map { acc ->
            val roles = (acc.castRoles + acc.crewRoles).distinct()
            PersonCreditEntry(
                title = acc.title,
                mediaType = VideoMediaType.ANIME,
                ids = acc.ids,
                roleOrJob = roles.joinToString(" · ").ifEmpty { "Staff" },
                isCrew = acc.castRoles.isEmpty(),
                department = if (acc.castRoles.isNotEmpty()) "Voice Cast" else "Staff",
                releaseYear = acc.releaseYear,
                episodeCount = acc.episodeCount,
                seriesRegular = acc.seriesRegular,
                posterUrl = acc.posterUrl,
                backdropUrl = acc.backdropUrl,
                rating = acc.rating
            )
        }

        val socialIds = staff.strOrNull("siteUrl")?.let { mapOf("anilist" to it) }.orEmpty()

        return PersonProfile(
            personKey = ids.canonicalKey(name),
            ids = ids,
            name = name,
            knownForDepartment = occupations.firstOrNull() ?: if (charEdges.isNotEmpty()) "Voice Acting" else "Staff",
            biography = staff.strOrNull("description")?.trim()?.takeIf { it.isNotEmpty() },
            birthday = formatFuzzyDate(staff["dateOfBirth"] as? JsonObject),
            deathday = formatFuzzyDate(staff["dateOfDeath"] as? JsonObject),
            birthplace = staff.strOrNull("homeTown"),
            headshotUrl = extractAniImage(staff["image"] as? JsonObject),
            homepageUrl = staff.strOrNull("siteUrl"),
            socialIds = socialIds,
            credits = credits
        )
    }

    private fun executeGraphQl(query: String, variables: JsonObject): JsonObject? {
        val payload = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString()
        val request = Request.Builder()
            .url(ANILIST_URL)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
        return okHttpClient.executeJsonObject(request, json).getOrNull()
    }

    private fun extractAniImage(imgObj: JsonObject?): String? =
        imgObj?.strOrNull("large") ?: imgObj?.strOrNull("medium")

    private fun formatFuzzyDate(dateObj: JsonObject?): String? {
        val year = (dateObj?.get("year") as? JsonPrimitive)?.intOrNull ?: return null
        val month = (dateObj["month"] as? JsonPrimitive)?.intOrNull
        val day = (dateObj["day"] as? JsonPrimitive)?.intOrNull
        return when {
            month != null && day != null -> String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
            month != null -> String.format(Locale.US, "%04d-%02d", year, month)
            else -> year.toString()
        }
    }

    private class MutableVaAccumulator(
        val personKey: String,
        val ids: MediaPersonIds,
        val name: String,
        val headshotUrl: String?,
        val characterImageUrl: String?,
        val billingOrder: Int,
        val characters: MutableList<String> = mutableListOf()
    )

    private class MutableStaffAccumulator(
        val personKey: String,
        val ids: MediaPersonIds,
        val name: String,
        val department: String,
        val headshotUrl: String?,
        val billingOrder: Int,
        val roles: MutableList<String> = mutableListOf()
    )

    private class MutableAnimeCreditAccumulator(
        val title: String,
        val ids: MediaExternalIds,
        val releaseYear: Int?,
        val episodeCount: Int?,
        val posterUrl: String?,
        val backdropUrl: String?,
        val rating: Float?,
        val castRoles: MutableList<String> = mutableListOf(),
        val crewRoles: MutableList<String> = mutableListOf(),
        var seriesRegular: Boolean = false
    )

    private companion object {
        const val ANILIST_URL = "https://graphql.anilist.co"
    }
}
