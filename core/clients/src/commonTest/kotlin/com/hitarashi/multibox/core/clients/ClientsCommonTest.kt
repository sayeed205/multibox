package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.clients.metadata.RadarrMetadataAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.parseUrl
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ClientsCommonTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun listenBrainzEndpointsRewritesCustomBaseUrlsAcrossPlatforms() {
        val base = ListenBrainzEndpoints.parseBaseUrl("https://maloja.example.com/apis/listenbrainz")
        assertNotNull(base)
        assertEquals("https://maloja.example.com/apis/listenbrainz/", base.toString())
        assertNull(ListenBrainzEndpoints.parseBaseUrl("ftp://invalid.example.com"))

        val rewritten = ListenBrainzEndpoints.rewrite(
            requestUrl = parseUrl("https://api.listenbrainz.org/1/validate-token?token=abc")!!,
            customBaseUrl = base
        )
        assertEquals(
            "https://maloja.example.com/apis/listenbrainz/1/validate-token?token=abc",
            rewritten.toString()
        )
    }

    @Test
    fun listenBrainzAndRadarrWorkInCommonTestWithKtorMockEngine() = runTest {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.contains("/1/validate-token") -> respond(
                    content = """{"valid":true,"user_name":"kmp-user"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                url.contains("api.radarr.video/v1/movie/27205") -> respond(
                    content = """
                        {
                          "TmdbId": 27205,
                          "ImdbId": "tt1375666",
                          "Title": "Inception",
                          "Year": 2010
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                else -> respond(content = "{}", status = HttpStatusCode.NotFound)
            }
        }
        val client = HttpClient(engine)
        val lb = ListenBrainzClientAdapter(client)
        assertEquals("kmp-user", lb.validateToken("tok").getOrThrow())

        val radarr = RadarrMetadataAdapter(client, json)
        val meta = radarr.resolve(MediaExternalIds(tmdb = "27205"))
        assertNotNull(meta)
        assertEquals("Inception", meta.title)
        assertEquals(2010, meta.releaseYear)
        client.close()
    }
}
