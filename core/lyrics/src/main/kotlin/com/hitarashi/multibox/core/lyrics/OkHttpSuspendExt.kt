package com.hitarashi.multibox.core.lyrics

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object LyricsHttpSupport {
    val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val ttmlRootRegex = Regex("""<(?:[A-Za-z_][\w.-]*:)?tt(?:\s|>)""", RegexOption.IGNORE_CASE)

    fun looksLikeTtml(raw: String): Boolean {
        val sample = raw.removePrefix("\uFEFF").trimStart().take(4096)
        return ttmlRootRegex.containsMatchIn(sample)
    }
}

internal data class HttpTextResponse(
    val code: Int,
    val isSuccessful: Boolean,
    val body: String
)

internal suspend fun OkHttpClient.getText(
    url: HttpUrl,
    headers: Map<String, String> = emptyMap()
): HttpTextResponse {
    val requestBuilder = Request.Builder().url(url).get()
    headers.forEach { (name, value) -> requestBuilder.header(name, value) }
    val call = newCall(requestBuilder.build())
    return call.awaitText()
}

private suspend fun Call.awaitText(): HttpTextResponse = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        cancel()
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            response.use { res ->
                val bodyString = try {
                    res.body.string()
                } catch (io: IOException) {
                    if (cont.isActive) cont.resumeWithException(io)
                    return
                }
                if (cont.isActive) {
                    cont.resume(
                        HttpTextResponse(
                            code = res.code,
                            isSuccessful = res.isSuccessful,
                            body = bodyString
                        )
                    )
                }
            }
        }
    })
}
