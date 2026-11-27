package com.hitarashi.multibox.data.applemusic

import android.content.Context
import android.telephony.TelephonyManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class AppleMusicScraperTest {

    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    private fun fakeClient(handler: (okhttp3.Request) -> Pair<Int, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val (code, body) = handler(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("HTTP $code")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    private fun newTokenStore(): AppleMusicTokenStore {
        val dir = Files.createTempDirectory("apple_scraper_test").toFile()
        dir.deleteOnExit()
        return AppleMusicTokenStore(
            PreferenceDataStoreFactory.create(produceFile = { File(dir, "tokens.preferences_pb") })
        )
    }

    private fun mockContext(simIso: String? = "in", networkIso: String? = null): Context {
        val tm = mockk<TelephonyManager>()
        every { tm.simCountryIso } returns simIso
        every { tm.networkCountryIso } returns networkIso
        return mockk<Context>().apply {
            every { getSystemService(Context.TELEPHONY_SERVICE) } returns tm
        }
    }

    @Test
    fun `extracts asset path and developer JWT from browse html and js bundle`() {
        val html = """
            <html><head><script type="module" src="/assets/index~abc123_def.js"></script></head></html>
        """.trimIndent()
        assertThat(AppleMusicScraperService.findAssetPath(html))
            .isEqualTo("/assets/index~abc123_def.js")

        val fakeJwt = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJBcHBsZSJ9.sig123"
        val jsBundle = """var a="ignored",t="$fakeJwt",b=1;const cfg={developerToken:t,locale:"en-US"};"""
        assertThat(AppleMusicScraperService.extractTokenFromBundle(jsBundle)).isEqualTo(fakeJwt)

        // Direct JWT fallback when developerToken assignment isn't present
        val directJwtBundle = """console.log("$fakeJwt");"""
        assertThat(AppleMusicScraperService.extractTokenFromBundle(directJwtBundle)).isEqualTo(fakeJwt)
        assertThat(AppleMusicScraperService.extractTokenFromBundle("no token")).isNull()
    }

    @Test
    fun `scrapes token once, caches it, handles 401 refresh and storefront cascade fallback`() = runBlocking {
        val jwt1 = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiIxIn0.sig1"
        val jwt2 = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiIyIn0.sig2"
        var browseHits = 0
        val seenUserAgents = mutableListOf<String?>()

        val client = fakeClient { req ->
            seenUserAgents += req.header("User-Agent")
            val url = req.url.toString()
            when {
                url == "https://music.apple.com/us/browse" -> {
                    browseHits++
                    200 to """<script src="/assets/index~v$browseHits.js"></script>"""
                }
                url.startsWith("https://music.apple.com/assets/index~v1.js") ->
                    200 to """const t="$jwt1";developerToken:t"""
                url.startsWith("https://music.apple.com/assets/index~v2.js") ->
                    200 to """const t="$jwt2";developerToken:t"""
                url.contains("/v1/catalog/in") && req.header("Authorization") == "Bearer $jwt1" ->
                    401 to """{"error":"expired"}"""
                url.contains("/v1/catalog/in") ->
                    200 to """{"data":[{"id":"101","type":"songs","attributes":{"name":"Song In"}}]}"""
                url.contains("/v1/catalog/us") ->
                    200 to """{"data":[{"id":"102","type":"songs","attributes":{"name":"Song Us"}}]}"""
                else -> 404 to "{}"
            }
        }

        val service = AppleMusicScraperService(mockContext(simIso = "IN"), client, newTokenStore(), json)
        val result = service.fetchSongsByIds(listOf(" 101 ", "102", "101", "invalid id!"))

        assertThat(browseHits).isEqualTo(2) // Initial scrape (jwt1 -> 401) + forced refresh (jwt2)
        assertThat(seenUserAgents.all { it?.contains("Chrome/120") == true }).isTrue()
        assertThat(result.keys).containsExactly("101", "102")
        assertThat(result["101"]?.storefront).isEqualTo("in")
        assertThat(result["102"]?.storefront).isEqualTo("us")

        // Cached token is reused cleanly with empty input fast-path
        assertThat(service.getDeveloperToken()).isEqualTo(jwt2)
        assertThat(service.fetchSongsByIds(listOf("bad id"))).isEmpty()
    }

    @Test
    fun `resolveStorefrontCascade prioritizes SIM, then network ISO, without duplicating us`() {
        val usService = AppleMusicScraperService(mockContext(simIso = "US"), fakeClient { 200 to "" }, newTokenStore(), json)
        val usCascade = usService.resolveStorefrontCascade()
        assertThat(usCascade.first()).isEqualTo("us")
        assertThat(usCascade.count { it == "us" }).isEqualTo(1)

        val netService = AppleMusicScraperService(mockContext(simIso = "1", networkIso = "JP"), fakeClient { 200 to "" }, newTokenStore(), json)
        assertThat(netService.resolveStorefrontCascade().first()).isEqualTo("jp")
    }

    @Test(expected = IOException::class)
    fun `fetchSongsByIds throws IOException on 500 server error`(): Unit = runBlocking {
        val jwt = "eyJhbGciOiJFUzI1NiJ9.eyJ9.sig"
        val store = newTokenStore().apply { saveToken(jwt, System.currentTimeMillis() + 60_000L) }
        val client = fakeClient { 500 to "Server error" }
        val service = AppleMusicScraperService(mockContext(), client, store, json)
        service.fetchSongsByIds(listOf("123"))
    }

    @Test
    fun `parses amp-api song batch response with relationships and artwork template`() {
        val payload = """
            {
              "data": [
                {
                  "id": "1738291045",
                  "type": "songs",
                  "attributes": {
                    "name": "Starboy",
                    "artistName": "The Weeknd",
                    "albumName": "Starboy",
                    "composerName": "Abel Tesfaye",
                    "genreNames": ["R&B/Soul", "Music"],
                    "releaseDate": "2016-11-25",
                    "trackNumber": 1,
                    "discNumber": 1,
                    "durationInMillis": 230453,
                    "isrc": "USUG11600976",
                    "hasLyrics": true,
                    "isAppleDigitalMaster": true,
                    "contentRating": "explicit",
                    "audioTraits": ["lossless", "atmos", "spatial"],
                    "artwork": {
                      "url": "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/art/{w}x{h}bb.jpg",
                      "bgColor": "0e1215",
                      "textColor1": "ffffff"
                    }
                  },
                  "relationships": {
                    "albums": { "data": [{ "id": "1440871397", "type": "albums" }] },
                    "artists": { "data": [{ "id": "479756766", "type": "artists" }] }
                  }
                },
                { "id": "ignored-album", "type": "albums" },
                "not-an-object"
              ]
            }
        """.trimIndent()

        val parsed = AppleMusicScraperService.parseCatalogSongsPayload(payload, "in", 999L, json)
        assertThat(parsed).hasSize(1)
        val song = parsed.first()
        assertThat(song.trackId).isEqualTo("1738291045")
        assertThat(song.title).isEqualTo("Starboy")
        assertThat(song.artistName).isEqualTo("The Weeknd")
        assertThat(song.albumCatalogId).isEqualTo("1440871397")
        assertThat(song.artistCatalogIds).containsExactly("479756766")
        assertThat(song.audioTraits).containsExactly("lossless", "atmos", "spatial")
        assertThat(song.isAppleDigitalMaster).isTrue()
        assertThat(song.storefront).isEqualTo("in")
        assertThat(song.artworkUrl(1000))
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/art/1000x1000bb.jpg")
        assertThat(AppleMusicScraperService.parseCatalogSongsPayload("invalid", "us", 0L, json)).isEmpty()
    }
}
