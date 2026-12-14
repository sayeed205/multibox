package com.hitarashi.multibox.utils

/**
 * Thread-safe bounded cache with FIFO/LRU-style eviction using [PlatformLock]
 * so common KMP repositories avoid `android.util.LruCache`.
 */
class BoundedLruCache<K : Any, V : Any>(
    private val maxSize: Int
) {
    init {
        require(maxSize > 0) { "maxSize must be positive, got $maxSize" }
    }

    private val lock = PlatformLock()
    private val map = LinkedHashMap<K, V>(16)

    operator fun get(key: K): V? = lock.withLock {
        val value = map.remove(key) ?: return@withLock null
        map[key] = value
        value
    }

    fun put(key: K, value: V): V? = lock.withLock {
        val previous = map.remove(key)
        map[key] = value
        while (map.size > maxSize) {
            val eldestKey = map.keys.firstOrNull() ?: break
            map.remove(eldestKey)
        }
        previous
    }

    fun remove(key: K): V? = lock.withLock {
        map.remove(key)
    }

    fun evictAll() = lock.withLock {
        map.clear()
    }
}
