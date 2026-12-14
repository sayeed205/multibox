package com.hitarashi.multibox.core.lyrics

import com.hitarashi.multibox.lyrics.GoogleLyricsTranslator
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricsProvidersMockEngineTest {

    @Test
    fun betterLyrics_fetchesViaKtorMockEngine() = runTest {
        val engine = MockEngine { request ->
            assertTrue(request.url.encodedPath.endsWith("getLyrics"))
            respond(
                content = """{"score":0.92,"ttml":"<tt><body><p>Hello</p></body></tt>"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val provider = BetterLyricsRemoteProvider(
            httpClient = HttpClient(engine),
            baseUrl = "https://mock.boidu.dev/"
        )

        val candidates = provider.fetchCandidates(LyricsTrackQuery("Song", "Artist"))

        assertEquals(1, candidates.size)
        assertEquals(92, candidates.first().matchScore)
        assertEquals(LyricsTimingTier.WORD_SYNCED, candidates.first().timingHint)
    }

    @Test
    fun googleTranslator_postsViaKtorMockEngine() = runTest {
        val engine = MockEngine {
            respond(
                content = """[[["Translated line","src"]]]""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val translator = GoogleLyricsTranslator(httpClient = HttpClient(engine))

        val result = translator.translateLines(listOf("Orig"), "en")

        assertTrue(result.isSuccess)
        assertEquals(listOf("Translated line"), result.getOrThrow())
    }
}
