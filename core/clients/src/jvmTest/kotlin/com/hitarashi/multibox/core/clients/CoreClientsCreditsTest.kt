package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.metadata.AniListCreditsAdapter
import com.hitarashi.multibox.core.clients.metadata.TraktCreditsAdapter
import com.hitarashi.multibox.core.model.media.VideoMediaType
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.Test

class CoreClientsCreditsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp: HttpClient = createClientsKtorHttpClient(OkHttpClient())

    @Test
    fun `TraktCreditsAdapter parses cast, prioritized deduplicated crew, and person filmography`() {
        val adapter = TraktCreditsAdapter(okHttp, { "test-client-id" }, json)
        val peopleObj = json.parseToJsonElement(
            """
            {
              "cast": [
                {
                  "character": "Walter White",
                  "characters": ["Walter White", "Heisenberg"],
                  "person": {
                    "name": "Bryan Cranston",
                    "ids": { "trakt": 297737, "slug": "bryan-cranston", "tmdb": 17419, "imdb": "nm0186505" },
                    "images": { "headshot": ["media.trakt.tv/people/297737/medium/headshot.webp"] }
                  }
                }
              ],
              "crew": {
                "directing": [
                  {
                    "job": "Director",
                    "person": {
                      "name": "Vince Gilligan",
                      "ids": { "trakt": 1001, "slug": "vince-gilligan" },
                      "images": { "headshot": [] }
                    }
                  }
                ],
                "created by": [
                  {
                    "job": "Creator",
                    "person": {
                      "name": "Vince Gilligan",
                      "ids": { "trakt": 1001, "slug": "vince-gilligan" }
                    }
                  }
                ],
                "writing": [
                  {
                    "jobs": ["Writer"],
                    "person": {
                      "name": "Vince Gilligan",
                      "ids": { "trakt": 1001, "slug": "vince-gilligan" }
                    }
                  }
                ]
              }
            }
            """.trimIndent()
        ) as JsonObject

        val bundle = adapter.parsePeopleBundle(peopleObj)!!
        assertThat(bundle.cast).hasSize(1)
        assertThat(bundle.cast.single().personKey).isEqualTo("trakt:297737")
        assertThat(bundle.cast.single().headshotUrl).isEqualTo("https://media.trakt.tv/people/297737/medium/headshot.webp")
        assertThat(bundle.cast.single().displaySubtitle()).isEqualTo("Walter White · Heisenberg")

        assertThat(bundle.crew).hasSize(1)
        assertThat(bundle.crew.single().roleOrJob).isEqualTo("Creator")
        assertThat(bundle.crew.single().secondaryRoles).containsExactly("Director", "Writer").inOrder()

        val profileObj = json.parseToJsonElement(
            """
            {
              "name": "Bryan Cranston",
              "ids": { "trakt": 297737, "slug": "bryan-cranston", "imdb": "nm0186505", "tmdb": 17419 },
              "biography": "American actor.",
              "birthday": "1956-03-07",
              "birthplace": "Hollywood, California, USA",
              "known_for_department": "acting",
              "images": {
                "headshot": ["media.trakt.tv/people/297737/medium/headshot.webp"],
                "fanart": ["media.trakt.tv/people/297737/medium/fanart.webp"]
              },
              "social_ids": { "imdb": "nm0186505", "instagram": "bryancranston" }
            }
            """.trimIndent()
        ) as JsonObject
        val showsObj = json.parseToJsonElement(
            """
            {
              "cast": [
                {
                  "characters": ["Walter White"],
                  "episode_count": 62,
                  "series_regular": true,
                  "show": {
                    "title": "Breaking Bad",
                    "year": 2008,
                    "rating": 9.3,
                    "genres": ["drama", "crime"],
                    "ids": { "trakt": 1388, "slug": "breaking-bad", "tmdb": 1396, "imdb": "tt0903747", "tvdb": 81189 },
                    "images": { "poster": ["media.trakt.tv/shows/breaking-bad/poster.webp"] }
                  }
                }
              ],
              "crew": {
                "production": [
                  {
                    "jobs": ["Producer"],
                    "show": {
                      "title": "Breaking Bad",
                      "year": 2008,
                      "ids": { "trakt": 1388, "slug": "breaking-bad", "tmdb": 1396 }
                    }
                  }
                ]
              }
            }
            """.trimIndent()
        ) as JsonObject

        val profile = adapter.parsePersonProfile(profileObj, showsObj, null)!!
        assertThat(profile.knownForDepartment).isEqualTo("Acting")
        assertThat(profile.socialIds).containsEntry("instagram", "bryancranston")
        assertThat(profile.credits).hasSize(1)
        val bbCredit = profile.credits.single()
        assertThat(bbCredit.mediaType).isEqualTo(VideoMediaType.SHOW)
        assertThat(bbCredit.roleOrJob).isEqualTo("Walter White · Producer")
        assertThat(bbCredit.isCrew).isFalse()
        assertThat(bbCredit.seriesRegular).isTrue()
        assertThat(bbCredit.posterUrl).isEqualTo("https://media.trakt.tv/shows/breaking-bad/poster.webp")
    }

    @Test
    fun `AniListCreditsAdapter parses anime voice cast, staff, and staff profile`() {
        val adapter = AniListCreditsAdapter(okHttp, json)
        val mediaResp = json.parseToJsonElement(
            """
            {
              "data": {
                "Media": {
                  "characters": {
                    "edges": [
                      {
                        "role": "MAIN",
                        "node": { "id": 40881, "name": { "full": "Levi" }, "image": { "large": "https://img/levi.jpg" } },
                        "voiceActors": [
                          { "id": 95118, "name": { "full": "Hiroshi Kamiya" }, "image": { "large": "https://img/kamiya.jpg" } }
                        ]
                      }
                    ]
                  },
                  "staff": {
                    "edges": [
                      {
                        "role": "Director",
                        "node": {
                          "id": 95501,
                          "name": { "full": "Tetsurou Araki" },
                          "image": { "large": "https://img/araki.jpg" },
                          "primaryOccupations": ["Director"]
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent()
        ) as JsonObject

        val bundle = adapter.parseAnimeCreditsResponse(mediaResp)!!
        assertThat(bundle.source).isEqualTo("anilist")
        assertThat(bundle.cast.single().personKey).isEqualTo("anilist:95118")
        assertThat(bundle.cast.single().roleOrJob).isEqualTo("Levi")
        assertThat(bundle.crew.single().personKey).isEqualTo("anilist:95501")
        assertThat(bundle.crew.single().roleOrJob).isEqualTo("Director")

        val staffResp = json.parseToJsonElement(
            """
            {
              "data": {
                "Staff": {
                  "id": 95118,
                  "name": { "full": "Hiroshi Kamiya" },
                  "description": "Japanese voice actor.",
                  "homeTown": "Matsudo, Chiba",
                  "primaryOccupations": ["Voice Actor"],
                  "siteUrl": "https://anilist.co/staff/95118",
                  "image": { "large": "https://img/kamiya.jpg" },
                  "dateOfBirth": { "year": 1975, "month": 1, "day": 28 },
                  "characterMedia": {
                    "edges": [
                      {
                        "characterRole": "MAIN",
                        "characters": [{ "name": { "full": "Levi" } }],
                        "node": {
                          "id": 16498,
                          "idMal": 16498,
                          "type": "ANIME",
                          "title": { "english": "Attack on Titan", "romaji": "Shingeki no Kyojin" },
                          "seasonYear": 2013,
                          "averageScore": 85,
                          "episodes": 25,
                          "coverImage": { "extraLarge": "https://img/aot.jpg" }
                        }
                      }
                    ]
                  },
                  "staffMedia": { "edges": [] }
                }
              }
            }
            """.trimIndent()
        ) as JsonObject

        val staffProfile = adapter.parseStaffProfileResponse(staffResp)!!
        assertThat(staffProfile.birthday).isEqualTo("1975-01-28")
        assertThat(staffProfile.credits.single().ids.anilist).isEqualTo("16498")
        assertThat(staffProfile.credits.single().roleOrJob).isEqualTo("Levi")
    }
}
