package com.hitarashi.multibox.data.applemusic

import android.net.Uri
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.io.File

class TelegramStreamCacheManagerTest {

    @Test
    fun `canonicalStreamCacheKey ignores volatile fileId query and pins chat and message`() {
        val uriA = mockk<Uri> {
            every { scheme } returns "tg"
            every { pathSegments } returns listOf("-100123", "msg", "99")
            every { this@mockk.toString() } returns "tg://msg/-100123/msg/99?fileId=11"
        }
        val uriB = mockk<Uri> {
            every { scheme } returns "tg"
            every { pathSegments } returns listOf("-100123", "msg", "99")
            every { this@mockk.toString() } returns "tg://msg/-100123/msg/99?fileId=777"
        }
        val contentUri = mockk<Uri> {
            every { scheme } returns "content"
            every { this@mockk.toString() } returns "content://media/external/audio/media/55"
        }

        val keyA = TelegramStreamCacheManager.canonicalStreamCacheKey(uriA)
        val keyB = TelegramStreamCacheManager.canonicalStreamCacheKey(uriB)

        assertThat(keyA).isEqualTo("tg:-100123:99")
        assertThat(keyB).isEqualTo(keyA)
        assertThat(TelegramStreamCacheManager.canonicalStreamCacheKey(contentUri))
            .isEqualTo("content://media/external/audio/media/55")
    }

    @Test
    fun `dynamic LRU evictor evicts oldest spans first and honors runtime limit shrinks`() {
        val evictor = DynamicLruCacheEvictor(maxBytesLimit = 1_000L)
        val cache = mockk<Cache>(relaxed = true)
        val removed = mutableListOf<CacheSpan>()
        every { cache.removeSpan(any()) } answers {
            val span = firstArg<CacheSpan>()
            removed += span
            evictor.onSpanRemoved(cache, span)
        }

        val oldest = CacheSpan("tg:1:1", 0L, 400L, 100L, File("/tmp/a"))
        val middle = CacheSpan("tg:1:2", 0L, 400L, 200L, File("/tmp/b"))
        val newest = CacheSpan("tg:1:3", 0L, 400L, 300L, File("/tmp/c"))

        evictor.onSpanAdded(cache, oldest)
        evictor.onSpanAdded(cache, middle)
        assertThat(removed).isEmpty()

        // Exceeds 1,000 byte limit (400 + 400 + 400 = 1,200) -> oldest (timestamp 100) evicted.
        evictor.onSpanAdded(cache, newest)
        assertThat(removed).containsExactly(oldest)

        // Dynamic limit shrink to 400 bytes -> middle (timestamp 200) evicted next, keeping newest.
        evictor.maxBytesLimit = 400L
        evictor.trimToLimit(cache, 400L)

        assertThat(removed).containsExactly(oldest, middle).inOrder()
        verify(exactly = 2) { cache.removeSpan(any()) }
    }
}
