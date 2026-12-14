package com.hitarashi.multibox.core.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.parameters
import kotlinx.serialization.json.Json

data class HttpTextResponse(
    val code: Int,
    val body: String
) {
    val isSuccessful: Boolean
        get() = code in 200..299
}

object LyricsHttpSupport {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun buildUrl(
        baseUrl: String,
        vararg queryParams: Pair<String, String>
    ): String {
        val builder = URLBuilder(baseUrl)
        queryParams.forEach { (key, value) ->
            builder.parameters.append(key, value)
        }
        return builder.buildString()
    }

    fun looksLikeTtml(raw: String): Boolean {
        val trimmed = raw.removePrefix("\uFEFF").trimStart()
        return trimmed.startsWith("<tt", ignoreCase = true) ||
            (trimmed.startsWith("<?xml", ignoreCase = true) && trimmed.contains("<tt", ignoreCase = true))
    }
}

suspend fun HttpClient.getText(
    url: String,
    headers: Map<String, String> = emptyMap()
): HttpTextResponse {
    val response = get(url) {
        headers.forEach { (name, value) ->
            header(name, value)
        }
    }
    return HttpTextResponse(
        code = response.status.value,
        body = response.bodyAsText()
    )
}

suspend fun HttpClient.postFormText(
    url: String,
    formParams: List<Pair<String, String>>,
    headers: Map<String, String> = emptyMap()
): HttpTextResponse {
    val response = submitForm(
        url = url,
        formParameters = parameters {
            formParams.forEach { (key, value) ->
                append(key, value)
            }
        }
    ) {
        headers.forEach { (name, value) ->
            header(name, value)
        }
    }
    return HttpTextResponse(
        code = response.status.value,
        body = response.bodyAsText()
    )
}
