package com.hitarashi.multibox.core.lyrics

import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException
import java.util.Base64

class LyricsProvidersTest {

    private fun fakeClient(handler: (Request) -> Response): HttpClient =
        createKtorClientFromOkHttp(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain -> handler(chain.request()) })
                .build()
        )

    private fun jsonResponse(request: Request, code: Int, json: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()

    private fun textResponse(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(body.toResponseBody("text/plain".toMediaType()))
            .build()

    @Test
    fun betterLyrics_decodesNestedJsonTtmlPayload() = runTest {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:01.00\">Hello</p></div></body></tt>"
        val escaped = ttml.replace("\"", "\\\"")
        val client = fakeClient { req ->
            jsonResponse(req, 200, """{"score":0.95,"ttml":"$escaped"}""")
        }
        val provider = BetterLyricsRemoteProvider(client, baseUrl = "https://mock.boidu.dev/")

        val results = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist", "Album", 200))

        assertThat(results).hasSize(1)
        assertThat(results.first().rawLyrics).contains("<tt ")
        assertThat(results.first().timingHint).isEqualTo(LyricsTimingTier.WORD_SYNCED)
        assertThat(results.first().matchScore).isEqualTo(95)
    }

    @Test(expected = IOException::class)
    fun betterLyrics_throwsIOExceptionOnServer503() = runTest {
        val client = fakeClient { req -> textResponse(req, 503, "down") }
        val provider = BetterLyricsRemoteProvider(client, baseUrl = "https://mock.boidu.dev/")
        provider.fetchCandidates(LyricsTrackQuery("Song", "Artist"))
    }

    @Test
    fun youLyPlus_failsOverMirrorAndFormatsWordSyllables() = runTest {
        val visited = mutableListOf<String>()
        val client = fakeClient { req ->
            visited += req.url.toString()
            when {
                req.url.host == "m1.test" -> textResponse(req, 500, "err")
                req.url.encodedPath == "/v1/ttml/get" -> textResponse(req, 404, "")
                else -> jsonResponse(
                    req,
                    200,
                    """{"type":"Word","lyrics":[{"time":1500,"text":"Hello world","syllabus":[{"time":1500,"text":"Hello "},{"time":2000,"text":"world"}]}]}"""
                )
            }
        }
        val provider = YouLyPlusRemoteProvider(
            httpClient = client,
            mirrorBaseUrls = listOf("https://m1.test/", "https://m2.test/")
        )

        val results = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist", durationSeconds = 180))

        assertThat(visited.any { "m1.test" in it }).isTrue()
        assertThat(results).hasSize(1)
        assertThat(results.first().rawLyrics).isEqualTo("[00:01.500]<00:01.500>Hello <00:02.000>world")
        assertThat(results.first().timingHint).isEqualTo(LyricsTimingTier.WORD_SYNCED)
    }

    @Test
    fun binimum_prefersWordTimedCandidateAndFetchesTtml() = runTest {
        val client = fakeClient { req ->
            when {
                req.url.host == "lookup.test" -> jsonResponse(
                    req,
                    200,
                    """{"results":[
                        {"lyricsUrl":"http://cdn.test/line.ttml","timing_type":"line","duration":200.0},
                        {"lyricsUrl":"http://cdn.test/word.ttml","timing_type":"word","duration":201.0}
                    ]}"""
                )
                req.url.encodedPath == "/word.ttml" -> textResponse(req, 200, "<tt><body><div><p>Word</p></div></body></tt>")
                else -> textResponse(req, 404, "")
            }
        }
        val provider = BinimumRemoteProvider(client, lookupUrl = "http://lookup.test/", allowHttpInTests = true)

        val results = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist", durationSeconds = 200), limit = 1)

        assertThat(results).hasSize(1)
        assertThat(results.first().rawLyrics).contains("Word")
        assertThat(results.first().timingHint).isEqualTo(LyricsTimingTier.WORD_SYNCED)
    }

    @Test
    fun lrcRed_filtersDurationBeyond3SecondsAndIncludesUserAgent() = runTest {
        var seenUserAgent: String? = null
        val client = fakeClient { req ->
            seenUserAgent = req.header("User-Agent")
            when (req.url.encodedPath) {
                "/search.json" -> jsonResponse(
                    req,
                    200,
                    """{"hits":[
                        {"isrc":"USABC1234567","title":"My Song","artist":"The Artist","duration":190.0,"byModel":false},
                        {"isrc":"USXYZ9999999","title":"My Song","artist":"The Artist","duration":181.5,"byModel":false}
                    ]}"""
                )
                "/s/USXYZ9999999.ttml" -> textResponse(req, 200, "<tt><body><div><p>Good</p></div></body></tt>")
                else -> textResponse(req, 404, "")
            }
        }
        val provider = LrcRedRemoteProvider(client, baseUrl = "https://lrcred.test/", userAgent = "Multibox/Test")

        val results = provider.fetchCandidates(LyricsTrackQuery("My Song", "The Artist", durationSeconds = 180))

        assertThat(seenUserAgent).isEqualTo("Multibox/Test")
        assertThat(results).hasSize(1)
        assertThat(results.first().providerUrl).isEqualTo("https://lrc.red")
        assertThat(results.first().rawLyrics).contains("Good")
    }

    @Test
    fun kuGou_decodesBase64AndStripsCreditLines() = runTest {
        val rawLrc = "[00:00.00]作词 : Someone\n[00:12.34]Real lyric line"
        val b64 = Base64.getEncoder().encodeToString(rawLrc.toByteArray(Charsets.UTF_8))
        val client = fakeClient { req ->
            when {
                "search/song" in req.url.encodedPath -> jsonResponse(
                    req,
                    200,
                    """{"data":{"info":[{"duration":180,"hash":"abc"}]}}"""
                )
                req.url.encodedPath == "/search" -> jsonResponse(
                    req,
                    200,
                    """{"candidates":[{"id":77,"duration":180000,"accesskey":"key77"}]}"""
                )
                req.url.encodedPath == "/download" -> jsonResponse(req, 200, """{"content":"$b64"}""")
                else -> textResponse(req, 404, "")
            }
        }
        val provider = KuGouRemoteProvider(
            httpClient = client,
            songSearchBaseUrl = "https://kugousearch.test/",
            lyricsBaseUrl = "https://kugoulyrics.test/"
        )

        val results = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist", durationSeconds = 180))

        assertThat(results).hasSize(1)
        assertThat(results.first().rawLyrics).isEqualTo("[00:12.34]Real lyric line")
    }

    @Test
    fun unison_returnsSubmitterAttribution() = runTest {
        val client = fakeClient { req ->
            if (req.url.encodedPath == "/lyrics") {
                jsonResponse(
                    req,
                    200,
                    """{"success":true,"data":{"id":42,"lyrics":"[00:02.00]Hello","format":"lrc","syncType":"LINE","hidden":false,"submitter":{"keyId":"alice","displayName":"Alice"}}}"""
                )
            } else {
                jsonResponse(req, 200, """{"success":true,"data":[]}""")
            }
        }
        val provider = UnisonRemoteProvider(client, baseUrl = "https://unison.test/")

        val results = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist"))

        assertThat(results).hasSize(1)
        assertThat(results.first().author).isEqualTo("Alice")
        assertThat(results.first().authorUrl).isEqualTo("https://unison.test/u/alice")
        assertThat(results.first().providerUrl).isEqualTo("https://unison.test/lyrics/42")
    }

    @Test
    fun lrcRed_queriesDirectIsrcFirstWhenProvided() = runTest {
        val seenPaths = mutableListOf<String>()
        val client = fakeClient { req ->
            seenPaths += req.url.encodedPath
            when (req.url.encodedPath) {
                "/s/GBAHS1600463.ttml" -> textResponse(req, 200, "<tt><body><div><p>Shape</p></div></body></tt>")
                else -> textResponse(req, 404, "")
            }
        }
        val provider = LrcRedRemoteProvider(client, baseUrl = "https://lrcred.test/", userAgent = "Multibox/Test")

        val results = provider.fetchCandidates(
            LyricsTrackQuery("Shape of You", "Ed Sheeran", durationSeconds = 233, isrc = "gbahs1600463")
        )

        assertThat(seenPaths).containsExactly("/s/GBAHS1600463.ttml")
        assertThat(results).hasSize(1)
        assertThat(results.first().rawLyrics).contains("Shape")
        assertThat(results.first().timingHint).isEqualTo(LyricsTimingTier.WORD_SYNCED)
    }
}
