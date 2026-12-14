package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.music.AppleMusicClientAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.clients.music.MusicBrainzClientAdapter
import io.ktor.client.HttpClient
import io.ktor.http.parseUrl
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Test
import java.io.IOException

class MusicClientsTest {

    private fun fakeClient(handler: (Request) -> Triple<Int, String, Map<String, String>>): HttpClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val (code, body, headers) = handler(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("HTTP $code")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return createClientsKtorHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
    }

    private fun simpleClient(handler: (Request) -> Pair<Int, String>): HttpClient =
        fakeClient { req ->
            val (code, body) = handler(req)
            Triple(code, body, emptyMap())
        }

    private fun Request.readBodyText(): String {
        val sink = Buffer()
        body?.writeTo(sink)
        return sink.readUtf8()
    }

    // region Apple Music

    @Test
    fun appleMusic_extractsTokenAndHandles401RefreshAndStorefrontCascade() = runBlocking {
        val html = """<html><head><script src="/assets/index~abc123_def.js"></script></head></html>"""
        assertThat(AppleMusicClientAdapter.findAssetPath(html)).isEqualTo("/assets/index~abc123_def.js")

        val jwt1 = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiIxIn0.sig1"
        val jwt2 = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiIyIn0.sig2"
        assertThat(
            AppleMusicClientAdapter.extractTokenFromBundle("""var t="$jwt1";const c={developerToken:t};""")
        ).isEqualTo(jwt1)

        val memStore = object : AppleMusicDeveloperTokenStore {
            var token: String? = null
            var expiresAt: Long = 0L
            override suspend fun getValidToken(nowMs: Long): String? =
                token?.takeIf { expiresAt > nowMs }
            override suspend fun saveToken(token: String, expiresAtMs: Long) {
                this.token = token
                this.expiresAt = expiresAtMs
            }
            override suspend fun invalidateToken(token: String?) {
                if (token == null || this.token == token) {
                    this.token = null
                    this.expiresAt = 0L
                }
            }
        }

        var browseHits = 0
        val client = simpleClient { req ->
            val url = req.url.toString()
            when {
                url == "https://music.apple.com/us/browse" -> {
                    browseHits++
                    200 to """<script src="/assets/index~v$browseHits.js"></script>"""
                }
                url.endsWith("index~v1.js") -> 200 to """const t="$jwt1";developerToken:t"""
                url.endsWith("index~v2.js") -> 200 to """const t="$jwt2";developerToken:t"""
                url.contains("/v1/catalog/in") && req.header("Authorization") == "Bearer $jwt1" ->
                    401 to """{"error":"expired"}"""
                url.contains("/v1/catalog/in") ->
                    200 to """{"data":[{"id":"101","type":"songs","attributes":{"name":"Song In"}}]}"""
                url.contains("/v1/catalog/us") ->
                    200 to """{"data":[{"id":"102","type":"songs","attributes":{"name":"Song Us"}}]}"""
                else -> 404 to "{}"
            }
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "IN" })
        val result = adapter.fetchSongsByIds(listOf(" 101 ", "102", "bad id!"))
        assertThat(browseHits).isEqualTo(2)
        assertThat(result.keys).containsExactly("101", "102")
        assertThat(result["101"]?.storefront).isEqualTo("in")
        assertThat(result["102"]?.storefront).isEqualTo("us")
        assertThat(adapter.getDeveloperToken()).isEqualTo(jwt2)
        assertThat(adapter.resolveStorefrontCascade().first()).isEqualTo("in")
    }

    @Test(expected = IOException::class)
    fun appleMusic_throwsIOExceptionOnServerError() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val adapter = AppleMusicClientAdapter(simpleClient { 500 to "err" }, memStore, { "us" })
        adapter.fetchSongsByIds(listOf("123"))
        Unit
    }

    @Test
    fun appleMusic_splitsFailedServer500ChunkAndPreservesPartialAndFallbackResults() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val ids = (1..20).map { it.toString() }
        val client = simpleClient { req ->
            val url = req.url.toString()
            val queryIds = req.url.queryParameter("ids[songs]").orEmpty().split(",").filter { it.isNotBlank() }
            when {
                url.contains("/v1/catalog/in") && queryIds.size > 10 -> 500 to """{"errors":[{"status":"500"}]}"""
                url.contains("/v1/catalog/in") && "15" in queryIds -> 500 to """{"errors":[{"status":"500"}]}"""
                url.contains("/v1/catalog/in") -> {
                    val data = queryIds.joinToString(",") { """{"id":"$it","type":"songs","attributes":{"name":"Track $it"}}""" }
                    200 to """{"data":[$data]}"""
                }
                url.contains("/v1/catalog/us") -> {
                    val data = queryIds.joinToString(",") { """{"id":"$it","type":"songs","attributes":{"name":"US Track $it"}}""" }
                    200 to """{"data":[$data]}"""
                }
                else -> 404 to "{}"
            }
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "in" })
        val result = adapter.fetchSongsByIds(ids)

        assertThat(result.keys).containsExactlyElementsIn(ids)
        assertThat(result["1"]?.storefront).isEqualTo("in")
        assertThat(result["15"]?.storefront).isEqualTo("us")
    }

    @Test
    fun appleMusic_searchSongMetadataRanksExactDurationAndSkipsTrendingRemix() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val searchPayload = """
            {
              "results": {
                "songs": {
                  "data": [
                    {
                      "id": "9001",
                      "type": "songs",
                      "attributes": {
                        "name": "Ennodu Nee Irundhaal (Trending Version)",
                        "artistName": "A.R. Rahman, Sid Sriram & Sunitha Sarathy",
                        "albumName": "Trending Single",
                        "durationInMillis": 84000
                      }
                    },
                    {
                      "id": "9002",
                      "type": "songs",
                      "attributes": {
                        "name": "Ennodu Nee Irundhaal (From \"I\")",
                        "artistName": "A.R. Rahman, Sid Sriram & Sunitha Sarathy",
                        "albumName": "A.R. Rahman Essentials",
                        "durationInMillis": 333000
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val client = simpleClient { req ->
            if (req.url.toString().contains("/v1/catalog/in/search")) 200 to searchPayload
            else 404 to "{}"
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "in" })
        val matched = adapter.searchSongMetadata(
            query = "Ennodu Nee Irundhaal",
            hintTokens = setOf("ennodu", "nee", "irundhaal", "rahman", "sid", "sriram"),
            targetDurationSec = 333
        )

        assertThat(matched?.trackId).isEqualTo("9002")
        assertThat(matched?.title).isEqualTo("""Ennodu Nee Irundhaal (From "I")""")
    }

    @Test
    fun appleMusic_parsesCatalogSearchAlbumDetailAndArtistDetailWithCanonicalArtists() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val songBatchJson = """
            {
              "data": [{
                "id": "1327367320",
                "type": "songs",
                "attributes": {
                  "name": "Track One",
                  "artistName": "Artist One & Artist Two",
                  "albumName": "Sample Album",
                  "url": "https://music.apple.com/in/album/sample-album/1327367285?i=1327367320"
                },
                "relationships": {
                  "artists": {
                    "data": [
                      {
                        "id": "10",
                        "type": "artists",
                        "attributes": {
                          "name": "Artist One",
                          "genreNames": ["Pop"],
                          "artwork": {"url": "https://img/{w}x{h}bb.{f}"}
                        }
                      },
                      {
                        "id": "20",
                        "type": "artists",
                        "attributes": {
                          "name": "Artist Two",
                          "genreNames": ["Indie"],
                          "artwork": {"url": "https://img2/{w}x{h}bb.{f}"}
                        }
                      }
                    ]
                  },
                  "albums": {
                    "data": [{
                      "id": "1327367285",
                      "type": "albums",
                      "attributes": {
                        "name": "Sample Album",
                        "artistName": "Artist One",
                        "recordLabel": "Sony Music",
                        "copyright": "℗ 2025 Sony Music",
                        "audioTraits": ["lossless", "spatial"]
                      }
                    }]
                  }
                }
              }]
            }
        """.trimIndent()
        val searchJson = """
            {
              "results": {
                "artists": {"data": [{"id": "10", "type": "artists", "attributes": {"name": "Artist One", "genreNames": ["Pop"]}}]},
                "albums": {"data": [{"id": "1327367285", "type": "albums", "attributes": {"name": "Sample Album", "artistName": "Artist One", "releaseDate": "2025-01-01"}}]},
                "songs": {"data": [{"id": "1327367320", "type": "songs", "attributes": {"name": "Track One", "artistName": "Artist One", "albumName": "Sample Album", "url": "https://music.apple.com/in/album/sample-album/1327367285?i=1327367320"}}]}
              }
            }
        """.trimIndent()
        val albumDetailJson = """
            {
              "data": [{
                "id": "1327367285",
                "type": "albums",
                "attributes": {
                  "name": "Sample Album",
                  "artistName": "Artist One",
                  "recordLabel": "Sony Music",
                  "copyright": "℗ 2025 Sony Music",
                  "editorialNotes": {"standard": "Great <i>classic</i> record."},
                  "audioTraits": ["lossless"],
                  "trackCount": 2
                },
                "relationships": {
                  "artists": {"data": [{"id": "10", "type": "artists", "attributes": {"name": "Artist One"}}]},
                  "tracks": {"data": [
                    {"id": "1327367320", "type": "songs", "attributes": {"name": "Track One", "trackNumber": 1}},
                    {"id": "1327367321", "type": "songs", "attributes": {"name": "Track Two", "trackNumber": 2}}
                  ]}
                }
              }]
            }
        """.trimIndent()
        val artistDetailJson = """
            {
              "data": [{
                "id": "10",
                "type": "artists",
                "attributes": {
                  "name": "Artist One",
                  "artistBio": "Born in <b>Chennai</b>.<br>Composer.",
                  "genreNames": ["Soundtrack"]
                },
                "views": {
                  "latest-release": {"data": [{"id": "99", "type": "albums", "attributes": {"name": "Latest", "artistName": "Artist One"}}]},
                  "top-songs": {"data": [{"id": "1327367320", "type": "songs", "attributes": {"name": "Track One", "url": "https://music.apple.com/in/album/sample/1327367285?i=1327367320"}}]},
                  "featured-albums": {"data": [{"id": "901", "type": "albums", "attributes": {"name": "Essential Collection", "artistName": "Artist One"}}]},
                  "full-albums": {"data": [{"id": "1327367285", "type": "albums", "attributes": {"name": "Sample Album", "artistName": "Artist One"}}]},
                  "featured-playlists": {"data": [{"id": "pl.101", "type": "playlists", "attributes": {"name": "Artist One Essentials", "curatorName": "Apple Music"}}]},
                  "appears-on-albums": {"data": [{"id": "902", "type": "albums", "attributes": {"name": "Soundtrack Hits", "artistName": "Various Artists"}}]},
                  "similar-artists": {"data": [{"id": "20", "type": "artists", "attributes": {"name": "Artist Two"}}]}
                }
              }]
            }
        """.trimIndent()

        val client = simpleClient { req ->
            val u = req.url.toString()
            when {
                u.contains("/v1/catalog/in?") -> 200 to songBatchJson
                u.contains("/v1/catalog/in/search") -> 200 to searchJson
                u.contains("/v1/catalog/in/albums/1327367285") -> 200 to albumDetailJson
                u.contains("/v1/catalog/in/artists/10") -> 200 to artistDetailJson
                else -> 404 to "{}"
            }
        }
        val adapter = AppleMusicClientAdapter(client, memStore, { "in" })

        val batch = adapter.fetchSongsByIds(listOf("1327367320"))
        val t0 = batch["1327367320"]!!
        assertThat(t0.artists.map { it.name }).containsExactly("Artist One", "Artist Two").inOrder()
        assertThat(t0.artists.first().artworkUrl(600)).isEqualTo("https://img/600x600bb.jpg")
        assertThat(t0.albumSummary?.recordLabel).isEqualTo("Sony Music")

        val search = adapter.searchCatalog("Sample")
        assertThat(search.artists).hasSize(1)
        assertThat(search.albums).hasSize(1)
        assertThat(search.songs.single().albumCatalogId).isEqualTo("1327367285")

        val albumDetail = adapter.fetchAlbumDetail("1327367285")!!
        assertThat(albumDetail.album.editorialNotesStandard).isEqualTo("Great classic record.")
        assertThat(albumDetail.tracks).hasSize(2)
        assertThat(albumDetail.tracks.first().albumCatalogId).isEqualTo("1327367285")

        val artistDetail = adapter.fetchArtistDetail("10")!!
        assertThat(artistDetail.artist.bio).isEqualTo("Born in Chennai.\nComposer.")
        assertThat(artistDetail.latestRelease?.albumId).isEqualTo("99")
        assertThat(artistDetail.essentialAlbums.single().albumId).isEqualTo("901")
        assertThat(artistDetail.playlists.single().playlistId).isEqualTo("pl.101")
        assertThat(artistDetail.appearsOnAlbums.single().albumId).isEqualTo("902")
        assertThat(artistDetail.similarArtists.single().artistId).isEqualTo("20")
    }

    // endregion

    // region MusicBrainz

    @Test
    fun musicBrainz_escapesLuceneAndScoresOfficialMatchingRelease() = runBlocking {
        val query = MusicBrainzClientAdapter.buildRecordingQuery(
            title = "Love (Live): Part II",
            artist = "AC/DC",
            album = "Hits + More"
        )
        assertThat(query).contains("recording:\"Love \\(Live\\)\\: Part II\"")
        assertThat(query).contains("artist:\"AC\\/DC\"")
        assertThat(query).contains("release:\"Hits \\+ More\"")

        var seenUa: String? = null
        val jsonPayload = """
            {
              "recordings": [{
                "id": "recording-id",
                "score": 82,
                "title": "Track Name",
                "length": 201000,
                "first-release-date": "2020-04-03",
                "artist-credit": [{
                  "name": "Main Artist",
                  "artist": {"id": "artist-id", "name": "Main Artist"}
                }],
                "releases": [
                  {"id": "bootleg-id", "title": "Other Album", "status": "Bootleg"},
                  {"id": "release-id", "title": "Target Album", "status": "Official", "date": "2020-04-03"}
                ]
              }]
            }
        """.trimIndent()

        val client = simpleClient { req ->
            seenUa = req.header("User-Agent")
            200 to jsonPayload
        }
        val mb = MusicBrainzClientAdapter(client, { "Multibox/1.0-test" })
        val matches = mb.searchRecording("Track Name", "Main Artist", "Target Album", 200500L)

        assertThat(seenUa).isEqualTo("Multibox/1.0-test")
        assertThat(matches).hasSize(1)
        val hit = matches.first()
        assertThat(hit.recordingId).isEqualTo("recording-id")
        assertThat(hit.releaseId).isEqualTo("release-id")
        assertThat(hit.artistId).isEqualTo("artist-id")
        assertThat(hit.year).isEqualTo(2020)
        assertThat(hit.score).isEqualTo(100)
    }

    // endregion

    // region ListenBrainz

    @Test
    fun listenBrainz_rewritesCustomAndMalojaUrlsWithQueryParams() {
        val malojaBase = ListenBrainzEndpoints.parseBaseUrl("https://maloja.example.com/apis/listenbrainz")
        assertThat(malojaBase.toString()).isEqualTo("https://maloja.example.com/apis/listenbrainz/")
        assertThat(ListenBrainzEndpoints.parseBaseUrl("ftp://example.com")).isNull()

        val rewritten = ListenBrainzEndpoints.rewrite(
            parseUrl("https://api.listenbrainz.org/1/validate-token?token=abc")!!,
            malojaBase
        )
        assertThat(rewritten.toString())
            .isEqualTo("https://maloja.example.com/apis/listenbrainz/1/validate-token?token=abc")
    }

    @Test
    fun listenBrainz_validatesTokenSubmitsPlayingNowAndHandlesRateLimit() = runBlocking {
        val postedBodies = mutableListOf<String>()
        val client = fakeClient { req ->
            val path = req.url.encodedPath
            when {
                path.endsWith("/1/validate-token") ->
                    Triple(200, """{"valid":true,"user_name":"sayeed"}""", emptyMap())
                path.endsWith("/1/submit-listens") -> {
                    val body = req.readBodyText()
                    postedBodies += body
                    if (body.contains("RateLimitTrack")) {
                        Triple(429, "{}", mapOf("Retry-After" to "12"))
                    } else {
                        Triple(200, """{"status":"ok"}""", emptyMap())
                    }
                }
                path.endsWith("/listen-count") ->
                    Triple(200, """{"payload":{"count":42}}""", emptyMap())
                path.endsWith("/playing-now") ->
                    Triple(404, "{}", emptyMap())
                else -> Triple(404, "{}", emptyMap())
            }
        }

        val lb = ListenBrainzClientAdapter(client)
        assertThat(lb.validateToken("tok", "https://maloja.example.com/apis/listenbrainz").getOrThrow())
            .isEqualTo("sayeed")

        val npResult = lb.submitPlayingNow(
            token = "tok",
            track = ListenBrainzTrackMetadata("Artist", "Track", "Album", 180_000L, "mbid-1")
        )
        assertThat(npResult).isEqualTo(ListenBrainzSubmitResult.Success)
        assertThat(postedBodies.last()).doesNotContain("listened_at")

        val importResult = lb.submitListens(
            token = "tok",
            listens = listOf(
                ListenBrainzListenPayload(
                    listenedAtSec = 1_700_000_000L,
                    trackMetadata = ListenBrainzTrackMetadata("Artist", "RateLimitTrack")
                )
            )
        )
        assertThat(importResult).isEqualTo(ListenBrainzSubmitResult.TransientError(retryAfterSeconds = 12L))

        val stats = lb.fetchProfileStats("tok", "sayeed")
        assertThat(stats?.listenCount).isEqualTo(42L)
        assertThat(stats?.playingNowAvailable).isFalse()

        assertThat(
            buildListenBrainzProfileStats(listenCount = null, playingNowAvailable = false, nowPlaying = null)
        ).isNull()
    }

    @Test
    fun appleMusic_parsesPlaylistDetailClassicalMovementsCuratorChartsAndStation() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val playlistPage1 = """
            {
              "data": [{
                "id": "pl.classical-1",
                "type": "playlists",
                "attributes": {
                  "name": "Symphony Essentials",
                  "curatorName": "Apple Music Classical",
                  "editorialNotes": { "short": "Masterworks", "standard": "Full symphonic notes" },
                  "artwork": { "url": "https://art/{w}x{h}bb.{f}" }
                },
                "relationships": {
                  "curator": {
                    "data": [{
                      "id": "976439526",
                      "type": "apple-curators",
                      "attributes": { "name": "Apple Music Classical" }
                    }]
                  },
                  "tracks": {
                    "next": "/v1/catalog/us/playlists/pl.classical-1/tracks?offset=1",
                    "data": [{
                      "id": "3001",
                      "type": "songs",
                      "attributes": {
                        "name": "Symphony No. 5 in C Minor: I. Allegro con brio",
                        "artistName": "Berliner Philharmoniker",
                        "albumName": "Beethoven: Symphonies",
                        "composerName": "Ludwig van Beethoven",
                        "workName": "Symphony No. 5 in C Minor, Op. 67",
                        "movementName": "Allegro con brio",
                        "movementNumber": 1,
                        "movementCount": 4,
                        "durationInMillis": 430000
                      }
                    }]
                  }
                }
              }]
            }
        """.trimIndent()
        val playlistPage2 = """
            {
              "data": [{
                "id": "3002",
                "type": "songs",
                "attributes": {
                  "name": "Symphony No. 5 in C Minor: II. Andante con moto",
                  "artistName": "Berliner Philharmoniker",
                  "albumName": "Beethoven: Symphonies",
                  "composerName": "Ludwig van Beethoven",
                  "workName": "Symphony No. 5 in C Minor, Op. 67",
                  "movementName": "Andante con moto",
                  "movementNumber": 2,
                  "movementCount": 4,
                  "durationInMillis": 580000
                }
              }]
            }
        """.trimIndent()
        val curatorPayload = """
            {
              "data": [{
                "id": "976439526",
                "type": "apple-curators",
                "attributes": {
                  "name": "Apple Music Classical",
                  "editorialNotes": { "short": "Classical curation" }
                },
                "relationships": {
                  "playlists": {
                    "data": [{
                      "id": "pl.classical-1",
                      "type": "playlists",
                      "attributes": { "name": "Symphony Essentials", "curatorName": "Apple Music Classical" }
                    }]
                  }
                }
              }]
            }
        """.trimIndent()
        val stationPayload = """
            {
              "data": [{
                "id": "ra.978194965",
                "type": "stations",
                "attributes": {
                  "name": "Apple Music 1",
                  "isLive": true,
                  "requiresSubscription": false,
                  "editorialNotes": { "short": "Global flagship radio" }
                }
              }]
            }
        """.trimIndent()
        val classicalFallbackSearchPayload = """
            {
              "results": {
                "albums": {
                  "data": [{
                    "id": "555",
                    "type": "albums",
                    "attributes": { "name": "Goldberg Variations", "artistName": "Glenn Gould", "trackCount": 32 }
                  }]
                },
                "playlists": { "data": [] },
                "songs": { "data": [] }
              }
            }
        """.trimIndent()

        val client = simpleClient { req ->
            val url = req.url.toString()
            when {
                url.contains("/playlists/pl.classical-1/tracks?offset=1") -> 200 to playlistPage2
                url.contains("/playlists/pl.classical-1") -> 200 to playlistPage1
                url.contains("/apple-curators/976439526") -> 200 to curatorPayload
                url.contains("/stations/ra.978194965") -> 200 to stationPayload
                url.contains("/charts") -> 200 to """{"results":{}}"""
                url.contains("/search?") -> 200 to classicalFallbackSearchPayload
                else -> 404 to "{}"
            }
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "us" })
        val pl = adapter.fetchPlaylistDetail("pl.classical-1", "us")!!
        assertThat(pl.playlist.name).isEqualTo("Symphony Essentials")
        assertThat(pl.curator?.curatorId).isEqualTo("976439526")
        assertThat(pl.tracks).hasSize(2)
        assertThat(pl.tracks[0].isClassicalWork).isTrue()
        assertThat(pl.tracks[0].workName).isEqualTo("Symphony No. 5 in C Minor, Op. 67")
        assertThat(pl.tracks[1].movementNumber).isEqualTo(2)

        val curator = adapter.fetchCuratorDetail("976439526", "us")!!
        assertThat(curator.curator.name).isEqualTo("Apple Music Classical")
        assertThat(curator.playlists.map { it.playlistId }).containsExactly("pl.classical-1")

        val classicalCharts = adapter.fetchCharts(genreId = "5", limit = 10)
        assertThat(classicalCharts.albums.map { it.title }).contains("Goldberg Variations")

        val station = adapter.fetchStationDetail("ra.978194965", "us")!!
        assertThat(station.name).isEqualTo("Apple Music 1")
        assertThat(station.isLive).isTrue()
    }

    @Test(expected = IOException::class)
    fun appleMusic_stopsCascadeImmediatelyOnRateLimit429WithoutSplitting() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        var requestCount = 0
        val client = simpleClient {
            requestCount++
            429 to """{"errors":[{"status":"429"}]}"""
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "in" })
        try {
            adapter.fetchSongsByIds((1..25).map { it.toString() })
        } finally {
            assertThat(requestCount).isEqualTo(1)
        }
        Unit
    }

    @Test
    fun appleMusic_capsStorefrontCascadeForMissingTrackIds() = runBlocking {
        val memStore = object : AppleMusicDeveloperTokenStore {
            override suspend fun getValidToken(nowMs: Long) = "eyJ.tok.sig"
            override suspend fun saveToken(token: String, expiresAtMs: Long) = Unit
            override suspend fun invalidateToken(token: String?) = Unit
        }
        val requestedUrls = mutableListOf<String>()
        val client = simpleClient { req ->
            requestedUrls += req.url.toString()
            200 to """{"data":[]}"""
        }

        val adapter = AppleMusicClientAdapter(client, memStore, { "in" })
        val result = adapter.fetchSongsByIds(listOf("999999999"))

        assertThat(result).isEmpty()
        assertThat(requestedUrls).hasSize(3)
    }

    // endregion
}
