package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.BangumiTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.KitsuTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MalTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaDexTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaUpdatesTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.ShikimoriTrackerClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class TrackerClientsExtendedTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp: HttpClient = createClientsKtorHttpClient(OkHttpClient())
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val routes = ConcurrentHashMap<String, (String, String) -> Pair<Int, String>>()

    private class InMemoryTokenStore : TrackerTokenStore {
        val tokens = ConcurrentHashMap<MediaTrackerProvider, TrackerTokenBundle>()
        val verifiers = ConcurrentHashMap<MediaTrackerProvider, String>()

        override suspend fun loadToken(provider: MediaTrackerProvider): TrackerTokenBundle? = tokens[provider]
        override suspend fun saveToken(provider: MediaTrackerProvider, bundle: TrackerTokenBundle) {
            tokens[provider] = bundle
        }

        override suspend fun clearToken(provider: MediaTrackerProvider) {
            tokens.remove(provider)
        }

        override suspend fun savePkceVerifier(provider: MediaTrackerProvider, verifier: String) {
            verifiers[provider] = verifier
        }

        override suspend fun consumePkceVerifier(provider: MediaTrackerProvider): String? =
            verifiers.remove(provider)
    }

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val pathWithQuery = exchange.requestURI.path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val reqBody = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val handler = routes[pathWithQuery] ?: routes[exchange.requestURI.path]
            val (code, body) = handler?.invoke(exchange.requestHeaders.getFirst("Authorization").orEmpty(), reqBody)
                ?: (404 to "{}")
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `AniListTrackerClientAdapter syncs reading scrobble and pulls manga collection`() = runTest {
        val tokenStore = InMemoryTokenStore()
        var lastMutation = ""
        routes["/graphql"] = { _, body ->
            when {
                body.contains("Viewer") -> 200 to """{"data":{"Viewer":{"name":"Sayeed","avatar":{"large":"https://a/1.png"}}}}"""
                body.contains("SaveMediaListEntry") -> {
                    lastMutation = body
                    200 to """{"data":{"SaveMediaListEntry":{"id":10,"progress":12,"progressVolumes":2,"status":"COMPLETED"}}}"""
                }
                body.contains("type: MANGA") -> 200 to """
                    {
                      "data": {
                        "MediaListCollection": {
                          "lists": [{
                            "entries": [{
                              "progress": 12,
                              "progressVolumes": 2,
                              "score": 9,
                              "updatedAt": 1700000000,
                              "status": "CURRENT",
                              "media": { "id": 30436, "idMal": 436, "format": "MANGA", "countryOfOrigin": "JP" }
                            }]
                          }]
                        }
                      }
                    }
                """.trimIndent()
                else -> 200 to "{}"
            }
        }

        val al = AniListTrackerClientAdapter(
            httpClient = okHttp,
            tokenStore = tokenStore,
            aniListMetadata = AniListMetadataAdapter(okHttp, json, "$baseUrl/graphql"),
            json = json,
            graphqlUrl = "$baseUrl/graphql",
            oauthAuthorizeUrl = "https://anilist.co/api/v2/oauth/authorize",
            oauthTokenUrl = "$baseUrl/oauth/token"
        )
        val auth = al.completeAuthorization(
            "multibox://oauth/callback/anilist#access_token=al-tok&token_type=Bearer",
            TrackerOAuthClientConfig("5338", redirectUri = MultiboxClientDefaults.ANILIST_REDIRECT_URI)
        ).getOrThrow()
        assertThat((auth as TrackerAuthState.Connected).username).isEqualTo("Sayeed")

        al.scrobbleReading(
            ReadingScrobbleEvent(
                type = ReadingMediaType.MANGA,
                ids = MediaExternalIds(anilist = "30436"),
                chapterNumber = 21.0f,
                volumeNumber = 3,
                totalChapters = 21
            )
        ).getOrThrow()
        assertThat(lastMutation).contains("\"progress\":21")
        assertThat(lastMutation).contains("\"progressVolumes\":3")
        assertThat(lastMutation).contains("\"status\":\"COMPLETED\"")

        val pulled = al.pullReadingHistory().getOrThrow()
        assertThat(pulled).hasSize(1)
        assertThat(pulled.first().ids.anilist).isEqualTo("30436")
        assertThat(pulled.first().chaptersRead).isEqualTo(12f)
        assertThat(pulled.first().volumesRead).isEqualTo(2)
        assertThat(pulled.first().scoreOutOfTen).isEqualTo(9)
    }

    @Test
    fun `MalTrackerClientAdapter completes PKCE refreshes token and syncs reading`() = runTest {
        val tokenStore = InMemoryTokenStore()
        var tokenStage = 0
        var lastPatchBody = ""
        routes["/mal-oauth/token"] = { _, _ ->
            tokenStage++
            if (tokenStage == 1) {
                200 to """{"access_token":"mal-tok-1","refresh_token":"mal-ref-1","expires_in":3600}"""
            } else {
                200 to """{"access_token":"mal-tok-2","refresh_token":"mal-ref-2","expires_in":3600}"""
            }
        }
        routes["/mal-api/users/@me"] = { _, _ ->
            200 to """{"name":"mal_user","picture":"https://mal/u.png"}"""
        }
        routes["/mal-api/manga/436/my_list_status"] = { auth, body ->
            if (auth == "Bearer mal-tok-1") {
                401 to "{}"
            } else {
                lastPatchBody = body
                200 to """{"status":"reading","num_chapters_read":15,"num_volumes_read":2,"score":9}"""
            }
        }
        routes["/mal-api/users/@me/mangalist?fields=list_status,media_type&limit=250"] = { _, _ ->
            200 to """
                {
                  "data": [{
                    "node": { "id": 436, "media_type": "manga" },
                    "list_status": { "status": "reading", "num_chapters_read": 15, "num_volumes_read": 2, "score": 9, "updated_at": "2026-01-01T00:00:00Z" }
                  }],
                  "paging": {}
                }
            """.trimIndent()
        }

        val mal = MalTrackerClientAdapter(
            baseClient = okHttp,
            tokenStore = tokenStore,
            clientIdProvider = MalClientIdProvider { "mal-client" },
            json = json,
            oauthBaseUrl = "$baseUrl/mal-oauth",
            apiBaseUrl = "$baseUrl/mal-api",
            jikanBaseUrl = "$baseUrl/jikan"
        )
        val cfg = TrackerOAuthClientConfig("mal-client", redirectUri = MultiboxClientDefaults.MAL_REDIRECT_URI)
        val url = mal.createAuthorizeUrl(cfg)
        assertThat(url).contains("code_challenge_method=plain")

        val connected = mal.completeAuthorization("multibox://oauth/callback/mal?code=authcode", cfg).getOrThrow()
        assertThat((connected as TrackerAuthState.Connected).username).isEqualTo("mal_user")

        mal.scrobbleReading(
            ReadingScrobbleEvent(
                type = ReadingMediaType.MANGA,
                ids = MediaExternalIds(mal = "436"),
                chapterNumber = 15.5f,
                volumeNumber = 2,
                totalChapters = 21
            )
        ).getOrThrow()
        assertThat(lastPatchBody).contains("num_chapters_read=15")
        assertThat(lastPatchBody).contains("num_volumes_read=2")
        assertThat(tokenStore.loadToken(MediaTrackerProvider.MAL)?.accessToken).isEqualTo("mal-tok-2")

        val pulled = mal.pullReadingHistory().getOrThrow()
        assertThat(pulled).hasSize(1)
        assertThat(pulled.first().ids.mal).isEqualTo("436")
        assertThat(pulled.first().chaptersRead).isEqualTo(15f)
    }

    @Test
    fun `Kitsu MangaUpdates Shikimori Bangumi and MangaDex adapters sign in and scrobble readings`() = runTest {
        val tokenStore = InMemoryTokenStore()

        // Kitsu
        routes["/kitsu/oauth/token"] = { _, _ -> 200 to """{"access_token":"kit-tok","refresh_token":"kit-ref","expires_in":3600}""" }
        routes["/kitsu/edge/users?filter[self]=true"] = { _, _ ->
            200 to """{"data":[{"id":"77","attributes":{"name":"KitsuFan"}}]}"""
        }
        routes["/kitsu/edge/library-entries?filter%5BuserId%5D=77&filter%5BmangaId%5D=1958"] = { _, _ ->
            200 to """{"data":[]}"""
        }
        routes["/kitsu/edge/library-entries"] = { _, body ->
            assertThat(body).contains("\"progress\":10")
            200 to """{"data":{"id":"9001"}}"""
        }

        val kitsu = KitsuTrackerClientAdapter(okHttp, tokenStore, json, "$baseUrl/kitsu/oauth/token", "$baseUrl/kitsu/edge")
        kitsu.signInWithPassword(TrackerPasswordCredentials("fan@example.com", "secret")).getOrThrow()
        kitsu.scrobbleReading(ReadingScrobbleEvent(ReadingMediaType.MANGA, MediaExternalIds(kitsu = "1958"), 10f)).getOrThrow()

        // MangaUpdates
        routes["/mu/account/login"] = { _, _ -> 200 to """{"context":{"session_token":"mu-tok","uid":42}}""" }
        var muAdded = false
        routes["/mu/lists/series/update"] = { _, _ ->
            if (!muAdded) 404 to "{}" else 200 to "{}"
        }
        routes["/mu/lists/series"] = { _, _ ->
            muAdded = true
            200 to "{}"
        }
        val mu = MangaUpdatesTrackerClientAdapter(okHttp, tokenStore, json, "$baseUrl/mu")
        mu.signInWithPassword(TrackerPasswordCredentials("mu_user", "pw")).getOrThrow()
        mu.scrobbleReading(ReadingScrobbleEvent(ReadingMediaType.MANGA, MediaExternalIds(mu = "1531"), 5f)).getOrThrow()
        assertThat(muAdded).isTrue()

        // Shikimori
        routes["/shiki/oauth/token"] = { _, _ -> 200 to """{"access_token":"sh-tok","refresh_token":"sh-ref","expires_in":3600}""" }
        routes["/shiki/api/users/whoami"] = { _, _ -> 200 to """{"id":99,"nickname":"ShikiUser"}""" }
        var shikiBody = ""
        routes["/shiki/api/v2/user_rates"] = { _, body ->
            shikiBody = body
            200 to """{"id":555}"""
        }
        val shiki = ShikimoriTrackerClientAdapter(
            okHttp,
            tokenStore,
            ShikimoriOAuthCredentialsProvider { ProviderOAuthCredentials("sid", "ssec") },
            json,
            "$baseUrl/shiki"
        )
        shiki.completeAuthorization("code123", TrackerOAuthClientConfig("sid", "ssec", MultiboxClientDefaults.SHIKIMORI_REDIRECT_URI)).getOrThrow()
        shiki.scrobble(MediaScrobbleEvent(VideoMediaType.ANIME, MediaExternalIds(mal = "1"), episodeNumber = 4)).getOrThrow()
        assertThat(shikiBody).contains("\"target_type\":\"Anime\"")

        // Bangumi
        routes["/bgm/oauth/access_token"] = { _, _ -> 200 to """{"access_token":"bgm-tok","refresh_token":"bgm-ref","expires_in":3600,"user_id":123}""" }
        routes["/bgm/v0/me"] = { _, _ -> 200 to """{"username":"bgm_user"}""" }
        var bgmBody = ""
        routes["/bgm/v0/users/-/collections/333"] = { _, body ->
            bgmBody = body
            202 to "{}"
        }
        val bgm = BangumiTrackerClientAdapter(
            okHttp,
            tokenStore,
            BangumiOAuthCredentialsProvider { ProviderOAuthCredentials("bid", "bsec") },
            json,
            "$baseUrl/bgm",
            "$baseUrl/bgm"
        )
        bgm.completeAuthorization("bgmcode", TrackerOAuthClientConfig("bid", "bsec", MultiboxClientDefaults.BANGUMI_REDIRECT_URI)).getOrThrow()
        bgm.scrobbleReading(ReadingScrobbleEvent(ReadingMediaType.MANGA, MediaExternalIds(bangumi = "333"), 8f)).getOrThrow()
        assertThat(bgmBody).contains("\"ep_status\":8")

        // MangaDex
        routes["/md-auth/token"] = { _, _ -> 200 to """{"access_token":"md-tok","refresh_token":"md-ref","expires_in":900}""" }
        routes["/md-api/user/me"] = { _, _ -> 200 to """{"data":{"id":"u1","attributes":{"username":"MdReader"}}}""" }
        routes["/md-api/manga/uuid-1/status"] = { _, _ -> 200 to """{"result":"ok"}""" }
        routes["/md-api/manga/status"] = { _, _ -> 200 to """{"statuses":{"uuid-1":"reading"}}""" }
        val md = MangaDexTrackerClientAdapter(okHttp, tokenStore, json, "$baseUrl/md-auth/token", "$baseUrl/md-api")
        md.signInWithPassword(TrackerPasswordCredentials("MdReader", "pw", clientId = "cid", clientSecret = "csec")).getOrThrow()
        md.scrobbleReading(ReadingScrobbleEvent(ReadingMediaType.MANGA, MediaExternalIds(md = "uuid-1"), 3f)).getOrThrow()
        val mdPulled = md.pullReadingHistory().getOrThrow()
        assertThat(mdPulled).hasSize(1)
        assertThat(mdPulled.first().ids.md).isEqualTo("uuid-1")
    }
}
