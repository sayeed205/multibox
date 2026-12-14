package com.hitarashi.multibox.utils

import com.hitarashi.multibox.data.network.lyrics.LrcLibHttpException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.delay
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException

object NetworkRetryUtils {
    suspend fun <T> withNetworkRetry(
        operationName: String,
        maxAttempts: Int,
        initialDelayMs: Long,
        shouldRetry: (Throwable) -> Boolean = { it.isRetryableNetworkError() },
        onRetry: (attempt: Int, maxAttempts: Int, throwable: Throwable) -> Unit = { _, _, _ -> },
        block: suspend () -> T
    ): T {
        var delayMs = initialDelayMs
        repeat(maxAttempts) { attempt ->
            try {
                return block()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                val lastAttempt = attempt == maxAttempts - 1
                val retryable = shouldRetry(throwable)
                if (!retryable || lastAttempt) {
                    throw throwable
                }
                onRetry(attempt + 1, maxAttempts, throwable)
                delay(delayMs)
                delayMs *= 2
            }
        }
        error("Unreachable retry state for $operationName")
    }
}

fun Throwable.isRetryableNetworkError(): Boolean {
    return when (this) {
        is IOException -> true
        is LrcLibHttpException -> statusCode == 429 || statusCode >= 500
        is ResponseException -> response.status.value.let { it == 429 || it >= 500 }
        else -> isPlatformRetryableIoException()
    }
}
