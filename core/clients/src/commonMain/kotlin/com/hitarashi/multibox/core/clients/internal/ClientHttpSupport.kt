package com.hitarashi.multibox.core.clients.internal

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLParameter
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.roundToLong

internal const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"
internal const val VND_API_JSON_MEDIA_TYPE = "application/vnd.api+json"
internal const val TRACKER_USER_AGENT = "Multibox/1.0 (https://github.com/sayeed205/multibox)"

internal class HttpStatusException(
    val code: Int,
    message: String,
    val responseBody: String = ""
) : IOException(message)

internal data class HttpRawResponse(
    val code: Int,
    val body: String,
    val headers: Headers
) {
    val isSuccessful: Boolean get() = code in 200..299
    fun header(name: String): String? = headers[name]
}

internal inline fun <R> runSuspendCatching(block: () -> R): Result<R> =
    try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (t: Throwable) {
        Result.failure(t)
    }

internal fun buildUrl(
    baseUrl: String,
    pathSegments: List<String> = emptyList(),
    queryParams: List<Pair<String, String>> = emptyList()
): String = URLBuilder(baseUrl).apply {
    if (pathSegments.isNotEmpty()) {
        appendPathSegments(pathSegments)
    }
    queryParams.forEach { (key, value) ->
        encodedParameters.append(
            key.encodeURLParameter(spaceToPlus = false),
            value.encodeURLParameter(spaceToPlus = false)
        )
    }
}.buildString()

internal fun buildUrl(
    baseUrl: String,
    vararg queryParams: Pair<String, String>
): String = buildUrl(baseUrl, emptyList(), queryParams.toList())

internal suspend fun HttpClient.executeRaw(
    url: String,
    method: HttpMethod = HttpMethod.Get,
    headers: Map<String, String> = emptyMap(),
    bodyText: String? = null,
    contentType: String = JSON_MEDIA_TYPE,
    retryOn429: Boolean = false
): HttpRawResponse {
    suspend fun executeOnce(): HttpRawResponse {
        val response = request(url) {
            this.method = method
            headers.forEach { (name, value) ->
                header(name, value)
            }
            if (bodyText != null) {
                setBody(TextContent(bodyText, ContentType.parse(contentType)))
            }
        }
        return HttpRawResponse(
            code = response.status.value,
            body = response.bodyAsText(),
            headers = response.headers
        )
    }

    val first = executeOnce()
    if (!retryOn429 || first.code != 429) return first
    val retryAfterSec = first.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 15L) ?: 2L
    delay(retryAfterSec * 1000L)
    return executeOnce()
}

internal suspend fun HttpClient.executeText(
    url: String,
    method: HttpMethod = HttpMethod.Get,
    headers: Map<String, String> = emptyMap(),
    bodyText: String? = null,
    contentType: String = JSON_MEDIA_TYPE,
    retryOn429: Boolean = false
): Result<String> = runSuspendCatching {
    val response = executeRaw(
        url = url,
        method = method,
        headers = headers,
        bodyText = bodyText,
        contentType = contentType,
        retryOn429 = retryOn429
    )
    if (!response.isSuccessful) {
        throw HttpStatusException(response.code, "HTTP ${response.code} for $url", response.body)
    }
    response.body
}

internal suspend fun HttpClient.executeFormText(
    url: String,
    formParams: List<Pair<String, String>>,
    headers: Map<String, String> = emptyMap(),
    method: HttpMethod = HttpMethod.Post,
    retryOn429: Boolean = false
): Result<String> = runSuspendCatching {
    suspend fun executeOnce(): HttpRawResponse {
        val response = submitForm(
            url = url,
            formParameters = parameters {
                formParams.forEach { (key, value) -> append(key, value) }
            }
        ) {
            this.method = method
            headers.forEach { (name, value) -> header(name, value) }
        }
        return HttpRawResponse(
            code = response.status.value,
            body = response.bodyAsText(),
            headers = response.headers
        )
    }

    val first = executeOnce()
    val effective = if (retryOn429 && first.code == 429) {
        val retryAfterSec = first.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 15L) ?: 2L
        delay(retryAfterSec * 1000L)
        executeOnce()
    } else {
        first
    }
    if (!effective.isSuccessful) {
        throw HttpStatusException(effective.code, "HTTP ${effective.code} for $url", effective.body)
    }
    effective.body
}

internal suspend fun HttpClient.executeFormJsonObject(
    url: String,
    json: Json,
    formParams: List<Pair<String, String>>,
    headers: Map<String, String> = emptyMap(),
    method: HttpMethod = HttpMethod.Post,
    retryOn429: Boolean = false
): Result<JsonObject> = executeFormText(
    url = url,
    formParams = formParams,
    headers = headers,
    method = method,
    retryOn429 = retryOn429
).mapCatching { body ->
    json.parseToJsonElement(body) as JsonObject
}

internal suspend fun HttpClient.executeJsonObject(
    url: String,
    json: Json,
    method: HttpMethod = HttpMethod.Get,
    headers: Map<String, String> = emptyMap(),
    bodyText: String? = null,
    contentType: String = JSON_MEDIA_TYPE,
    retryOn429: Boolean = false
): Result<JsonObject> = executeText(
    url = url,
    method = method,
    headers = headers,
    bodyText = bodyText,
    contentType = contentType,
    retryOn429 = retryOn429
).mapCatching { body ->
    json.parseToJsonElement(body) as JsonObject
}

internal suspend fun HttpClient.executeJsonArray(
    url: String,
    json: Json,
    method: HttpMethod = HttpMethod.Get,
    headers: Map<String, String> = emptyMap(),
    bodyText: String? = null,
    contentType: String = JSON_MEDIA_TYPE,
    retryOn429: Boolean = false
): Result<JsonArray> = executeText(
    url = url,
    method = method,
    headers = headers,
    bodyText = bodyText,
    contentType = contentType,
    retryOn429 = retryOn429
).mapCatching { body ->
    json.parseToJsonElement(body) as JsonArray
}

@OptIn(ExperimentalEncodingApi::class)
internal fun basicAuthHeader(username: String, password: String): String =
    "Basic " + Base64.encode("$username:$password".encodeToByteArray())

internal fun formatOneDecimal(value: Double): String {
    val scaled = (value * 10.0).roundToLong()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled)
    return "$sign${absScaled / 10}.${absScaled % 10}"
}

internal fun formatTwoDecimals(value: Double): String {
    val scaled = (value * 100.0).roundToLong()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled)
    val frac = (absScaled % 100).toString().padStart(2, '0')
    return "$sign${absScaled / 100}.$frac"
}

internal fun JsonObject.strOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonObject.intOrNull(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

internal fun JsonObject.longOrNull(key: String): Long? =
    (this[key] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.boolOrNull(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.doubleOrNull(key: String): Double? =
    (this[key] as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.objOrNull(key: String): JsonObject? =
    this[key] as? JsonObject

internal fun JsonObject.arrOrNull(key: String): JsonArray? =
    this[key] as? JsonArray

internal fun JsonObject.stringList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { elem ->
        (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }.orEmpty()
