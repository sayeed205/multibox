package com.hitarashi.multibox.core.clients.internal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
internal val VND_API_JSON_MEDIA_TYPE = "application/vnd.api+json".toMediaType()
internal const val TRACKER_USER_AGENT = "Multibox/1.0 (https://github.com/sayeed205/multibox)"

/**
 * Retries HTTP 429 rate-limit responses honoring `Retry-After` headers (bounded up to 3 attempts),
 * adapted from `trakt/showly`'s `TraktRetryInterceptor` without blocking dispatcher threads unnecessarily.
 */
internal class RateLimitRetryInterceptor(
    private val maxRetries: Int = 3,
    private val defaultBackoffMs: Long = 2_000L
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var response = chain.proceed(request)
        var attempt = 0
        while (response.code == 429 && attempt < maxRetries) {
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
            val delayMs = (retryAfterSec?.times(1_000L) ?: defaultBackoffMs).coerceIn(500L, 15_000L)
            response.close()
            try {
                Thread.sleep(delayMs)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted during rate-limit backoff", interrupted)
            }
            attempt++
            response = chain.proceed(request)
        }
        return response
    }
}

internal fun OkHttpClient.executeJsonObject(request: Request, json: Json): Result<JsonObject> =
    executeText(request).mapCatching { body ->
        json.parseToJsonElement(body) as? JsonObject
            ?: throw IOException("Expected JSON object from ${request.url.host}")
    }

internal fun OkHttpClient.executeJsonArray(request: Request, json: Json): Result<JsonArray> =
    executeText(request).mapCatching { body ->
        json.parseToJsonElement(body) as? JsonArray
            ?: throw IOException("Expected JSON array from ${request.url.host}")
    }

internal fun OkHttpClient.executeText(request: Request): Result<String> = runCatching {
    newCall(request).execute().use { response ->
        val rawBody = response.body.string()
        if (!response.isSuccessful) {
            throw HttpStatusException(response.code, response.message, rawBody)
        }
        rawBody
    }
}

internal class HttpStatusException(
    val code: Int,
    message: String,
    val responseBody: String
) : IOException("HTTP $code $message")

internal fun JsonObject.strOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", ignoreCase = true)
    }

internal fun JsonObject.intOrNull(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

internal fun JsonObject.longOrNull(key: String): Long? =
    (this[key] as? JsonPrimitive)?.longOrNull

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
