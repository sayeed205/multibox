package com.hitarashi.multibox.di

import com.google.common.truth.Truth.assertThat
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

class AppModuleHttpHeadersTest {

    private fun executeCapturingHeaders(
        interceptor: Interceptor,
        request: Request
    ): Request {
        lateinit var forwardedRequest: Request
        val terminalInterceptor = Interceptor { chain ->
            forwardedRequest = chain.request()
            Response.Builder()
                .request(forwardedRequest)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(terminalInterceptor)
            .build()

        client.newCall(request).execute().close()
        return forwardedRequest
    }

    @Test
    fun `preserves caller supplied User-Agent and Accept headers`() {
        val chromeUa = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36"
        val request = Request.Builder()
            .url("https://music.apple.com/us/browse")
            .header("User-Agent", chromeUa)
            .header("Accept", "text/html")
            .build()

        val forwardedDefault = executeCapturingHeaders(
            interceptor = createDefaultHeadersInterceptor(defaultAcceptJson = false),
            request = request
        )
        assertThat(forwardedDefault.header("User-Agent")).isEqualTo(chromeUa)
        assertThat(forwardedDefault.header("Accept")).isEqualTo("text/html")

        val forwardedFast = executeCapturingHeaders(
            interceptor = createDefaultHeadersInterceptor(defaultAcceptJson = true),
            request = request
        )
        assertThat(forwardedFast.header("User-Agent")).isEqualTo(chromeUa)
        assertThat(forwardedFast.header("Accept")).isEqualTo("text/html")
    }

    @Test
    fun `applies default Multibox User-Agent when caller omits header`() {
        val request = Request.Builder()
            .url("https://lrclib.net/api/get")
            .build()

        val forwardedDefault = executeCapturingHeaders(
            interceptor = createDefaultHeadersInterceptor(defaultAcceptJson = false),
            request = request
        )
        assertThat(forwardedDefault.header("User-Agent"))
            .isEqualTo("Multibox/0.0.1 (Android; Music Player)")
        assertThat(forwardedDefault.header("Accept")).isNull()

        val forwardedFast = executeCapturingHeaders(
            interceptor = createDefaultHeadersInterceptor(defaultAcceptJson = true),
            request = request
        )
        assertThat(forwardedFast.header("User-Agent"))
            .isEqualTo("Multibox/0.0.1 (Android; Music Player)")
        assertThat(forwardedFast.header("Accept")).isEqualTo("application/json")
    }

    @Test
    fun `androidKoinModules registers cleanly without override definitions`() {
        val mockApp = io.mockk.mockk<android.app.Application>(relaxed = true)
        io.mockk.every { mockApp.applicationContext } returns mockApp
        val koinApp = org.koin.dsl.koinApplication {
            modules(androidKoinModules(mockApp))
        }
        koinApp.close()
    }
}
