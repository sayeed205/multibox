package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.CinemetaMetadataAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Test

class CoreClientsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp = OkHttpClient()

    @Test
    fun `TmdbImageUrlProvider selects closest bucket cleanly`() {
        val provider = TmdbImageUrlProvider()
        assertThat(provider.getPosterUrl("/abc.jpg", targetWidthPx = 400))
            .isEqualTo("https://image.tmdb.org/t/p/w342/abc.jpg")
        assertThat(provider.getPosterUrl("abc.jpg", targetWidthPx = 490))
            .isEqualTo("https://image.tmdb.org/t/p/w500/abc.jpg")
        assertThat(provider.getBackdropUrl("/bg.jpg", targetWidthPx = 1280))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/bg.jpg")
        assertThat(provider.getPosterUrl("  ")).isNull()
    }

    @Test
    fun `AniListMetadataAdapter and CinemetaMetadataAdapter parse structured metadata`() {
        val aniList = AniListMetadataAdapter(okHttp, json)
        val aniObj = json.parseToJsonElement(
            """
            {
              "data": {
                "Media": {
                  "id": 16498,
                  "idMal": 16498,
                  "title": { "romaji": "Shingeki no Kyojin", "english": "Attack on Titan", "native": "進撃の巨人" },
                  "description": "Titans &amp; <b>Walls</b>",
                  "seasonYear": 2013,
                  "episodes": 25,
                  "status": "FINISHED",
                  "averageScore": 85,
                  "genres": ["Action", "Drama"],
                  "bannerImage": "https://cdn.anilist.co/banner.jpg",
                  "coverImage": { "extraLarge": "https://cdn.anilist.co/poster.jpg" },
                  "streamingEpisodes": [
                    { "title": "Episode 1 - To You, in 2000 Years", "thumbnail": "https://cdn.anilist.co/ep1.jpg" }
                  ]
                }
              }
            }
            """.trimIndent()
        ) as JsonObject
        val aniMeta = aniList.parseMediaObject(aniObj, MediaExternalIds(tmdb = "1429", anilist = "16498"))!!
        assertThat(aniMeta.title).isEqualTo("Attack on Titan")
        assertThat(aniMeta.overview).doesNotContain("<b>")
        assertThat(aniMeta.episodes.single().episodeTitle).isEqualTo("To You, in 2000 Years")

        val cinemeta = CinemetaMetadataAdapter(okHttp, json)
        val cmObj = json.parseToJsonElement(
            """
            {
              "meta": {
                "imdb_id": "tt0944947",
                "name": "Game of Thrones",
                "releaseInfo": "2011-2019",
                "imdbRating": "9.2",
                "poster": "https://img/p.jpg",
                "background": "https://img/b.jpg",
                "genres": ["Drama"],
                "videos": [
                  { "season": 1, "episode": 1, "name": "Winter Is Coming", "released": "2011-04-17T00:00:00.000Z" }
                ]
              }
            }
            """.trimIndent()
        ) as JsonObject
        val cmMeta = cinemeta.parseResponse(cmObj, MediaExternalIds(imdb = "tt0944947"))!!
        assertThat(cmMeta.title).isEqualTo("Game of Thrones")
        assertThat(cmMeta.episodes.single().episodeTitle).isEqualTo("Winter Is Coming")
    }

    @Test
    fun `TraktClientAdapter generates PKCE authorize URL, builds scrobble payloads, and parses watched sync`() = runTest {
        val tokenStore = mockk<TrackerTokenStore>(relaxed = true)
        val verifierSlot = slot<String>()
        val trakt = TraktClientAdapter(okHttp, tokenStore, json)
        val config = TrackerOAuthClientConfig(
            clientId = "trakt_client_123",
            redirectUri = "multibox://auth/trakt"
        )

        val authUrl = trakt.createAuthorizeUrl(config)
        coVerify { tokenStore.savePkceVerifier(MediaTrackerProvider.TRAKT, capture(verifierSlot)) }
        assertThat(authUrl).contains("client_id=trakt_client_123")
        assertThat(authUrl).contains("code_challenge_method=S256")
        assertThat(verifierSlot.captured.length).isAtLeast(32)

        val epPayload = trakt.buildScrobblePayload(
            MediaScrobbleEvent(
                type = VideoMediaType.SHOW,
                ids = MediaExternalIds(tmdb = "1399", imdb = "tt0944947"),
                seasonNumber = 2,
                episodeNumber = 9,
                progressPercent = 94f
            )
        )!!
        assertThat(epPayload["episode"]?.toString()).contains("\"season\":2")
        assertThat(epPayload["episode"]?.toString()).contains("\"number\":9")

        val watched = trakt.parseWatchedHistory(
            moviesJson = """[{"last_watched_at":"2026-11-20T10:00:00Z","movie":{"ids":{"tmdb":27205,"imdb":"tt1375666"}}}]""",
            showsJson = """[{"show":{"ids":{"tmdb":1399}},"seasons":[{"number":1,"episodes":[{"number":1,"last_watched_at":"2026-11-21T12:00:00Z"}]}]}]"""
        )
        assertThat(watched).hasSize(2)
        assertThat(watched[0].ids.tmdb).isEqualTo("27205")
        assertThat(watched[1].seasonNumber).isEqualTo(1)
        assertThat(watched[1].episodeNumber).isEqualTo(1)
    }

    @Test
    fun `AniListTrackerClientAdapter builds SaveMediaListEntry mutation and parses MediaListCollection`() = runTest {
        val tokenStore = mockk<TrackerTokenStore>(relaxed = true)
        val aniListClient = AniListTrackerClientAdapter(
            baseClient = okHttp,
            tokenStore = tokenStore,
            aniListMetadata = AniListMetadataAdapter(okHttp, json),
            json = json
        )
        val mutation = aniListClient.buildSaveProgressMutation(mediaId = 16498, progress = 5)
        assertThat(mutation["variables"]?.toString()).contains("\"mediaId\":16498")
        assertThat(mutation["variables"]?.toString()).contains("\"progress\":5")

        val collectionObj = json.parseToJsonElement(
            """
            {
              "data": {
                "MediaListCollection": {
                  "lists": [
                    {
                      "entries": [
                        { "progress": 2, "updatedAt": 1700000000, "media": { "id": 16498, "idMal": 16498, "format": "TV" } }
                      ]
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        ) as JsonObject
        val entries = aniListClient.parseWatchedCollection(collectionObj)
        assertThat(entries.map { it.episodeNumber }).containsExactly(1, 2).inOrder()
        assertThat(entries.first().ids.anilist).isEqualTo("16498")
    }
}
