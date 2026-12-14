package com.hitarashi.multibox.utils

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates single-flight on-demand/background metadata hydration with exponential backoff
 * (`12h -> 3d -> 7d`) for unresolved keys so repeated scrolls or sync passes never storm APIs.
 */
class MetadataOnDemandCoordinator(
    private val maxTrackedKeys: Int = 10_000
) {
    private val mutex = Mutex()
    private val inFlightKeys = HashSet<String>()
    private val failureCounts = LinkedHashMap<String, Int>()
    private val nextRetryAtMs = LinkedHashMap<String, Long>()

    suspend fun claimEligible(keys: Collection<String>, nowMs: Long): List<String> = mutex.withLock {
        val claimed = ArrayList<String>(keys.size)
        for (raw in keys) {
            val key = raw.trim()
            if (key.isEmpty() || key in inFlightKeys) continue
            val retryAt = nextRetryAtMs[key] ?: 0L
            if (retryAt <= nowMs) {
                inFlightKeys.add(key)
                claimed.add(key)
            }
        }
        claimed
    }

    suspend fun markSucceeded(key: String) = mutex.withLock {
        val clean = key.trim()
        inFlightKeys.remove(clean)
        failureCounts.remove(clean)
        nextRetryAtMs.remove(clean)
    }

    suspend fun markFailed(key: String, nowMs: Long) = mutex.withLock {
        val clean = key.trim()
        inFlightKeys.remove(clean)
        if (clean.isEmpty()) return@withLock
        val attempts = (failureCounts[clean] ?: 0) + 1
        failureCounts[clean] = attempts
        nextRetryAtMs[clean] = nowMs + backoffDurationMs(attempts)
        trimIfNeeded()
    }

    suspend fun releaseUnprocessed(keys: Collection<String>) = mutex.withLock {
        keys.forEach { inFlightKeys.remove(it.trim()) }
    }

    private fun trimIfNeeded() {
        while (nextRetryAtMs.size > maxTrackedKeys) {
            val eldest = nextRetryAtMs.keys.firstOrNull() ?: break
            nextRetryAtMs.remove(eldest)
            failureCounts.remove(eldest)
        }
    }

    private fun backoffDurationMs(attempts: Int): Long = when {
        attempts <= 1 -> 12L * 60L * 60L * 1000L
        attempts == 2 -> 3L * 24L * 60L * 60L * 1000L
        else -> 7L * 24L * 60L * 60L * 1000L
    }
}
