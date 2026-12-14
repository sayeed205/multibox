package com.hitarashi.multibox.data.service

/**
 * Keeps the immutable portion of a playback snapshot until the queue itself changes.
 * Advancing to another item only changes index/position, so rebuilding every item's metadata on
 * the player looper would add avoidable work to next/previous actions.
 */
internal class PlaybackSnapshotItemCache<T> {
    @Volatile
    private var cachedItems: List<T>? = null
    private var generation: Int = 0

    inline fun getOrBuild(builder: () -> List<T>): List<T> {
        cachedItems?.let { return it }
        val startGen = synchronized(this) {
            cachedItems?.let { return it }
            generation
        }
        val built = builder()
        synchronized(this) {
            if (generation == startGen) {
                cachedItems = built
            }
        }
        return built
    }

    fun invalidate() {
        synchronized(this) {
            generation++
            cachedItems = null
        }
    }
}
