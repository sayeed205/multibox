package com.hitarashi.multibox.lyrics

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.lyrics.createKtorClientFromOkHttp
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Test
import java.util.Locale

class LyricsTranslationServiceTest {

    @Test
    fun `translates batch preserving blank lines and line alignment`() = runTest {
        val translator = createTranslator { query ->
            val lines = query.lines()
            val translated = lines.joinToString("\n") { line ->
                if (line.startsWith("[[MBX_TR_")) line else "EN($line)"
            }
            googleTranslateJson(translated)
        }

        val result = translator.translateLines(
            lines = listOf("ओ नादान परिंदे घर आजा", "", "क्यूँ देश बिदेश फिरे मारा"),
            targetLanguageCode = "en"
        )

        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).containsExactly(
            "EN(ओ नादान परिंदे घर आजा)",
            "",
            "EN(क्यूँ देश बिदेश फिरे मारा)"
        ).inOrder()
    }

    @Test
    fun `falls back cleanly when service alters separator`() = runTest {
        var callCount = 0
        val translator = createTranslator { query ->
            callCount++
            if (callCount == 1) {
                googleTranslateJson("corrupted single output")
            } else {
                val out = query.lines().joinToString("\n") { "ES:$it" }
                googleTranslateJson(out)
            }
        }

        val result = translator.translateLines(
            lines = listOf("Hello", "World"),
            targetLanguageCode = "es"
        )

        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).containsExactly("ES:Hello", "ES:World").inOrder()
    }

    @Test
    fun `returns failure on non-2xx HTTP response`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .body("rate limited".toResponseBody("text/plain".toMediaType()))
                    .build()
            })
            .build()

        val result = GoogleLyricsTranslator(createKtorClientFromOkHttp(client)).translateLines(listOf("Hola"), "en")

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `default target code resolves locale variants cleanly`() {
        assertThat(LyricsTranslationLanguages.defaultTargetCode(Locale.forLanguageTag("hi-IN"))).isEqualTo("hi")
        assertThat(LyricsTranslationLanguages.defaultTargetCode(Locale.forLanguageTag("zh-TW"))).isEqualTo("zh-TW")
        assertThat(LyricsTranslationLanguages.defaultTargetCode(Locale.forLanguageTag("en-US"))).isEqualTo("en")
    }

    @Test
    fun `smart auto-translate skips lyrics already matching target language`() {
        assertThat(
            LyricsAutoTranslationHeuristics.shouldAutoTranslate(
                listOf("Well, I found a woman, stronger than anyone I know", "She shares my dreams"),
                "en"
            )
        ).isFalse()
        assertThat(
            LyricsAutoTranslationHeuristics.shouldAutoTranslate(
                listOf("ओ नादान परिंदे घर आजा", "क्यूँ देश बिदेश फिरे मारा"),
                "hi"
            )
        ).isFalse()
    }

    @Test
    fun `smart auto-translate triggers when lyrics differ from target language`() {
        assertThat(
            LyricsAutoTranslationHeuristics.shouldAutoTranslate(
                listOf("ओ नादान परिंदे घर आजा", "क्यूँ देश बिदेश फिरे मारा"),
                "en"
            )
        ).isTrue()
        assertThat(
            LyricsAutoTranslationHeuristics.shouldAutoTranslate(
                listOf("O nadaan parinde ghar aaja", "Kyun desh bidesh phire maara"),
                "en"
            )
        ).isTrue()
        assertThat(
            LyricsAutoTranslationHeuristics.shouldAutoTranslate(
                listOf("Well, I found a woman", "She shares my dreams"),
                "hi"
            )
        ).isTrue()
    }

    private fun createTranslator(handler: (String) -> String): GoogleLyricsTranslator {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val buffer = Buffer()
                chain.request().body?.writeTo(buffer)
                val encoded = buffer.readUtf8()
                val queryParam = encoded.split("&")
                    .firstOrNull { it.startsWith("q=") }
                    ?.removePrefix("q=")
                    .orEmpty()
                val decoded = java.net.URLDecoder.decode(queryParam, "UTF-8")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(handler(decoded).toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        return GoogleLyricsTranslator(createKtorClientFromOkHttp(client))
    }

    private fun googleTranslateJson(translatedText: String): String {
        val segment = JsonArray(listOf(JsonPrimitive(translatedText), JsonPrimitive("src")))
        val root = JsonArray(listOf(JsonArray(listOf(segment))))
        return root.toString()
    }
}
