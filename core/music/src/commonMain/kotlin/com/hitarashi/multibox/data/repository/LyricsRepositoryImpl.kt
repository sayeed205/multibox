package com.hitarashi.multibox.data.repository

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.lyrics.BetterLyricsRemoteProvider
import com.hitarashi.multibox.core.lyrics.BinimumRemoteProvider
import com.hitarashi.multibox.core.lyrics.EvaluatedLyricsCandidate
import com.hitarashi.multibox.core.lyrics.KuGouRemoteProvider
import com.hitarashi.multibox.core.lyrics.LrcRedRemoteProvider
import com.hitarashi.multibox.core.lyrics.LyricsProviderId
import com.hitarashi.multibox.core.lyrics.LyricsRaceOutcome
import com.hitarashi.multibox.core.lyrics.LyricsTimingTier
import com.hitarashi.multibox.core.lyrics.LyricsTrackQuery
import com.hitarashi.multibox.core.lyrics.ProviderStreamEvent
import com.hitarashi.multibox.core.lyrics.RemoteLyricsCandidate
import com.hitarashi.multibox.core.lyrics.RemoteLyricsProvider
import com.hitarashi.multibox.core.lyrics.RemoteLyricsRaceEngine
import com.hitarashi.multibox.core.lyrics.UnisonRemoteProvider
import com.hitarashi.multibox.core.lyrics.YouLyPlusRemoteProvider
import com.hitarashi.multibox.lyrics.GoogleLyricsTranslator
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.LyricsDao
import com.hitarashi.multibox.data.database.LyricsEntity
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SyncedLine
import com.hitarashi.multibox.data.network.lyrics.LrcLibApiService
import com.hitarashi.multibox.data.network.lyrics.LrcLibHttpException
import com.hitarashi.multibox.data.network.lyrics.LrcLibResponse
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.BoundedLruCache
import com.hitarashi.multibox.utils.LyricsUtils
import com.hitarashi.multibox.utils.MultiLangRomanizer
import com.hitarashi.multibox.utils.NetworkRetryUtils
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.isPlatformRetryableIoException
import com.hitarashi.multibox.utils.normalizeUnicodeNfd
import com.hitarashi.multibox.utils.platformIoDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.math.abs
import kotlin.time.Clock

private fun Lyrics.isValid(): Boolean = !synced.isNullOrEmpty() || !plain.isNullOrEmpty()

private const val REPLACEMENT_CHARACTER = '\uFFFD'

internal fun Lyrics.containsReplacementCharacter(): Boolean =
    plain.orEmpty().any { REPLACEMENT_CHARACTER in it } ||
        synced.orEmpty().any { it.containsReplacementCharacter() }

private fun SyncedLine.containsReplacementCharacter(): Boolean =
    REPLACEMENT_CHARACTER in line ||
        translation.orEmpty().contains(REPLACEMENT_CHARACTER) ||
        words.orEmpty().any { REPLACEMENT_CHARACTER in it.word } ||
        background?.let { backing ->
            REPLACEMENT_CHARACTER in backing.text ||
                backing.words.orEmpty().any { REPLACEMENT_CHARACTER in it.word }
        } == true

@Serializable
private data class LyricsData(
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val wordByWordLyrics: String? = null
) {
    fun hasLyrics(): Boolean =
        !plainLyrics.isNullOrBlank() ||
            !syncedLyrics.isNullOrBlank() ||
            !wordByWordLyrics.isNullOrBlank()
}

@Serializable
private data class CachedLyricsTranslation(
    val languageCode: String,
    val lines: List<String>,
    val updatedAtMs: Long = 0L
)

private data class RemoteSearchStrategy(
    val name: String,
    val request: suspend () -> Array<LrcLibResponse>?
)

private data class RemoteSearchBatch(
    val strategyName: String,
    val responses: List<LrcLibResponse>,
    val failed: Boolean = false
)

private enum class RemoteLyricsMatchMode {
    AUTOMATIC,
    CANDIDATE
}

private data class RemoteLyricsMatch(
    val response: LrcLibResponse,
    val score: Int
)

