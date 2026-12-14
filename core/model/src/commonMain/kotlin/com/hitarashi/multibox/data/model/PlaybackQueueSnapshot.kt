package com.hitarashi.multibox.data.model

import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Serializable
data class PlaybackQueueItemSnapshot(
    val mediaId: String,
    val uri: String,
    val title: String? = null,
    val artist: String? = null,
    val albumTitle: String? = null,
    val artworkUri: String? = null,
    val durationMs: Long? = null,
    val playlistId: String? = null,
)

@Serializable
data class PlaybackQueueSnapshot(
    val items: List<PlaybackQueueItemSnapshot>,
    val currentMediaId: String? = null,
    val currentIndex: Int = 0,
    val currentPositionMs: Long = 0L,
    val playWhenReady: Boolean = false,
    val repeatMode: Int = 0,
    val shuffleEnabled: Boolean = false,
    @OptIn(ExperimentalTime::class)
    val savedAtEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
) {
    /**
     * Slices persisted queue items around [currentIndex] so DataStore never stores multi-megabyte
     * library-wide JSON blobs.
     */
    fun bounded(maxItems: Int = MAX_PERSISTED_ITEMS): PlaybackQueueSnapshot {
        if (items.isEmpty()) return this
        val anchorIndex = currentMediaId
            ?.let { id -> items.indexOfFirst { it.mediaId == id }.takeIf { it >= 0 } }
            ?: currentIndex.coerceIn(0, items.lastIndex)
        if (items.size <= maxItems) {
            return if (anchorIndex == currentIndex) this else copy(currentIndex = anchorIndex)
        }
        val (sliced, shiftedIndex) = items.windowAroundIndex(anchorIndex, maxItems)
        return copy(
            items = sliced,
            currentMediaId = sliced.getOrNull(shiftedIndex)?.mediaId ?: currentMediaId,
            currentIndex = shiftedIndex,
        )
    }

    companion object {
        const val MAX_PERSISTED_ITEMS = 200
        const val MAX_ACTIVE_TIMELINE_ITEMS = 500
    }
}

/**
 * Computes `[start, endExclusive)` centered around [targetIndex] capped at [maxItems].
 */
fun queueWindowBounds(
    targetIndex: Int,
    count: Int,
    maxItems: Int
): IntRange {
    if (count <= 0 || maxItems <= 0) return IntRange.EMPTY
    if (count <= maxItems) return 0 until count
    val clampedTarget = targetIndex.coerceIn(0, count - 1)
    val halfWindow = maxItems / 2
    var start = (clampedTarget - halfWindow).coerceAtLeast(0)
    val end = (start + maxItems).coerceAtMost(count)
    start = (end - maxItems).coerceAtLeast(0)
    return start until end
}

/**
 * Returns a bounded sublist around [targetIndex] together with the shifted target index.
 */
fun <T> List<T>.windowAroundIndex(
    targetIndex: Int,
    maxItems: Int
): Pair<List<T>, Int> {
    if (isEmpty()) return emptyList<T>() to 0
    val clampedTarget = targetIndex.coerceIn(0, lastIndex)
    if (size <= maxItems) return this to clampedTarget
    val bounds = queueWindowBounds(clampedTarget, size, maxItems)
    return subList(bounds.first, bounds.last + 1).toList() to (clampedTarget - bounds.first)
}
