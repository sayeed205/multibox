package com.hitarashi.multibox.data.applemusic

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.service.player.TdlibAudioDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.TreeSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bounded Media3 LRU stream cache & next-track pre-buffer coordinator for streamed Telegram audio.
 * Stores up to [streamCacheLimitMbFlow] (default 1 GB) under `cacheDir/tg_stream_cache` using
 * stable `(chatId, messageId)` keys so cached audio survives TDLib session restarts.
 */
@OptIn(UnstableApi::class)
@Singleton
class TelegramStreamCacheManager internal constructor(
    private val context: Context,
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val prebufferDelayMs: Long = PREBUFFER_DELAY_MS
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        telegramGateway: TelegramMediaCatalogGateway,
        userPreferencesRepository: UserPreferencesRepository
    ) : this(
        context = context.applicationContext,
        telegramGateway = telegramGateway,
        userPreferencesRepository = userPreferencesRepository,
        ioDispatcher = Dispatchers.IO
    )

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val evictor = DynamicLruCacheEvictor(
        UserPreferencesRepository.DEFAULT_STREAM_CACHE_LIMIT_MB.toLong() * BYTES_PER_MIB
    )
    private val databaseProvider by lazy { StandaloneDatabaseProvider(context) }
    private val cacheDir: File by lazy { File(context.cacheDir, STREAM_CACHE_DIR_NAME) }
    private val cacheLock = Any()

    @Volatile
    private var cacheInstance: SimpleCache? = null

    private var prebufferJob: Job? = null
    @Volatile
    private var lastPrebufferedKey: String? = null

    private val _cachedBytes = MutableStateFlow(0L)
    val cachedBytes: StateFlow<Long> = _cachedBytes.asStateFlow()

    init {
        scope.launch {
            userPreferencesRepository.streamCacheLimitMbFlow.collect { limitMb ->
                val limitBytes = limitMb.toLong() * BYTES_PER_MIB
                evictor.maxBytesLimit = limitBytes
                cacheInstance?.let { cache ->
                    runCatching { evictor.trimToLimit(cache, limitBytes) }
                }
                refreshCacheStats()
            }
        }
    }

    fun getOrCreateCache(): SimpleCache {
        cacheInstance?.let { return it }
        return synchronized(cacheLock) {
            cacheInstance?.let { return it }
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            SimpleCache(cacheDir, evictor, databaseProvider).also { created ->
                cacheInstance = created
                _cachedBytes.value = runCatching { created.cacheSpace }.getOrDefault(0L)
            }
        }
    }

    fun createTelegramDataSourceFactory(): DataSource.Factory {
        val cache = getOrCreateCache()
        val upstreamFactory = DataSource.Factory { TdlibAudioDataSource(telegramGateway) }
        val writeSinkFactory = CacheDataSink.Factory()
            .setCache(cache)
            .setFragmentSize(CACHE_FRAGMENT_BYTES)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(writeSinkFactory)
            .setCacheKeyFactory { dataSpec -> canonicalStreamCacheKey(dataSpec.uri) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun prefetchNextMediaItem(nextMediaItem: MediaItem?) {
        val uri = nextMediaItem?.localConfiguration?.uri ?: return
        if (!uri.scheme.equals("tg", ignoreCase = true)) {
            cancelPrefetch()
            return
        }
        val cacheKey = canonicalStreamCacheKey(uri)
        if (lastPrebufferedKey == cacheKey && isTrackHeaderCached(cacheKey)) {
            return
        }
        prebufferJob?.cancel()
        prebufferJob = scope.launch {
            try {
                if (prebufferDelayMs > 0L) delay(prebufferDelayMs)
                if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@launch
                if (isTrackHeaderCached(cacheKey)) {
                    lastPrebufferedKey = cacheKey
                    return@launch
                }

                val trackRef = TelegramProfileMusicCoordinator.parseTelegramAudioUri(uri.toString())
                    ?: return@launch
                telegramGateway.resolvePlayableFileId(
                    fileId = trackRef.fileId,
                    chatId = trackRef.chatId,
                    messageId = trackRef.messageId
                ).onSuccess { resolvedId ->
                    telegramGateway.requestFileStream(resolvedId, offset = 0L)
                }

                val dataSource = createTelegramDataSourceFactory().createDataSource()
                try {
                    val dataSpec = DataSpec.Builder()
                        .setUri(uri)
                        .setPosition(0L)
                        .setLength(PREBUFFER_BYTES)
                        .setKey(cacheKey)
                        .build()
                    dataSource.open(dataSpec)
                    val buffer = ByteArray(PREBUFFER_CHUNK_BYTES)
                    var totalRead = 0L
                    while (totalRead < PREBUFFER_BYTES) {
                        val read = dataSource.read(buffer, 0, buffer.size)
                        if (read <= 0) break
                        totalRead += read
                    }
                    lastPrebufferedKey = cacheKey
                    Timber.tag(TAG).d("Pre-buffered %d bytes for next Telegram track %s", totalRead, cacheKey)
                } finally {
                    runCatching { dataSource.close() }
                    refreshCacheStats()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                Timber.tag(TAG).d(t, "Skipped pre-buffer for %s", cacheKey)
            }
        }
    }

    fun cancelPrefetch() {
        prebufferJob?.cancel()
        prebufferJob = null
    }

    fun refreshCacheStats() {
        val cache = cacheInstance
        _cachedBytes.value = if (cache != null) {
            runCatching { cache.cacheSpace }.getOrDefault(0L)
        } else {
            runCatching {
                if (!cacheDir.exists()) 0L
                else cacheDir.walkTopDown().filter { it.isFile && !it.name.endsWith(".uid") }.sumOf { it.length() }
            }.getOrDefault(0L)
        }
    }

    suspend fun clearStreamCache() = withContext(ioDispatcher) {
        cancelPrefetch()
        lastPrebufferedKey = null
        val cache = cacheInstance
        if (cache != null) {
            cache.keys.toList().forEach { key ->
                runCatching { cache.removeResource(key) }
            }
        } else if (cacheDir.exists()) {
            cacheDir.listFiles()?.forEach { file ->
                if (!file.name.endsWith(".db") && !file.name.endsWith(".uid")) {
                    file.deleteRecursively()
                }
            }
        }
        refreshCacheStats()
    }

    private fun isTrackHeaderCached(cacheKey: String): Boolean {
        val cache = cacheInstance ?: return false
        return runCatching {
            cache.getCachedBytes(cacheKey, 0L, PREBUFFER_BYTES) >= MIN_PREBUFFERED_HIT_BYTES
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "TgStreamCache"
        private const val STREAM_CACHE_DIR_NAME = "tg_stream_cache"
        private const val BYTES_PER_MIB = 1024L * 1024L
        private const val CACHE_FRAGMENT_BYTES = 2L * 1024L * 1024L
        private const val PREBUFFER_BYTES = 3L * 1024L * 1024L
        private const val MIN_PREBUFFERED_HIT_BYTES = 512L * 1024L
        private const val PREBUFFER_CHUNK_BYTES = 64 * 1024
        private const val PREBUFFER_DELAY_MS = 600L

        internal fun canonicalStreamCacheKey(uri: Uri): String {
            if (!uri.scheme.equals("tg", ignoreCase = true)) {
                return uri.toString()
            }
            val segments = uri.pathSegments
            val chatId = segments.getOrNull(0)
            val messageId = segments.getOrNull(2)
            return if (!chatId.isNullOrBlank() && !messageId.isNullOrBlank()) {
                "tg:$chatId:$messageId"
            } else {
                uri.buildUpon().clearQuery().build().toString()
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal class DynamicLruCacheEvictor(
    @Volatile var maxBytesLimit: Long
) : CacheEvictor {
    private val leastRecentlyUsed = TreeSet<CacheSpan> { first, second ->
        val delta = first.lastTouchTimestamp - second.lastTouchTimestamp
        if (delta == 0L) {
            first.compareTo(second)
        } else {
            if (first.lastTouchTimestamp < second.lastTouchTimestamp) -1 else 1
        }
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        // Spans are registered via onSpanAdded during initialization.
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length, maxBytesLimit)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        synchronized(this) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
        }
        evictCache(cache, 0L, maxBytesLimit)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(this) {
            if (leastRecentlyUsed.remove(span)) {
                currentSize = (currentSize - span.length).coerceAtLeast(0L)
            }
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun trimToLimit(cache: Cache, limitBytes: Long) {
        evictCache(cache, 0L, limitBytes)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long, targetMaxBytes: Long) {
        while (true) {
            val victim = synchronized(this) {
                if (currentSize + requiredSpace <= targetMaxBytes || leastRecentlyUsed.isEmpty()) {
                    null
                } else {
                    leastRecentlyUsed.first()
                }
            } ?: break
            cache.removeSpan(victim)
        }
    }
}