class LyricsRepositoryImpl(
    private val lyricsStorageRootDir: String = defaultLyricsStorageRootDir(),
    private val lrcLibApiService: LrcLibApiService,
    private val lyricsDao: LyricsDao,
    private val appleCatalogDao: AppleCatalogDao? = null,
    private val httpClient: HttpClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher = platformIoDispatcher,
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val remoteDisabledMessage: String = DEFAULT_REMOTE_DISABLED_MESSAGE,
    private val networkErrorMessage: String = DEFAULT_NETWORK_ERROR_MESSAGE,
    customRemoteProviders: List<RemoteLyricsProvider>? = null,
    customRaceEngine: RemoteLyricsRaceEngine? = null
) : LyricsRepository {

    private val log = Logger.withTag(TAG)
    private val lyricsCache = BoundedLruCache<String, Lyrics>(MAX_LYRICS_CACHE_SIZE)
    private val inFlightLock = PlatformLock()
    private val inFlightFetches = HashMap<String, CompletableDeferred<Pair<Lyrics, String>?>>()
    private val rateLimitLock = PlatformLock()
    private val lastApiCalls = HashMap<String, Long>()
    private val apiCallCounts = HashMap<String, RateLimitWindow>()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
    private val lyricsHttpClient get() = httpClient
    private val lyricsTranslator by lazy { GoogleLyricsTranslator(lyricsHttpClient) }

    private val raceEngine = customRaceEngine ?: RemoteLyricsRaceEngine(ioDispatcher = ioDispatcher)
    private val lrcLibProvider = LrcLibRemoteProviderAdapter()
    private val allProvidersById: Map<LyricsProviderId, RemoteLyricsProvider> =
        if (customRemoteProviders != null) {
            customRemoteProviders.associateBy { it.id }
        } else {
            listOf(
                BetterLyricsRemoteProvider(lyricsHttpClient, LyricsProviderId.BETTER_LYRICS),
                YouLyPlusRemoteProvider(lyricsHttpClient),
                BinimumRemoteProvider(lyricsHttpClient),
                LrcRedRemoteProvider(lyricsHttpClient),
                lrcLibProvider,
                KuGouRemoteProvider(lyricsHttpClient),
                UnisonRemoteProvider(lyricsHttpClient),
                BetterLyricsRemoteProvider(lyricsHttpClient, LyricsProviderId.BETTER_LYRICS_PORTATO)
            ).associateBy { it.id }
        }

    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? = getLyricsWithUpdates(
        song = song,
        forceRefresh = forceRefresh,
        onIntermediateLyrics = {}
    )

    override suspend fun getLyricsWithUpdates(
        song: Song,
        forceRefresh: Boolean,
        onIntermediateLyrics: suspend (Lyrics) -> Unit
    ): Lyrics? = withContext(ioDispatcher) {
        val cacheKey = generateCacheKey(song.id)

        if (!forceRefresh) {
            lyricsCache.get(cacheKey)?.let { cached ->
                return@withContext applyCachedTranslationIfAvailable(song.id, cached)
            }
            loadStoredLyrics(song, cacheKey, includeMemoryCache = false)?.let { (storedLyrics, _) ->
                lyricsCache.put(cacheKey, storedLyrics)
                return@withContext applyCachedTranslationIfAvailable(song.id, storedLyrics)
            }
        }

        if (!userPreferencesRepository.externalLyricsEnabledFlow.first() ||
            userPreferencesRepository.offlineModeEnabledFlow.first()
        ) {
            return@withContext null
        }

        fetchOnlineAndCache(
            song = song,
            forceRefresh = forceRefresh,
            onIntermediateLyrics = { intermediate ->
                onIntermediateLyrics(applyCachedTranslationIfAvailable(song.id, intermediate))
            }
        )?.first?.let { baseLyrics ->
            applyCachedTranslationIfAvailable(song.id, baseLyrics)
        }
    }

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? = withContext(ioDispatcher) {
        val cacheKey = generateCacheKey(song.id)
        loadStoredLyrics(song, cacheKey, includeMemoryCache = true)?.let { stored ->
            lyricsCache.put(cacheKey, stored.first)
            val overlaid = applyCachedTranslationIfAvailable(song.id, stored.first)
            overlaid to stored.second
        }
    }

    override suspend fun fetchFromRemote(song: Song): Result<Pair<Lyrics, String>> = withContext(ioDispatcher) {
        val cacheKey = generateCacheKey(song.id)
        loadStoredLyrics(song, cacheKey, includeMemoryCache = true)?.let { stored ->
            lyricsCache.put(cacheKey, stored.first)
            return@withContext Result.success(stored)
        }

        if (!userPreferencesRepository.externalLyricsEnabledFlow.first()) {
            return@withContext Result.failure(LyricsException(remoteDisabledMessage))
        }

        val resolved = fetchOnlineAndCache(song = song, forceRefresh = true)
        if (resolved != null) {
            Result.success(resolved)
        } else {
            Result.failure(NoLyricsFoundException("${song.title} ${song.displayArtist}".trim()))
        }
    }

    override suspend fun searchRemote(song: Song): Result<Pair<String, List<LyricsSearchResult>>> =
        withContext(ioDispatcher) {
            if (!userPreferencesRepository.externalLyricsEnabledFlow.first()) {
                return@withContext Result.failure(LyricsException(remoteDisabledMessage))
            }
            val query = resolveEnrichedQuery(song)
            val label = "${query.title} ${query.artist}".trim()
            searchAllProvidersBatch(label, query)
        }

    override suspend fun searchRemoteByQuery(
        title: String,
        artist: String?
    ): Result<Pair<String, List<LyricsSearchResult>>> = withContext(ioDispatcher) {
        if (!userPreferencesRepository.externalLyricsEnabledFlow.first()) {
            return@withContext Result.failure(LyricsException(remoteDisabledMessage))
        }
        val cleanTitle = title.trim()
        val cleanArtist = artist?.trim().orEmpty()
        val query = LyricsTrackQuery(title = cleanTitle, artist = cleanArtist)
        val label = listOfNotNull(cleanTitle.takeIf { it.isNotBlank() }, cleanArtist.takeIf { it.isNotBlank() })
            .joinToString(" ")
        searchAllProvidersBatch(label, query)
    }

    override fun streamRemoteSearch(
        song: Song?,
        titleOverride: String?,
        artistOverride: String?
    ): Flow<LyricsSearchStreamEvent> = flow {
        if (!userPreferencesRepository.externalLyricsEnabledFlow.first()) {
            throw LyricsException(remoteDisabledMessage)
        }

        val query = if (!titleOverride.isNullOrBlank()) {
            val songDurationSec = song?.duration?.div(1000L)?.toInt()?.takeIf { it > 0 } ?: -1
            LyricsTrackQuery(
                title = titleOverride.trim(),
                artist = artistOverride?.trim().orEmpty(),
                album = song?.album?.takeIf { it.isNotBlank() },
                durationSeconds = songDurationSec
            )
        } else if (song != null) {
            resolveEnrichedQuery(song)
        } else {
            return@flow
        }

        val providers = orderedEnabledProviders()
        emitAll(
            raceEngine.streamSearch(
                query = query,
                providers = providers,
                limitPerProvider = 4,
                classify = { candidate, index -> evaluateCandidate(candidate, index) }
            ).mapNotNull { event ->
                when (event) {
                    is ProviderStreamEvent.Started ->
                        LyricsSearchStreamEvent.ProviderStarted(event.providerId.storageKey)
                    is ProviderStreamEvent.Match -> {
                        val parsed = parseCandidateLyrics(event.candidate) ?: return@mapNotNull null
                        LyricsSearchStreamEvent.CandidateFound(
                            toSearchResult(event.candidate, parsed, event.tier)
                        )
                    }
                    is ProviderStreamEvent.Completed ->
                        LyricsSearchStreamEvent.ProviderCompleted(event.providerId.storageKey, event.failed)
                }
            }
        )
    }.flowOn(ioDispatcher)

    override suspend fun savePickedLyrics(song: Song, result: LyricsSearchResult) = withContext(ioDispatcher) {
        val cacheKey = generateCacheKey(song.id)
        val annotatedLyrics = result.lyrics.copy(
            areFromRemote = true,
            providerName = result.providerName,
            providerUrl = result.providerUrl,
            author = result.author,
            authorUrl = result.authorUrl,
            timingTier = result.timingTier
        )
        deleteTranslationCachesForSong(song.id)
        lyricsCache.put(cacheKey, annotatedLyrics)
        song.id.toLongOrNull()?.let { songId ->
            lyricsDao.insert(
                LyricsEntity(
                    songId = songId,
                    content = result.rawLyrics,
                    isSynced = !annotatedLyrics.synced.isNullOrEmpty(),
                    source = "user:${result.providerId}",
                    providerUrl = result.providerUrl,
                    author = result.author,
                    authorUrl = result.authorUrl,
                    timingTier = result.timingTier,
                    missLookupKey = null,
                    missExpiresAt = null
                )
            )
        }
        saveLocalLyricsJson(song, annotatedLyrics)
    }

    override suspend fun updateLyrics(songId: Long, lyricsContent: String): Unit = withContext(ioDispatcher) {
        val parsedLyrics = LyricsUtils.parseLyrics(lyricsContent)
        if (!parsedLyrics.isValid()) return@withContext

        deleteTranslationCachesForSong(songId.toString())
        val tier = timingTierOf(parsedLyrics)
        val storedLyrics = parsedLyrics.copy(
            areFromRemote = false,
            providerName = "Imported",
            timingTier = tier.tierValue
        )
        lyricsDao.insert(
            LyricsEntity(
                songId = songId,
                content = lyricsContent,
                isSynced = !storedLyrics.synced.isNullOrEmpty(),
                source = "manual",
                timingTier = tier.tierValue,
                missLookupKey = null,
                missExpiresAt = null
            )
        )
        lyricsCache.put(generateCacheKey(songId.toString()), storedLyrics)
    }

    override suspend fun translateLyrics(
        song: Song,
        lyrics: Lyrics,
        targetLanguageCode: String
    ): Result<Lyrics> = withContext(ioDispatcher) {
        runCatching {
            val normalizedLang = normalizeTranslationLanguageCode(targetLanguageCode)
            val cacheKey = generateCacheKey(song.id)
            val baseLyrics = lyricsCache.get(cacheKey)
                ?: loadStoredLyrics(song, cacheKey, includeMemoryCache = false)?.first?.also {
                    lyricsCache.put(cacheKey, it)
                }
                ?: lyrics

            val sourceLines = extractTranslationSourceLines(baseLyrics)
            if (sourceLines.isEmpty()) {
                throw IllegalStateException("No lyrics available to translate")
            }

            val cached = readTranslationCache(song.id, normalizedLang)
                ?.takeIf { it.lines.size == sourceLines.size }
            val translatedLines = if (cached != null) {
                cached.lines
            } else {
                lyricsTranslator.translateLines(sourceLines, normalizedLang).getOrThrow().also { lines ->
                    writeTranslationCache(
                        songId = song.id,
                        languageCode = normalizedLang,
                        translatedLines = lines
                    )
                }
            }
            writeActiveTranslationLanguage(song.id, normalizedLang)
            applyTranslationLines(baseLyrics, translatedLines)
        }
    }

    override suspend fun resetLyrics(songId: Long): Unit = withContext(ioDispatcher) {
        lyricsCache.remove(generateCacheKey(songId.toString()))
        deleteTranslationCachesForSong(songId.toString())
        runCatching { lyricsDao.deleteLyrics(songId) }
        runCatching {
            val fs = FileSystem.SYSTEM
            val file = lyricsDirPath().resolve("$songId.json")
            if (fs.exists(file)) fs.delete(file)
        }
    }

    override suspend fun resetAllLyrics(): Unit = withContext(ioDispatcher) {
        lyricsCache.evictAll()
        lyricsDao.deleteAll()
        runCatching {
            val fs = FileSystem.SYSTEM
            val dir = lyricsDirPath()
            if (fs.exists(dir)) {
                fs.deleteRecursively(dir)
            }
        }
    }

    override fun clearCache() {
        lyricsCache.evictAll()
    }

    private suspend fun fetchOnlineAndCache(
        song: Song,
        forceRefresh: Boolean,
        onIntermediateLyrics: suspend (Lyrics) -> Unit = {}
    ): Pair<Lyrics, String>? {
        val query = resolveEnrichedQuery(song)
        val providers = orderedEnabledProviders()
        val preferWordSynced = userPreferencesRepository.lyricsPreferWordSyncedFlow.first()
        val lookupSignature = buildLookupSignature(query, providers, preferWordSynced)

        val songIdLong = song.id.toLongOrNull()
        if (!forceRefresh && songIdLong != null) {
            val existingRow = lyricsDao.getLyrics(songIdLong)
            if (existingRow?.source == LyricsEntity.SOURCE_NOT_FOUND &&
                existingRow.missLookupKey == lookupSignature &&
                (existingRow.missExpiresAt ?: 0L) > nowMs()
            ) {
                log.d { "Negative miss cache hit for ${song.title}; skipping remote race" }
                return null
            }
        }

        if (!forceRefresh) {
            while (true) {
                currentCoroutineContext().ensureActive()
                val mine = CompletableDeferred<Pair<Lyrics, String>?>()
                val shared = inFlightLock.withLock {
                    inFlightFetches[song.id] ?: mine.also { inFlightFetches[song.id] = it }
                }
                if (shared !== mine) {
                    try {
                        return shared.await()
                    } catch (_: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        continue
                    }
                }
                return try {
                    runRaceAndPersist(song, query, providers, preferWordSynced, lookupSignature, onIntermediateLyrics)
                        .also { mine.complete(it) }
                } catch (e: Throwable) {
                    mine.completeExceptionally(e)
                    throw e
                } finally {
                    inFlightLock.withLock {
                        if (inFlightFetches[song.id] === mine) {
                            inFlightFetches.remove(song.id)
                        }
                    }
                }
            }
        } else {
            return runRaceAndPersist(song, query, providers, preferWordSynced, lookupSignature, onIntermediateLyrics)
        }
    }

    private suspend fun runRaceAndPersist(
        song: Song,
        query: LyricsTrackQuery,
        providers: List<RemoteLyricsProvider>,
        preferWordSynced: Boolean,
        lookupSignature: String,
        onIntermediateLyrics: suspend (Lyrics) -> Unit
    ): Pair<Lyrics, String>? {
        var latestEmittedRaw: String? = null
        val outcome = raceEngine.raceBest(
            query = query,
            providers = providers,
            preferWordSynced = preferWordSynced,
            classify = { candidate -> evaluateCandidate(candidate, 0) },
            onIntermediateBest = { evaluated ->
                val parsed = parseCandidateLyrics(evaluated.candidate) ?: return@raceBest
                if (evaluated.candidate.rawLyrics != latestEmittedRaw) {
                    latestEmittedRaw = evaluated.candidate.rawLyrics
                    lyricsCache.put(generateCacheKey(song.id), parsed)
                    onIntermediateLyrics(parsed)
                }
            }
        )

        return when (outcome) {
            is LyricsRaceOutcome.Found -> {
                val winner = outcome.best.candidate
                val parsed = parseCandidateLyrics(winner) ?: return null
                lyricsCache.put(generateCacheKey(song.id), parsed)
                song.id.toLongOrNull()?.let { songId ->
                    runCatching {
                        lyricsDao.insert(
                            LyricsEntity(
                                songId = songId,
                                content = winner.rawLyrics,
                                isSynced = !parsed.synced.isNullOrEmpty(),
                                source = winner.providerId.storageKey,
                                providerUrl = winner.providerUrl,
                                author = winner.author,
                                authorUrl = winner.authorUrl,
                                timingTier = outcome.best.tier.tierValue,
                                missLookupKey = null,
                                missExpiresAt = null
                            )
                        )
                    }.onFailure {
                        log.w(it) { "Failed saving cached lyrics to Room for ${song.id}" }
                    }
                }
                saveLocalLyricsJson(song, parsed)
                parsed to winner.rawLyrics
            }
            LyricsRaceOutcome.NotFound -> {
                song.id.toLongOrNull()?.let { songId ->
                    val existing = runCatching { lyricsDao.getLyrics(songId) }.getOrNull()
                    if (existing?.source?.startsWith("user:") != true && existing?.source != "manual") {
                        runCatching {
                            lyricsDao.insert(
                                LyricsEntity(
                                    songId = songId,
                                    content = "",
                                    isSynced = false,
                                    source = LyricsEntity.SOURCE_NOT_FOUND,
                                    timingTier = LyricsEntity.TIER_NONE,
                                    missLookupKey = lookupSignature,
                                    missExpiresAt = nowMs() + NEGATIVE_MISS_TTL_MS
                                )
                            )
                        }
                    }
                }
                null
            }
            LyricsRaceOutcome.Unavailable -> null
        }
    }

    private suspend fun searchAllProvidersBatch(
        queryLabel: String,
        query: LyricsTrackQuery
    ): Result<Pair<String, List<LyricsSearchResult>>> {
        val providers = orderedEnabledProviders()
        val collected = mutableListOf<LyricsSearchResult>()
        val seenKeys = mutableSetOf<String>()
        var anyFailed = false

        raceEngine.streamSearch(
            query = query,
            providers = providers,
            limitPerProvider = 4,
            classify = { candidate, index -> evaluateCandidate(candidate, index) }
        ).collect { event ->
            when (event) {
                is ProviderStreamEvent.Started -> Unit
                is ProviderStreamEvent.Match -> {
                    val parsed = parseCandidateLyrics(event.candidate) ?: return@collect
                    val item = toSearchResult(event.candidate, parsed, event.tier)
                    if (seenKeys.add(item.uniqueKey)) {
                        collected += item
                    }
                }
                is ProviderStreamEvent.Completed -> {
                    if (event.failed) anyFailed = true
                }
            }
        }

        if (collected.isEmpty()) {
            return if (anyFailed) {
                Result.failure(LyricsException(networkErrorMessage))
            } else {
                Result.failure(NoLyricsFoundException(queryLabel))
            }
        }

        val sorted = collected.sortedWith(
            compareByDescending<LyricsSearchResult> { it.timingTier }
                .thenBy { providers.indexOfFirst { p -> p.id.storageKey == it.providerId }.let { idx -> if (idx < 0) Int.MAX_VALUE else idx } }
        )
        return Result.success(queryLabel to sorted)
    }

    private suspend fun orderedEnabledProviders(): List<RemoteLyricsProvider> {
        val order = userPreferencesRepository.lyricsProviderOrderFlow.first()
        val enabled = userPreferencesRepository.lyricsEnabledProvidersFlow.first()
        return order.filter { it in enabled }.mapNotNull { allProvidersById[it] }
    }

    private suspend fun resolveEnrichedQuery(song: Song): LyricsTrackQuery {
        val fallbackDurationSec = (song.duration / 1000L).toInt().takeIf { it > 0 } ?: -1
        val tgRef = parseTelegramUri(song.contentUriString)
        val catalogDao = appleCatalogDao
        val appleTrack = if (tgRef != null && catalogDao != null) {
            runCatching {
                catalogDao.findTrackByTelegramMessage(tgRef.first, tgRef.second)
            }.getOrNull()
        } else {
            null
        }

        return if (appleTrack != null) {
            LyricsTrackQuery(
                title = appleTrack.title.ifBlank { song.title },
                artist = appleTrack.artistName.ifBlank { song.displayArtist },
                album = appleTrack.albumName.takeIf { it.isNotBlank() } ?: song.album.takeIf { it.isNotBlank() },
                durationSeconds = (appleTrack.durationMs / 1000L).toInt().takeIf { it > 0 } ?: fallbackDurationSec,
                isrc = appleTrack.isrc?.trim()?.takeIf { it.isNotBlank() }
            )
        } else {
            LyricsTrackQuery(
                title = song.title.trim(),
                artist = song.displayArtist.trim().takeUnless { isUnknownArtist(it) }.orEmpty(),
                album = song.album.trim().takeIf { it.isNotBlank() },
                durationSeconds = fallbackDurationSec
            )
        }
    }

    private fun evaluateCandidate(
        candidate: RemoteLyricsCandidate,
        providerIndex: Int
    ): EvaluatedLyricsCandidate? {
        val parsed = parseCandidateLyrics(candidate) ?: return null
        val tier = timingTierOf(parsed)
        return EvaluatedLyricsCandidate(
            candidate = candidate,
            tier = tier,
            providerPriorityIndex = providerIndex
        )
    }

    private fun parseCandidateLyrics(candidate: RemoteLyricsCandidate): Lyrics? {
        val parsed = runCatching {
            LyricsUtils.parseLyrics(candidate.rawLyrics)
        }.getOrNull() ?: return null
        if (!parsed.isValid() || parsed.containsReplacementCharacter()) return null
        val tier = timingTierOf(parsed)
        return parsed.copy(
            areFromRemote = true,
            providerName = candidate.providerDisplayName,
            providerUrl = candidate.providerUrl,
            author = candidate.author,
            authorUrl = candidate.authorUrl,
            timingTier = tier.tierValue
        )
    }

    private fun toSearchResult(
        candidate: RemoteLyricsCandidate,
        parsed: Lyrics,
        tier: LyricsTimingTier
    ): LyricsSearchResult {
        val syntheticRecord = LrcLibResponse(
            id = (candidate.providerId.storageKey + candidate.rawLyrics).hashCode(),
            name = candidate.title?.takeIf { it.isNotBlank() } ?: candidate.providerDisplayName,
            artistName = candidate.artist.orEmpty(),
            albumName = candidate.album.orEmpty(),
            duration = (candidate.durationSeconds ?: 0).toDouble(),
            plainLyrics = parsed.plain?.joinToString("\n"),
            syncedLyrics = if (tier.tierValue >= LyricsTimingTier.LINE_SYNCED.tierValue) candidate.rawLyrics else null
        )
        val preview = buildPreview(parsed)
        return LyricsSearchResult(
            record = syntheticRecord,
            lyrics = parsed,
            rawLyrics = candidate.rawLyrics,
            providerId = candidate.providerId.storageKey,
            providerName = candidate.providerDisplayName,
            providerUrl = candidate.providerUrl,
            author = candidate.author,
            authorUrl = candidate.authorUrl,
            timingTier = tier.tierValue,
            preview = preview
        )
    }

    private fun buildPreview(lyrics: Lyrics): String? {
        val syncedPreview = lyrics.synced
            ?.asSequence()
            ?.map { it.line.trim() }
            ?.filter { it.isNotBlank() }
            ?.take(2)
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
        if (syncedPreview != null) return syncedPreview

        return lyrics.plain
            ?.asSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.take(2)
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
    }

    private fun timingTierOf(lyrics: Lyrics): LyricsTimingTier = when {
        lyrics.synced?.any { !it.words.isNullOrEmpty() } == true -> LyricsTimingTier.WORD_SYNCED
        !lyrics.synced.isNullOrEmpty() -> LyricsTimingTier.LINE_SYNCED
        !lyrics.plain.isNullOrEmpty() -> LyricsTimingTier.PLAIN
        else -> LyricsTimingTier.NONE
    }

    private suspend fun loadStoredLyrics(
        song: Song,
        cacheKey: String,
        includeMemoryCache: Boolean
    ): Pair<Lyrics, String>? = withContext(ioDispatcher) {
        if (includeMemoryCache) {
            lyricsCache.get(cacheKey)?.let { cached ->
                lyricsToRawContent(cached)?.let { raw ->
                    return@withContext cached to raw
                }
            }
        }

        // Strict online-only + persistent cache: read stored lyrics ONLY from Room or JSON cache,
        // never from legacy embedded song.lyrics tags or local .lrc files.
        song.id.toLongOrNull()
            ?.let { lyricsDao.getLyrics(it) }
            ?.takeIf { it.source != LyricsEntity.SOURCE_NOT_FOUND && it.content.isNotBlank() }
            ?.let { entity ->
                val parsed = parseStoredLyrics(entity.content, entity)
                if (parsed != null) {
                    return@withContext parsed to entity.content
                }
            }

        readLyricsJsonCache(song)
            ?.takeIf { it.hasLyrics() }
            ?.let { data ->
                val rawLyrics = data.wordByWordLyrics ?: data.syncedLyrics ?: data.plainLyrics
                if (!rawLyrics.isNullOrBlank()) {
                    val parsed = parseStoredLyrics(rawLyrics, entity = null)
                    if (parsed != null) {
                        return@withContext parsed to rawLyrics
                    }
                }
            }

        null
    }

    private fun parseStoredLyrics(rawLyrics: String, entity: LyricsEntity?): Lyrics? {
        if (rawLyrics.startsWith(PLAIN_LYRICS_JSON_PREFIX)) {
            val jsonBody = rawLyrics.removePrefix(PLAIN_LYRICS_JSON_PREFIX)
            val decoded = runCatching { json.decodeFromString<Lyrics>(jsonBody) }.getOrNull()
                ?.takeIf { it.isValid() }
            if (decoded != null) return decoded
        }
        val parsed = LyricsUtils.parseLyrics(rawLyrics).takeIf { it.isValid() } ?: return null
        val source = entity?.source
        val cleanSourceKey = source?.removePrefix("user:")
        val provider = LyricsProviderId.fromStorageKey(cleanSourceKey)
        val tier = timingTierOf(parsed)
        return parsed.copy(
            areFromRemote = source != "manual",
            providerName = provider?.displayName ?: entity?.author ?: cleanSourceKey?.takeIf { it.isNotBlank() },
            providerUrl = entity?.providerUrl ?: provider?.websiteUrl,
            author = entity?.author,
            authorUrl = entity?.authorUrl,
            timingTier = entity?.timingTier?.takeIf { it > 0 } ?: tier.tierValue
        )
    }

    private fun lyricsToRawContent(lyrics: Lyrics): String? {
        val syncedLyrics = lyrics.synced
        if (!syncedLyrics.isNullOrEmpty()) {
            return LyricsUtils.toEnhancedLrc(
                syncedLyrics,
                includeWordTimings = syncedLyrics.any { !it.words.isNullOrEmpty() }
            )
        }
        return lyrics.plain?.takeIf { it.isNotEmpty() }?.joinToString("\n")?.takeIf { it.isNotBlank() }
    }

    private fun lyricsDirPath(): Path = lyricsStorageRootDir.toPath()

    private fun saveLocalLyricsJson(song: Song, lyrics: Lyrics) {
        try {
            val fs = FileSystem.SYSTEM
            val lyricsDir = lyricsDirPath()
            fs.createDirectories(lyricsDir)
            val wordByWord = lyrics.synced
                ?.takeIf { lines -> lines.any { !it.words.isNullOrEmpty() } }
                ?.let { LyricsUtils.toEnhancedLrc(it) }
            val lyricsData = LyricsData(
                plainLyrics = lyrics.plain?.joinToString("\n"),
                syncedLyrics = lyrics.synced?.let { LyricsUtils.toEnhancedLrc(it, includeWordTimings = false) },
                wordByWordLyrics = wordByWord
            )
            fs.write(lyricsDir.resolve("${song.id}.json")) {
                writeUtf8(json.encodeToString(lyricsData))
            }
        } catch (e: Exception) {
            log.w(e) { "Error saving lyrics JSON cache" }
        }
    }

    private fun readLyricsJsonCache(song: Song): LyricsData? {
        return try {
            val fs = FileSystem.SYSTEM
            val file = lyricsDirPath().resolve("${song.id}.json")
            if (!fs.exists(file)) return null
            val raw = fs.read(file) { readUtf8() }
            json.decodeFromString<LyricsData>(raw)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun applyCachedTranslationIfAvailable(songId: String, lyrics: Lyrics): Lyrics {
        val preferredLang = normalizeTranslationLanguageCode(
            userPreferencesRepository.lyricsTranslationTargetLanguageFlow.first()
        )
        val expectedCount = extractTranslationSourceLines(lyrics).size
        if (expectedCount == 0) return lyrics

        val preferredCache = readTranslationCache(songId, preferredLang)
            ?.takeIf { it.lines.size == expectedCount }
        val resolvedCache = if (preferredCache != null) {
            preferredCache
        } else {
            val autoTranslateEnabled = userPreferencesRepository.autoTranslateLyricsEnabledFlow.first()
            if (autoTranslateEnabled) {
                null
            } else {
                val activeLang = readActiveTranslationLanguage(songId)
                activeLang?.let { readTranslationCache(songId, it) }
                    ?.takeIf { it.lines.size == expectedCount }
            }
        } ?: return lyrics

        return applyTranslationLines(lyrics, resolvedCache.lines)
    }

    private fun extractTranslationSourceLines(lyrics: Lyrics): List<String> {
        val synced = lyrics.synced
        if (!synced.isNullOrEmpty()) {
            return synced.map { line ->
                line.line.ifBlank { line.background?.text.orEmpty() }
                    .let(LyricsUtils::stripLrcTimestamps)
                    .trim()
            }
        }
        return lyrics.plain.orEmpty().map { raw ->
            LyricsUtils.stripLrcTimestamps(raw.substringBefore('\n')).trim()
        }
    }

    private fun applyTranslationLines(lyrics: Lyrics, translatedLines: List<String>): Lyrics {
        val synced = lyrics.synced
        if (!synced.isNullOrEmpty()) {
            val updatedSynced = synced.mapIndexed { index, line ->
                val translated = translatedLines.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
                line.copy(translation = translated ?: line.translation)
            }
            val updatedPlain = updatedSynced.map { line ->
                buildString {
                    append(line.line.ifBlank { line.background?.text.orEmpty() })
                    if (!line.romanization.isNullOrBlank()) append('\n').append(line.romanization)
                    if (!line.translation.isNullOrBlank()) append('\n').append(line.translation)
                }
            }
            return lyrics.copy(synced = updatedSynced, plain = updatedPlain)
        }
        val plain = lyrics.plain.orEmpty()
        if (plain.isEmpty()) return lyrics
        val updatedPlain = plain.mapIndexed { index, raw ->
            val primary = LyricsUtils.stripLrcTimestamps(raw.substringBefore('\n')).trim()
            val translated = translatedLines.getOrNull(index)?.trim().orEmpty()
            if (translated.isBlank() || primary.isBlank()) {
                raw
            } else if (MultiLangRomanizer.isScriptThatNeedsRomanization(primary)) {
                val roman = MultiLangRomanizer.romanizeLine(primary).orEmpty()
                if (roman.isNotBlank()) "$primary\n$roman\n$translated" else "$primary\n\n$translated"
            } else {
                "$primary\n$translated"
            }
        }
        return lyrics.copy(plain = updatedPlain)
    }

    private fun normalizeTranslationLanguageCode(languageCode: String): String =
        LyricsTranslationLanguages.findByCode(languageCode)?.code
            ?: languageCode.trim().lowercase().ifBlank {
                LyricsTranslationLanguages.defaultTargetCode()
            }

    private fun sanitizeCacheToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun translationsDir(): Path = lyricsDirPath().resolve("translations")

    private fun translationCacheFile(songId: String, languageCode: String): Path =
        translationsDir().resolve(
            "${sanitizeCacheToken(songId)}__${sanitizeCacheToken(normalizeTranslationLanguageCode(languageCode))}.json"
        )

    private fun activeTranslationLangFile(songId: String): Path =
        translationsDir().resolve("${sanitizeCacheToken(songId)}.lang")

    private fun readTranslationCache(songId: String, languageCode: String): CachedLyricsTranslation? {
        return try {
            val fs = FileSystem.SYSTEM
            val file = translationCacheFile(songId, languageCode)
            if (!fs.exists(file)) return null
            val raw = fs.read(file) { readUtf8() }
            json.decodeFromString<CachedLyricsTranslation>(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun writeTranslationCache(songId: String, languageCode: String, translatedLines: List<String>) {
        try {
            val fs = FileSystem.SYSTEM
            fs.createDirectories(translationsDir())
            val payload = CachedLyricsTranslation(
                languageCode = normalizeTranslationLanguageCode(languageCode),
                lines = translatedLines,
                updatedAtMs = nowMs()
            )
            fs.write(translationCacheFile(songId, languageCode)) {
                writeUtf8(json.encodeToString(payload))
            }
        } catch (e: Exception) {
            log.w(e) { "Failed to write per-language translation cache for $songId" }
        }
    }

    private fun readActiveTranslationLanguage(songId: String): String? {
        return try {
            val fs = FileSystem.SYSTEM
            val file = activeTranslationLangFile(songId)
            if (!fs.exists(file)) return null
            fs.read(file) { readUtf8() }.trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeActiveTranslationLanguage(songId: String, languageCode: String) {
        try {
            val fs = FileSystem.SYSTEM
            fs.createDirectories(translationsDir())
            fs.write(activeTranslationLangFile(songId)) {
                writeUtf8(normalizeTranslationLanguageCode(languageCode))
            }
        } catch (_: Exception) {
        }
    }

    private fun deleteTranslationCachesForSong(songId: String) {
        runCatching {
            val fs = FileSystem.SYSTEM
            val dir = translationsDir()
            if (!fs.exists(dir)) return@runCatching
            val prefix = "${sanitizeCacheToken(songId)}__"
            val markerName = "${sanitizeCacheToken(songId)}.lang"
            fs.listOrNull(dir).orEmpty().forEach { path ->
                val name = path.name
                if (name.startsWith(prefix) || name == markerName) {
                    fs.delete(path)
                }
            }
        }
    }

    private fun generateCacheKey(songId: String): String = songId

    private fun parseTelegramUri(uri: String): Pair<Long, Long>? {
        val match = TG_URI_REGEX.find(uri) ?: return null
        val chatId = match.groupValues[1].toLongOrNull() ?: return null
        val messageId = match.groupValues[2].toLongOrNull() ?: return null
        return chatId to messageId
    }

    private fun buildLookupSignature(
        query: LyricsTrackQuery,
        providers: List<RemoteLyricsProvider>,
        preferWordSynced: Boolean
    ): String {
        val providerKeys = providers.joinToString(",") { it.id.storageKey }
        return "${query.title.lowercase()}|${query.artist.lowercase()}|${query.durationSeconds}|$preferWordSynced|$providerKeys"
    }

    private inner class LrcLibRemoteProviderAdapter : RemoteLyricsProvider {
        override val id: LyricsProviderId = LyricsProviderId.LRCLIB

        override suspend fun fetchCandidates(
            query: LyricsTrackQuery,
            limit: Int
        ): List<RemoteLyricsCandidate> {
            val delayNeeded = calculateApiDelay("lrclib", nowMs())
            if (delayNeeded > 0) delay(delayNeeded)
            updateLastApiCall("lrclib", nowMs())

            val cleanArtist = query.artist.trim().replace(BRACKETED_QUALIFIER_REGEX, "").trim()
            val cleanTitle = query.title.trim().replace(BRACKETED_QUALIFIER_REGEX, "").trim()
            if (cleanTitle.isBlank()) return emptyList()

            val simplifiedArtist = cleanArtist.split(" feat.", " ft.", " featuring", " & ", " , ").first().trim()
            val simplifiedTitle = cleanTitle.split(" feat.", " ft.", " featuring", " (").first().trim()
            val useSimplified = simplifiedArtist != cleanArtist || simplifiedTitle != cleanTitle

            val strategies = buildList {
                if (cleanArtist.isNotBlank()) {
                    add(RemoteSearchStrategy("track+artist") {
                        lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                    })
                    add(RemoteSearchStrategy("combined_query") {
                        lrcLibApiService.searchLyrics(query = "$cleanArtist $cleanTitle")
                    })
                } else {
                    add(RemoteSearchStrategy("track_only") {
                        lrcLibApiService.searchLyrics(trackName = cleanTitle)
                    })
                    add(RemoteSearchStrategy("query_only") {
                        lrcLibApiService.searchLyrics(query = cleanTitle)
                    })
                }
                if (useSimplified && simplifiedArtist.isNotBlank()) {
                    add(RemoteSearchStrategy("simplified_track+artist") {
                        lrcLibApiService.searchLyrics(trackName = simplifiedTitle, artistName = simplifiedArtist)
                    })
                }
                if (MultiLangRomanizer.isScriptThatNeedsRomanization(cleanTitle) && cleanArtist.isNotBlank()) {
                    val romanTitle = romanizeForMatch(cleanTitle)
                    if (romanTitle != cleanTitle) {
                        add(RemoteSearchStrategy("romanized_track") {
                            lrcLibApiService.searchLyrics(trackName = romanTitle, artistName = cleanArtist)
                        })
                    }
                }
                val smartTitle = cleanTitleSmart(cleanTitle)
                if (smartTitle != cleanTitle && smartTitle.isNotBlank()) {
                    add(RemoteSearchStrategy("smart_track_only") {
                        lrcLibApiService.searchLyrics(trackName = smartTitle)
                    })
                }
            }

            val strategyResult = runSearchStrategiesFast(strategies)
            var responses = strategyResult.responses
            if (responses.isEmpty() && strategyResult.allFailed) {
                throw IOException("LRCLIB search failed")
            }

            if (responses.isEmpty()) {
                val separators = charArrayOf('-', ',', '(', ')', ':', '\uFF0D', '\u00B7', '\u30FB')
                val index = cleanTitle.indexOfAny(separators)
                if (index != -1) {
                    val superClean = cleanTitle.substring(0, index).trim()
                    if (superClean.isNotEmpty()) {
                        val fallback = runCatching {
                            withNetworkRetry("lrclib_super_clean") {
                                lrcLibApiService.searchLyrics(trackName = superClean)
                            }
                        }.getOrNull()
                        if (!fallback.isNullOrEmpty()) {
                            responses = fallback.toList()
                        }
                    }
                }
            }

            if (responses.isEmpty() && query.durationSeconds > 0 && cleanArtist.isNotBlank()) {
                val exact = runCatching {
                    withNetworkRetry("lrclib_get_exact") {
                        lrcLibApiService.getLyrics(
                            trackName = cleanTitle,
                            artistName = cleanArtist,
                            albumName = query.album.orEmpty(),
                            duration = query.durationSeconds
                        )
                    }
                }.getOrNull()
                if (exact != null) responses = listOf(exact)
            }

            if (responses.isEmpty()) return emptyList()

            val mode = if (limit <= 1) RemoteLyricsMatchMode.AUTOMATIC else RemoteLyricsMatchMode.CANDIDATE
            val ranked = rankRemoteLyricsMatches(query, responses, mode)
            return ranked.take(limit.coerceAtLeast(1)).mapNotNull { match ->
                val resp = match.response
                val raw = resp.preferredLyricsContent() ?: return@mapNotNull null
                val tier = when {
                    !resp.lyricsfile.isNullOrBlank() -> LyricsTimingTier.WORD_SYNCED
                    resp.hasSyncedContent -> LyricsTimingTier.LINE_SYNCED
                    else -> LyricsTimingTier.PLAIN
                }
                RemoteLyricsCandidate(
                    providerId = LyricsProviderId.LRCLIB,
                    providerDisplayName = LyricsProviderId.LRCLIB.displayName,
                    rawLyrics = raw,
                    title = resp.name,
                    artist = resp.artistName,
                    album = resp.albumName,
                    durationSeconds = resp.duration.toInt().takeIf { it > 0 },
                    providerUrl = LyricsProviderId.LRCLIB.websiteUrl,
                    timingHint = tier,
                    matchScore = match.score
                )
            }
        }
    }

    private data class FastStrategyResult(
        val responses: List<LrcLibResponse>,
        val allFailed: Boolean
    )

    private suspend fun runSearchStrategiesFast(strategies: List<RemoteSearchStrategy>): FastStrategyResult =
        coroutineScope {
            if (strategies.isEmpty()) return@coroutineScope FastStrategyResult(emptyList(), false)
            val channel = Channel<RemoteSearchBatch>(capacity = strategies.size)
            val jobs = strategies.map { strategy ->
                launch {
                    var failed = false
                    val responses = runCatching {
                        withNetworkRetry("lrclib:${strategy.name}") { strategy.request() }
                    }.getOrElse {
                        failed = true
                        null
                    }?.toList().orEmpty()
                    channel.trySend(RemoteSearchBatch(strategy.name, responses, failed))
                }
            }
            var failedCount = 0
            repeat(strategies.size) {
                val batch = channel.receive()
                if (batch.failed) failedCount++
                if (batch.responses.isNotEmpty()) {
                    jobs.forEach { it.cancel() }
                    channel.close()
                    return@coroutineScope FastStrategyResult(batch.responses.distinctBy { it.id }, false)
                }
            }
            channel.close()
            FastStrategyResult(emptyList(), failedCount == strategies.size)
        }

    private suspend fun <T> withNetworkRetry(
        operationName: String,
        block: suspend () -> T
    ): T = NetworkRetryUtils.withNetworkRetry(
        operationName = operationName,
        maxAttempts = NETWORK_RETRY_ATTEMPTS,
        initialDelayMs = NETWORK_RETRY_INITIAL_DELAY_MS,
        shouldRetry = {
            it is IOException ||
                it.isPlatformRetryableIoException() ||
                (it is LrcLibHttpException && (it.statusCode == 429 || it.statusCode >= 500)) ||
                (it is ResponseException && (it.response.status.value == 429 || it.response.status.value >= 500))
        },
        onRetry = { attempt, attempts, throwable ->
            log.d { "Retrying $operationName ($attempt/$attempts): ${throwable.message}" }
        },
        block = block
    )

    private data class RateLimitWindow(val windowStartMillis: Long, val count: Int)

    private fun calculateApiDelay(apiName: String, currentTime: Long): Long = rateLimitLock.withLock {
        val lastCall = lastApiCalls[apiName] ?: 0L
        val minDelay = if (apiName.equals("lrclib", true)) LRCLIB_MIN_DELAY else 250L
        val sinceLast = currentTime - lastCall
        if (sinceLast < minDelay) return@withLock minDelay - sinceLast
        val window = apiCallCounts[apiName]
        val callsInWindow = if (window != null && (currentTime - window.windowStartMillis) < 60_000L) window.count else 0
        if (callsInWindow >= MAX_CALLS_PER_MINUTE) minDelay * 2 else 0L
    }

    private fun updateLastApiCall(apiName: String, timestamp: Long) = rateLimitLock.withLock {
        lastApiCalls[apiName] = timestamp
        val current = apiCallCounts[apiName]
        apiCallCounts[apiName] = if (current == null || (timestamp - current.windowStartMillis) >= 60_000L) {
            RateLimitWindow(timestamp, 1)
        } else {
            current.copy(count = current.count + 1)
        }
    }

    private fun rankRemoteLyricsMatches(
        query: LyricsTrackQuery,
        responses: List<LrcLibResponse>,
        mode: RemoteLyricsMatchMode
    ): List<RemoteLyricsMatch> {
        val songDurationSeconds = query.durationSeconds.toDouble()
        return responses
            .mapNotNull { response ->
                val score = remoteLyricsMatchScore(query, response, mode, songDurationSeconds)
                    ?: return@mapNotNull null
                RemoteLyricsMatch(response, score)
            }
            .sortedWith(
                compareByDescending<RemoteLyricsMatch> { it.score }
                    .thenByDescending { it.response.hasSyncedContent }
                    .thenBy {
                        if (songDurationSeconds > 0) abs(it.response.duration - songDurationSeconds) else 0.0
                    }
            )
    }

    private fun remoteLyricsMatchScore(
        query: LyricsTrackQuery,
        response: LrcLibResponse,
        mode: RemoteLyricsMatchMode,
        songDurationSeconds: Double
    ): Int? {
        if (response.plainLyrics.isNullOrBlank() && !response.hasSyncedContent) return null
        if (!variantDescriptorsCompatible(query.title, response.name)) return null

        val hasSynced = response.hasSyncedContent
        val durationScore = if (songDurationSeconds > 0.0 && response.duration > 0.0) {
            val tolerance = remoteDurationToleranceSeconds(songDurationSeconds, hasSynced, mode)
            val diff = abs(response.duration - songDurationSeconds)
            if (diff > tolerance) return null
            (tolerance - diff).coerceAtLeast(0.0).toInt()
        } else {
            0
        }

        val titleScore = titleMatchScore(query.title, response.name, mode) ?: return null
        val artistScore = if (query.artist.isNotBlank() && !isUnknownArtist(query.artist)) {
            artistMatchScore(query.artist, response.artistName) ?: return null
        } else {
            0
        }

        val syncedScore = if (hasSynced) 10 else 0
        return titleScore + artistScore + durationScore + syncedScore
    }

    private fun remoteDurationToleranceSeconds(
        songDurationSeconds: Double,
        hasSyncedLyrics: Boolean,
        mode: RemoteLyricsMatchMode
    ): Double = when (mode) {
        RemoteLyricsMatchMode.AUTOMATIC ->
            if (hasSyncedLyrics) (songDurationSeconds * 0.02).coerceIn(5.0, 8.0)
            else (songDurationSeconds * 0.04).coerceIn(8.0, 15.0)
        RemoteLyricsMatchMode.CANDIDATE -> 15.0
    }

    private fun titleMatchScore(songTitle: String, responseTitle: String, mode: RemoteLyricsMatchMode): Int? {
        val songRaw = rawBaseTitleForMatching(songTitle)
        val responseRaw = rawBaseTitleForMatching(responseTitle)
        val songBase = normalizeForMatch(songRaw)
        val responseBase = normalizeForMatch(responseRaw)
        if (songBase.isBlank() || responseBase.isBlank()) return null
        if (songBase == responseBase) return 70

        val needsRomanization = MultiLangRomanizer.isScriptThatNeedsRomanization(songRaw) ||
            MultiLangRomanizer.isScriptThatNeedsRomanization(responseRaw)
        if (needsRomanization) {
            val songRoman = romanizedMatchKey(songRaw)
            val responseRoman = romanizedMatchKey(responseRaw)
            if (songRoman == responseRoman && songRoman.isNotBlank()) return 65
        }

        val songTokens = matchTokens(songBase)
        val responseTokens = matchTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null
        if (songTokens.size == 1 || responseTokens.size == 1) {
            if (songTokens == responseTokens) return 60
            if (needsRomanization) {
                val s1 = songBase.replace(" ", "")
                val s2 = responseBase.replace(" ", "")
                if (s1.isNotBlank() && s2.isNotBlank() && (s1.contains(s2) || s2.contains(s1))) return 55
            }
            return null
        }

        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) {
            return if (mode == RemoteLyricsMatchMode.AUTOMATIC) 58 else 54
        }

        val overlap = songTokens.intersect(responseTokens).size
        val songCov = overlap.toDouble() / songTokens.size
        val resCov = overlap.toDouble() / responseTokens.size
        val reqSong = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.85 else 0.75
        val reqRes = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.70 else 0.55
        return if (songCov >= reqSong && resCov >= reqRes) 45 else null
    }

    private fun artistMatchScore(songArtist: String, responseArtist: String): Int? {
        if (isUnknownArtist(songArtist)) return 0
        val songBase = normalizeForMatch(songArtist)
        val responseBase = normalizeForMatch(responseArtist)
        if (songBase.isBlank() || responseBase.isBlank()) return null
        if (songBase == responseBase) return 30
        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) return 22
        if (MultiLangRomanizer.isScriptThatNeedsRomanization(songArtist) ||
            MultiLangRomanizer.isScriptThatNeedsRomanization(responseArtist)
        ) {
            val songRoman = romanizedMatchKey(songArtist)
            val responseRoman = romanizedMatchKey(responseArtist)
            if (songRoman == responseRoman && songRoman.isNotBlank()) return 28
        }
        val songTokens = artistTokens(songBase)
        val responseTokens = artistTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null
        val overlap = songTokens.intersect(responseTokens).size
        val cov = overlap.toDouble() / minOf(songTokens.size, responseTokens.size)
        return if (cov >= 0.5) 12 else null
    }

    private fun variantDescriptorsCompatible(queryTitle: String, responseTitle: String): Boolean {
        val songVariants = timingVariantTokens(queryTitle)
        val responseVariants = timingVariantTokens(responseTitle)
        return if (songVariants.isEmpty()) responseVariants.isEmpty() else responseVariants == songVariants
    }

    private fun rawBaseTitleForMatching(title: String): String {
        var base = title.replace(Regex("""^\s*\d{1,3}\s*[\._-]\s+"""), "")
        base = BRACKETED_QUALIFIER_REGEX.replace(base) { match ->
            val qualifier = match.groupValues.getOrNull(1).orEmpty()
            if (shouldDropTitleQualifier(qualifier)) " " else " $qualifier "
        }
        var parts = TITLE_SEPARATOR_REGEX.split(base)
        while (parts.size > 1 && shouldDropTitleQualifier(parts.last())) {
            parts = parts.dropLast(1)
        }
        return parts.joinToString(" ")
    }

    private fun romanizedMatchKey(rawValue: String): String =
        normalizeForMatch(romanizeForMatch(rawValue))

    private fun shouldDropTitleQualifier(value: String): Boolean {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return true
        return FEATURE_QUALIFIER_REGEX.containsMatchIn(value) ||
            timingVariantTokens(value).isNotEmpty() ||
            normalized in TITLE_DROP_QUALIFIERS
    }

    private fun timingVariantTokens(value: String): Set<String> {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return emptySet()
        val tokens = matchTokens(normalized)
        val variants = tokens.filter { it in TIMING_VARIANT_KEYWORDS }.toMutableSet()
        if (Regex("""\bmash\s+up\b""").containsMatchIn(normalized)) variants += "mashup"
        if ("versus" in tokens || "vs" in tokens) variants += "mashup"
        return variants
    }

    private fun artistTokens(normalizedArtist: String): Set<String> =
        matchTokens(normalizedArtist).filterNot { it in ARTIST_CONNECTOR_TOKENS }.toSet()

    private fun matchTokens(normalizedValue: String): Set<String> =
        normalizedValue.split(' ').filter { it.isNotBlank() }.toSet()

    private fun containsWholePhrase(haystack: String, needle: String): Boolean =
        needle.isNotBlank() && Regex("""(?:^|\s)${Regex.escape(needle)}(?:\s|$)""").containsMatchIn(haystack)

    private fun normalizeForMatch(value: String): String {
        val withoutDiacritics = normalizeUnicodeNfd(value.lowercase())
            .replace(Regex("""\p{Mn}+"""), "")
        return withoutDiacritics
            .replace("&", " and ")
            .replace(Regex("""[\u2019'`]"""), "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), " ")
    }

    private fun isUnknownArtist(value: String): Boolean = normalizeForMatch(value) in UNKNOWN_ARTISTS

    private fun cleanTitleSmart(title: String): String {
        var cleaned = title.replace(Regex("^[\\d\\s.\\-\\uFF0D]+"), "")
        val splitRegex = Regex("""[-\(\[\{\uFF08\uFF3B\uFF5B\u3010\u300E\u300C\u3014\u3008\u300A]""")
        cleaned = cleaned.split(splitRegex).firstOrNull() ?: cleaned
        return cleaned.trim()
    }

    private fun romanizeForMatch(text: String): String = when {
        MultiLangRomanizer.isJapanese(text) -> MultiLangRomanizer.romanizeJapanese(text) ?: text
        MultiLangRomanizer.isChinese(text) -> MultiLangRomanizer.romanizeChinese(text) ?: text
        MultiLangRomanizer.isKorean(text) -> MultiLangRomanizer.romanizeKorean(text)
        else -> text
    }

    companion object {
        private const val TAG = "LyricsRepository"
        private const val DEFAULT_REMOTE_DISABLED_MESSAGE = "Online lyrics lookup is disabled in settings."
        private const val DEFAULT_NETWORK_ERROR_MESSAGE = "Unable to reach lyrics providers right now."
        private const val PLAIN_LYRICS_JSON_PREFIX = "multibox:lyrics-json:v1:"

        fun defaultLyricsStorageRootDir(): String =
            FileSystem.SYSTEM_TEMPORARY_DIRECTORY.resolve("multibox_lyrics").toString()
        private const val MAX_LYRICS_CACHE_SIZE = 150
        private const val LRCLIB_MIN_DELAY = 100L
        private const val MAX_CALLS_PER_MINUTE = 30
        private const val NETWORK_RETRY_ATTEMPTS = 3
        private const val NETWORK_RETRY_INITIAL_DELAY_MS = 500L
        private const val NEGATIVE_MISS_TTL_MS = 7L * 24L * 60L * 60L * 1000L

        private val TG_URI_REGEX = Regex("""^tg://chat/(-?\d+)/msg/(\d+)""")
        private val BRACKETED_QUALIFIER_REGEX =
            Regex("""[\(\[\{\uFF08\uFF3B\uFF5B\u3010\u300E\u300C\u3014\u3008\u300A]([^)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B]*)[\)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B]""")
        private val FEATURE_QUALIFIER_REGEX = Regex("""\b(feat(?:uring)?|ft)\.?\b""", RegexOption.IGNORE_CASE)
        private val TITLE_SEPARATOR_REGEX = Regex("""\s*[-\u2013\u2014:\uFF0D\u00B7\u30FB]\s*""")
        private val TIMING_VARIANT_KEYWORDS = setOf(
            "remix", "mix", "edit", "live", "acoustic", "instrumental", "karaoke",
            "sped", "slowed", "reverb", "nightcore", "8d", "mashup", "vip", "rework",
            "bootleg", "extended", "radio", "club", "dub", "version", "demo", "session", "unplugged"
        )
        private val TITLE_DROP_QUALIFIERS = setOf(
            "remaster", "remastered", "deluxe", "explicit", "clean", "mono", "stereo",
            "bonus", "original", "official", "audio", "video", "lyric", "lyrics", "visualizer", "hd", "hq"
        )
        private val ARTIST_CONNECTOR_TOKENS = setOf("and", "feat", "featuring", "ft", "with", "x")
        private val UNKNOWN_ARTISTS = setOf("", "unknown", "unknown artist", "various artists")
    }
}

data class LyricsSearchResult(
    val record: LrcLibResponse,
    val lyrics: Lyrics,
    val rawLyrics: String,
    val providerId: String = "lrclib",
    val providerName: String = "LRCLIB",
    val providerUrl: String? = "https://lrclib.net",
    val author: String? = null,
    val authorUrl: String? = null,
    val timingTier: Int = 0,
    val preview: String? = null
) {
    val uniqueKey: String
        get() = "$providerId:${record.id}:${rawLyrics.hashCode()}"
}

data class NoLyricsFoundException(val query: String? = null) : Exception()

class LyricsException(message: String, cause: Throwable? = null) : Exception(message, cause)
