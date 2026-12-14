package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.internal.DohDnsSupport
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaMetadataClient
import com.hitarashi.multibox.core.clients.metadata.EnrichedSupplementalData
import com.hitarashi.multibox.core.clients.metadata.MultiSourceEnrichmentAdapter
import com.hitarashi.multibox.core.clients.metadata.RadarrMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.SonarrSkyHookMetadataAdapter
import com.hitarashi.multibox.core.clients.metadata.TraktMetadataAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.VideoMediaType
import io.ktor.client.HttpClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Dns
import okhttp3.OkHttpClient
import org.junit.Test
import java.net.InetAddress

class CoreClientsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp: HttpClient = createClientsKtorHttpClient(OkHttpClient())

    @Test
    fun `RadarrMetadataAdapter and SonarrSkyHookMetadataAdapter parse key-free rich metadata`() {
        val radarr = RadarrMetadataAdapter(okHttp, json)
        val radarrJson = json.parseToJsonElement(
            """
            {
              "TmdbId": 27205,
              "ImdbId": "tt1375666",
              "Title": "Inception",
              "OriginalTitle": "Inception",
              "Overview": "Dream heist.",
              "Year": 2010,
              "Status": "released",
              "Genres": ["Action", "Science Fiction"],
              "MovieRatings": {
                "Imdb": { "Count": 2800000, "Value": 8.8 },
                "Tmdb": { "Count": 40000, "Value": 8.4 }
              },
              "Images": [
                { "CoverType": "Poster", "Url": "https://image.tmdb.org/t/p/original/poster.jpg" },
                { "CoverType": "Fanart", "Url": "https://image.tmdb.org/t/p/original/fanart.jpg" }
              ]
            }
            """.trimIndent()
        ) as JsonObject
        val movie = radarr.parseMovieObject(radarrJson, MediaExternalIds(tmdb = "27205"))!!
        assertThat(movie.title).isEqualTo("Inception")
        assertThat(movie.imdbId).isEqualTo("tt1375666")
        assertThat(movie.rating).isWithin(0.01f).of(8.8f)
        assertThat(movie.providerRatings.map { it.provider }).containsExactly("imdb", "tmdb")
        assertThat(movie.posterUrl).isEqualTo("https://image.tmdb.org/t/p/original/poster.jpg")
        assertThat(movie.backdropUrl).isEqualTo("https://image.tmdb.org/t/p/original/fanart.jpg")
        assertThat(movie.genres).containsExactly("Action", "Science Fiction")

        val sonarr = SonarrSkyHookMetadataAdapter(okHttp, json)
        val showJson = json.parseToJsonElement(
            """
            {
              "tvdbId": 81189,
              "tmdbId": 1396,
              "imdbId": "tt0903747",
              "malIds": [],
              "aniListIds": [999],
              "title": "Breaking Bad",
              "overview": "Chemistry teacher.",
              "firstAired": "2008-01-20",
              "status": "Ended",
              "genres": ["Crime", "Drama"],
              "rating": { "count": 1000, "value": 9.5 },
              "images": [
                { "coverType": "Poster", "url": "https://artworks.thetvdb.com/banners/posters/81189-10.jpg" },
                { "coverType": "Fanart", "url": "https://artworks.thetvdb.com/banners/fanart/original/81189-21.jpg" }
              ],
              "episodes": [
                {
                  "seasonNumber": 1,
                  "episodeNumber": 1,
                  "title": "Pilot",
                  "airDate": "2008-01-20",
                  "runtime": 58,
                  "overview": "Walt begins.",
                  "image": "https://artworks.thetvdb.com/banners/episodes/81189/349232.jpg"
                }
              ]
            }
            """.trimIndent()
        ) as JsonObject
        val show = sonarr.parseShowObject(showJson, MediaExternalIds(tvdb = "81189"))!!
        assertThat(show.title).isEqualTo("Breaking Bad")
        assertThat(show.tmdbId).isEqualTo("1396")
        assertThat(show.anilistId).isEqualTo("999")
        assertThat(show.releaseYear).isEqualTo(2008)
        assertThat(show.episodes.single().episodeTitle).isEqualTo("Pilot")
        assertThat(show.episodes.single().stillUrl)
            .isEqualTo("https://artworks.thetvdb.com/banners/episodes/81189/349232.jpg")
        assertThat(show.providerRatings.map { it.provider }).containsExactly("tvdb")
        assertThat(show.artworkOptions.map { it.source }).contains("TVDB")
    }

    @Test
    fun `AniListMetadataAdapter parses structured anime metadata`() {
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
    }

    @Test
    fun `TraktClientAdapter generates PKCE authorize URL, builds scrobble payloads, and parses watched sync`() = runTest {
        val tokenStore = mockk<TrackerTokenStore>(relaxed = true)
        val verifierSlot = slot<String>()
        val trakt = TraktClientAdapter(okHttp, tokenStore, json)
        val config = TrackerOAuthClientConfig(
            clientId = "trakt_client_123",
            redirectUri = MultiboxClientDefaults.TRAKT_REDIRECT_URI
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
            httpClient = okHttp,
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

    @Test
    fun `TraktMetadataAdapter parses extended=full metadata with WebP images and episodes`() {
        val adapter = TraktMetadataAdapter(okHttp, { "test-trakt-client-id" }, json)
        val showJson = json.parseToJsonElement(
            """
            {
              "title": "Breaking Bad",
              "year": 2008,
              "overview": "Chemistry teacher turns cook.",
              "rating": 9.3,
              "status": "ended",
              "aired_episodes": 62,
              "genres": ["drama", "crime"],
              "ids": { "imdb": "tt0903747", "tmdb": 1396, "tvdb": 81189, "trakt": 1388 },
              "images": {
                "poster": ["media.trakt.tv/shows/1388/medium/poster.webp"],
                "fanart": ["media.trakt.tv/shows/1388/medium/fanart.webp"]
              }
            }
            """.trimIndent()
        ) as JsonObject

        val meta = adapter.parseMediaObject(showJson, isMovie = false, MediaExternalIds(imdb = "tt0903747"))!!
        assertThat(meta.title).isEqualTo("Breaking Bad")
        assertThat(meta.tmdbId).isEqualTo("1396")
        assertThat(meta.posterUrl).isEqualTo("https://media.trakt.tv/shows/1388/medium/poster.webp")
        assertThat(meta.backdropUrl).isEqualTo("https://media.trakt.tv/shows/1388/medium/fanart.webp")
        assertThat(meta.genres).containsExactly("Drama", "Crime")

        val episodes = adapter.parseSeasonEpisodes(
            """[{"season":1,"number":1,"title":"Pilot","runtime":59,"first_aired":"2008-01-21T02:00:00.000Z","images":{"screenshot":["media.trakt.tv/episodes/73482/medium/screenshot.webp"]}}]"""
        )
        assertThat(episodes).hasSize(1)
        assertThat(episodes.single().episodeTitle).isEqualTo("Pilot")
        assertThat(episodes.single().stillUrl).isEqualTo("https://media.trakt.tv/episodes/73482/medium/screenshot.webp")
        assertThat(episodes.single().airDate).isEqualTo("2008-01-21")
    }

    @Test
    fun `FailSafeDohDns falls back across DoH resolvers to system DNS and bypasses local hosts`() {
        val systemIp = InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 1))
        val dohIp = InetAddress.getByAddress("api.themoviedb.org", byteArrayOf(13, 224.toByte(), 161.toByte(), 90))
        val failingPrimary = Dns { throw IllegalStateException("Cloudflare blocked") }
        val workingSecondary = Dns { listOf(dohIp) }
        val systemDns = Dns { listOf(systemIp) }

        val dns = DohDnsSupport.FailSafeDohDns(
            resolvers = listOf(failingPrimary, workingSecondary),
            systemDns = systemDns
        )

        assertThat(dns.lookup("api.themoviedb.org")).containsExactly(dohIp)
        assertThat(dns.lookup("localhost")).containsExactly(systemIp)
        assertThat(dns.lookup("192.168.1.1")).containsExactly(systemIp)
        assertThat(dns.lookup("printer.local")).containsExactly(systemIp)
        assertThat(MultiboxClientDefaults.TRAKT_REDIRECT_URI).isEqualTo("multibox://oauth/callback/trakt")
        assertThat(MultiboxClientDefaults.SIMKL_REDIRECT_URI).isEqualTo("multibox://oauth/callback/simkl")
    }

    @Test
    fun `SimklClientAdapter generates PKCE URL, builds scrobble payloads, and parses sync all-items`() = runTest {
        val tokenStore = mockk<TrackerTokenStore>(relaxed = true)
        val simkl = SimklClientAdapter(okHttp, tokenStore, json)
        val config = TrackerOAuthClientConfig(
            clientId = "simkl_client_123",
            redirectUri = MultiboxClientDefaults.SIMKL_REDIRECT_URI
        )

        val authUrl = simkl.createAuthorizeUrl(config)
        coVerify { tokenStore.savePkceVerifier(MediaTrackerProvider.SIMKL, any()) }
        assertThat(authUrl).contains("client_id=simkl_client_123")
        assertThat(authUrl).contains("code_challenge_method=S256")

        val animePayload = simkl.buildScrobblePayload(
            MediaScrobbleEvent(
                type = VideoMediaType.ANIME,
                ids = MediaExternalIds(mal = "16498", anilist = "16498"),
                seasonNumber = 1,
                episodeNumber = 3,
                progressPercent = 91f
            )
        )!!
        assertThat(animePayload["anime"]?.toString()).contains("\"mal\":16498")
        assertThat(animePayload["episode"]?.toString()).contains("\"number\":3")

        val watched = simkl.parseWatchedHistory(
            """
            {
              "movies": [{"status":"completed","last_watched_at":"2026-11-20T10:00:00Z","movie":{"ids":{"imdb":"tt1375666","tmdb":27205}}}],
              "anime": [{"last_watched_at":"2026-11-21T10:00:00Z","anime":{"ids":{"mal":16498}},"seasons":[{"number":1,"episodes":[{"number":2}]}]}]
            }
            """.trimIndent()
        )
        assertThat(watched).hasSize(2)
        assertThat(watched[0].ids.tmdb).isEqualTo("27205")
        assertThat(watched[1].ids.mal).isEqualTo("16498")
        assertThat(watched[1].episodeNumber).isEqualTo(2)
    }

    @Test
    fun `MdblistClientAdapter builds episode scrobble payloads and parses sync watched`() = runTest {
        val tokenStore = mockk<TrackerTokenStore>(relaxed = true)
        val mdblist = MdblistClientAdapter(okHttp, tokenStore, json)

        val showPayload = mdblist.buildScrobblePayload(
            MediaScrobbleEvent(
                type = VideoMediaType.SHOW,
                ids = MediaExternalIds(imdb = "tt0903747", tmdb = "1396"),
                seasonNumber = 2,
                episodeNumber = 5,
                progressPercent = 42.5f
            )
        )!!
        assertThat(showPayload["show"]?.toString()).contains("\"imdb\":\"tt0903747\"")
        assertThat(showPayload["show"]?.toString()).contains("\"season\":{\"number\":2,\"episode\":{\"number\":5}}")

        val watched = mdblist.parseWatchedHistory(
            """
            {
              "movies": [{"last_watched_at":"2026-11-20T12:00:00Z","movie":{"ids":{"imdb":"tt0111161","tmdb":278}}}],
              "episodes": [{"last_watched_at":"2026-11-21T12:00:00Z","episode":{"season":1,"number":4,"show":{"ids":{"imdb":"tt0903747","tmdb":1396}}}}]
            }
            """.trimIndent()
        )
        assertThat(watched).hasSize(2)
        assertThat(watched[0].ids.imdb).isEqualTo("tt0111161")
        assertThat(watched[1].seasonNumber).isEqualTo(1)
        assertThat(watched[1].episodeNumber).isEqualTo(4)
    }

    @Test
    fun `SonarrSkyHookMetadataAdapter populates season episodeCount from aired episodes`() {
        val sonarr = SonarrSkyHookMetadataAdapter(okHttp, json)
        val epEntries = buildList {
            for (ep in 1..24) {
                add("""{"seasonNumber":1,"episodeNumber":$ep,"title":"S1E$ep","airDate":"2020-10-03"}""")
            }
            for (ep in 1..23) {
                add("""{"seasonNumber":2,"episodeNumber":$ep,"title":"S2E$ep","airDate":"2023-07-06"}""")
            }
            add("""{"seasonNumber":2,"episodeNumber":24,"title":"Unaired Future","airDate":"2099-01-01"}""")
        }.joinToString(",")
        val showJson = json.parseToJsonElement(
            """
            {
              "tvdbId": 377543,
              "imdbId": "tt12343534",
              "title": "JUJUTSU KAISEN",
              "seasons": [
                { "seasonNumber": 1, "images": [] },
                { "seasonNumber": 2, "images": [] }
              ],
              "episodes": [$epEntries]
            }
            """.trimIndent()
        ) as JsonObject

        val parsed = sonarr.parseShowObject(showJson, MediaExternalIds(tvdb = "377543"))!!
        assertThat(parsed.seasons.first { it.seasonNumber == 1 }.episodeCount).isEqualTo(24)
        assertThat(parsed.seasons.first { it.seasonNumber == 2 }.episodeCount).isEqualTo(23)
    }

    @Test
    fun `CompositeMediaMetadataClient prevents Trakt TMDB single-season collapse from inflating multi-season anime S1`() = runTest {
        val radarr = mockk<RadarrMetadataAdapter>(relaxed = true)
        val sonarr = mockk<SonarrSkyHookMetadataAdapter>()
        val trakt = mockk<TraktMetadataAdapter>()
        val aniList = mockk<AniListMetadataAdapter>()
        val enrichment = mockk<MultiSourceEnrichmentAdapter>()
        val simkl = mockk<SimklClientAdapter>()
        val mdblist = mockk<MdblistClientAdapter>()

        val skyhookEps = (1..24).map {
            ResolvedEpisodeMetadata(seasonNumber = 1, episodeNumber = it, episodeTitle = "Ep $it", airDate = "2020-10-03")
        } + (1..23).map {
            ResolvedEpisodeMetadata(seasonNumber = 2, episodeNumber = it, episodeTitle = "S2 Ep $it", airDate = "2023-07-06")
        } + (1..12).map {
            ResolvedEpisodeMetadata(seasonNumber = 3, episodeNumber = it, episodeTitle = "S3 Ep $it", airDate = "2026-01-09")
        }
        val skyhookSeasons = listOf(
            MediaSeasonMetadata(seasonNumber = 1, episodeCount = 24),
            MediaSeasonMetadata(seasonNumber = 2, episodeCount = 23),
            MediaSeasonMetadata(seasonNumber = 3, episodeCount = 12)
        )
        val aniMeta = ResolvedMediaMetadata(
            title = "JUJUTSU KAISEN",
            anilistId = "113415",
            tvdbId = "377543",
            imdbId = "tt12343534",
            episodes = (1..24).map { ResolvedEpisodeMetadata(seasonNumber = 1, episodeNumber = it) },
            seasons = listOf(MediaSeasonMetadata(seasonNumber = 1, episodeCount = 24))
        )
        val skyhookMeta = ResolvedMediaMetadata(
            title = "JUJUTSU KAISEN",
            tvdbId = "377543",
            imdbId = "tt12343534",
            tmdbId = "95479",
            episodes = skyhookEps,
            seasons = skyhookSeasons
        )
        // Trakt returns all 59 TMDB episodes inside Season 1.
        val traktMeta = ResolvedMediaMetadata(
            title = "JUJUTSU KAISEN",
            imdbId = "tt12343534",
            tmdbId = "95479",
            tvdbId = "377543",
            episodes = (1..59).map {
                ResolvedEpisodeMetadata(
                    seasonNumber = 1,
                    episodeNumber = it,
                    episodeTitle = "Trakt $it",
                    rating = 8.4f,
                    airDate = "2021-01-01"
                )
            },
            seasons = listOf(MediaSeasonMetadata(seasonNumber = 1, episodeCount = 59))
        )

        coEvery { aniList.resolve(any()) } returns aniMeta
        coEvery { sonarr.resolve("377543", any()) } returns skyhookMeta
        coEvery { trakt.resolve(VideoMediaType.ANIME, any(), any()) } returns traktMeta
        coEvery { enrichment.enrich(any(), any(), any(), any(), any(), any()) } returns EnrichedSupplementalData()
        coEvery { simkl.fetchPublicRatings(any(), any()) } returns emptyList()
        coEvery { mdblist.fetchPublicRatings(any(), any()) } returns emptyList()

        val client = CompositeMediaMetadataClient(radarr, sonarr, trakt, aniList, enrichment, simkl, mdblist)
        val resolved = client.resolveMedia(
            VideoMediaType.ANIME,
            MediaExternalIds(anilist = "113415", tvdb = "377543", imdb = "tt12343534"),
            setOf(1, 2, 3)
        ).getOrThrow()!!

        val s1 = resolved.seasons.first { it.seasonNumber == 1 }
        val s2 = resolved.seasons.first { it.seasonNumber == 2 }
        val s3 = resolved.seasons.first { it.seasonNumber == 3 }
        assertThat(s1.episodeCount).isEqualTo(24)
        assertThat(s1.episodes).hasSize(24)
        assertThat(s1.episodes.first().rating).isEqualTo(8.4f)
        assertThat(s2.episodeCount).isEqualTo(23)
        assertThat(s3.episodeCount).isEqualTo(12)
        assertThat(resolved.episodes.filter { it.seasonNumber == 1 }).hasSize(24)
    }

    @Test
    fun `CompositeMediaMetadataClient keeps newly aired episodes on ongoing matching seasons`() {
        val sanitized = CompositeMediaMetadataClient.sanitizeSupplementAgainstCanonical(
            type = VideoMediaType.SHOW,
            canonicalSeasons = listOf(MediaSeasonMetadata(seasonNumber = 1, episodeCount = 10)),
            canonicalEpisodes = (1..10).map { ResolvedEpisodeMetadata(seasonNumber = 1, episodeNumber = it) },
            supplementSeasons = listOf(MediaSeasonMetadata(seasonNumber = 1, episodeCount = 11)),
            supplementEpisodes = (1..11).map { ResolvedEpisodeMetadata(seasonNumber = 1, episodeNumber = it) }
        )
        assertThat(sanitized.seasons.single().episodeCount).isEqualTo(11)
        assertThat(sanitized.episodes).hasSize(11)
    }
}
