package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.NoOpMediaCreditsClient
import com.hitarashi.multibox.core.model.media.MediaCreditScopes
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaCreditsCacheEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.PersonProfileCacheEntity
import com.hitarashi.multibox.data.database.toExternalIds
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class, ExperimentalAtomicApi::class)
class PersonCreditsRepository(
    private val mediaCatalogDao: MediaCatalogDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val creditsClient: MediaCreditsClient = NoOpMediaCreditsClient,
    private val previewStateStore: VideoPreviewStateStore = VideoPreviewStateStore()
) {
    private val personCacheLock = PlatformLock()
    @Volatile
    private var latestLibraryTitlesSnapshot: List<MediaTitleEntity>? = null
    private val personProfileMemoryCache = linkedMapOf<String, CachedPersonProfile>()

    fun observeLibraryTitles(): Flow<List<MediaTitleEntity>> =
        mediaCatalogDao.observeAllTitles().onEach { titles ->
            latestLibraryTitlesSnapshot = titles
        }

    fun getCachedPersonProfileSnapshot(personKey: String): PersonProfile? {
        if (personKey.isBlank()) return null
        val cached = personCacheLock.withLock {
            personProfileMemoryCache.remove(personKey)?.also { personProfileMemoryCache[personKey] = it }?.rawProfile
        } ?: return null
        val titlesSnapshot = latestLibraryTitlesSnapshot ?: return cached
        return matchProfileWithTitles(cached, titlesSnapshot)
    }

    fun observePersonProfile(personKey: String): Flow<PersonProfile?> =
        mediaCatalogDao.observePersonProfileCache(personKey).map { cached ->
            val decoded = cached?.profileJson?.let(PersonProfile::decode) ?: return@map null
            cachePersonProfileInMemory(personKey, decoded, cached.fetchedAt)
            decoded
        }

    fun observeCredits(titleKey: String, scopeKey: String): Flow<MediaCreditsBundle?> =
        combine(
            mediaCatalogDao.observeCreditsCache(titleKey, scopeKey),
            previewStateStore.onlinePreviewCreditsFlow
        ) { cached, previewMap ->
            cached?.bundleJson?.let(MediaCreditsBundle::decode)
                ?: previewMap["$titleKey|$scopeKey"]
        }

    suspend fun ensureCreditsLoaded(
        titleKey: String,
        scopeKey: String,
        forceRefresh: Boolean = false
    ): MediaCreditsBundle? = withContext(platformIoDispatcher) {
        if (titleKey.isBlank() || scopeKey.isBlank()) return@withContext null
        val cached = mediaCatalogDao.getCreditsCache(titleKey, scopeKey)
        val cachedBundle = cached?.bundleJson?.let(MediaCreditsBundle::decode)
        val previewCacheKey = "$titleKey|$scopeKey"
        val previewCached = previewStateStore.onlinePreviewCreditsFlow.value[previewCacheKey]
        val now = Clock.System.now().toEpochMilliseconds()
        val titleEntity = mediaCatalogDao.getTitleByKey(titleKey)
        val cachedMatchesTitleRevision = (titleEntity?.metadataFetchedAt ?: 0L) <= (cached?.fetchedAt ?: 0L)
        val isFresh = cached != null &&
            cachedBundle != null &&
            cachedMatchesTitleRevision &&
            (now - cached.fetchedAt) < CREDITS_CACHE_TTL_MS
        if (!forceRefresh && (isFresh || previewCached != null)) {
            return@withContext cachedBundle ?: previewCached
        }
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext cachedBundle ?: previewCached
        }
        val previewTitle = previewStateStore.titlePreviews.currentModel(titleKey)?.title
        val effectiveEntity = titleEntity ?: previewTitle ?: return@withContext cachedBundle ?: previewCached
        val type = VideoMediaType.fromWire(effectiveEntity.mediaType) ?: return@withContext cachedBundle ?: previewCached
        val ids = effectiveEntity.toExternalIds()

        val resolved = when {
            scopeKey == MediaCreditScopes.SERIES_SCOPE ->
                creditsClient.getTitleCredits(type, ids).getOrNull()
            scopeKey.startsWith("season:") -> {
                val seasonNum = scopeKey.removePrefix("season:").toIntOrNull()
                if (seasonNum != null && seasonNum >= 0) {
                    creditsClient.getSeasonCredits(ids, seasonNum).getOrNull()
                } else {
                    null
                }
            }
            scopeKey.startsWith("episode:") -> {
                val match = EPISODE_SCOPE_REGEX.matchEntire(scopeKey)
                val seasonNum = match?.groupValues?.getOrNull(1)?.toIntOrNull()
                val epNum = match?.groupValues?.getOrNull(2)?.toIntOrNull()
                if (seasonNum != null && epNum != null && seasonNum >= 0 && epNum > 0) {
                    creditsClient.getEpisodeCredits(ids, seasonNum, epNum).getOrNull()
                } else {
                    null
                }
            }
            else -> null
        }
        if (resolved != null && !resolved.isEmpty) {
            if (titleEntity != null) {
                mediaCatalogDao.upsertCreditsCache(
                    MediaCreditsCacheEntity(
                        titleKey = titleKey,
                        scopeKey = scopeKey,
                        bundleJson = MediaCreditsBundle.encode(resolved),
                        fetchedAt = now
                    )
                )
            } else {
                previewStateStore.onlinePreviewCreditsFlow.update { it + (previewCacheKey to resolved) }
            }
            return@withContext resolved
        }
        cachedBundle ?: previewCached
    }

    suspend fun ensurePersonProfileLoaded(
        personKey: String,
        idsHint: MediaPersonIds? = null,
        forceRefresh: Boolean = false
    ): PersonProfile? = withContext(platformIoDispatcher) {
        if (personKey.isBlank()) return@withContext null
        val cachedEntry = getOrLoadCachedPersonProfile(personKey)
        val cachedProfile = cachedEntry?.rawProfile
        val now = Clock.System.now().toEpochMilliseconds()
        val latestTitleUpdateMs = mediaCatalogDao.getLatestTitleUpdatedAt() ?: 0L
        val latestCatalogTouchMs = maxOf(previewStateStore.lastCatalogChangeAtMs.load(), latestTitleUpdateMs)
        val isTimeFresh = cachedEntry != null && (now - cachedEntry.fetchedAt) < PERSON_CACHE_FRESH_TTL_MS
        val isCatalogFresh = cachedEntry != null && latestCatalogTouchMs <= cachedEntry.fetchedAt

        if (!forceRefresh && cachedProfile != null && isTimeFresh && isCatalogFresh) {
            return@withContext cachedProfile
        }
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext cachedProfile
        }

        val fetched = creditsClient.getPersonProfile(personKey, idsHint).getOrNull()
        if (fetched != null) {
            persistPersonProfile(personKey, fetched, now)
            return@withContext fetched
        }
        cachedProfile
    }

    suspend fun loadPersonProfile(
        personKey: String,
        idsHint: MediaPersonIds? = null,
        forceRefresh: Boolean = false
    ): PersonProfile? = withContext(platformIoDispatcher) {
        val rawProfile = ensurePersonProfileLoaded(
            personKey = personKey,
            idsHint = idsHint,
            forceRefresh = forceRefresh
        ) ?: return@withContext null
        matchPersonProfileAgainstLibrary(rawProfile)
    }

    suspend fun matchPersonProfileAgainstLibrary(
        profile: PersonProfile,
        libraryTitles: List<MediaTitleEntity>? = null
    ): PersonProfile = withContext(platformIoDispatcher) {
        val titles = libraryTitles ?: mediaCatalogDao.getAllTitles()
        latestLibraryTitlesSnapshot = titles
        matchProfileWithTitles(profile, titles)
    }

    private suspend fun getOrLoadCachedPersonProfile(personKey: String): CachedPersonProfile? {
        personCacheLock.withLock {
            personProfileMemoryCache.remove(personKey)?.also { personProfileMemoryCache[personKey] = it }
        }?.let { return it }

        val cached = mediaCatalogDao.getPersonProfileCache(personKey) ?: return null
        val decoded = PersonProfile.decode(cached.profileJson) ?: return null
        cachePersonProfileInMemory(personKey, decoded, cached.fetchedAt)
        return CachedPersonProfile(decoded, cached.fetchedAt)
    }

    private suspend fun persistPersonProfile(
        requestedKey: String,
        profile: PersonProfile,
        fetchedAt: Long
    ) {
        val encoded = PersonProfile.encode(profile)
        mediaCatalogDao.upsertPersonProfileCache(
            PersonProfileCacheEntity(
                personKey = requestedKey,
                profileJson = encoded,
                fetchedAt = fetchedAt
            )
        )
        cachePersonProfileInMemory(requestedKey, profile, fetchedAt)
        if (profile.personKey != requestedKey) {
            mediaCatalogDao.upsertPersonProfileCache(
                PersonProfileCacheEntity(
                    personKey = profile.personKey,
                    profileJson = encoded,
                    fetchedAt = fetchedAt
                )
            )
            cachePersonProfileInMemory(profile.personKey, profile, fetchedAt)
        }
    }

    private fun cachePersonProfileInMemory(
        personKey: String,
        profile: PersonProfile,
        fetchedAt: Long
    ) {
        personCacheLock.withLock {
            val entry = CachedPersonProfile(rawProfile = profile, fetchedAt = fetchedAt)
            putLruEntry(personKey, entry)
            if (profile.personKey != personKey) {
                putLruEntry(profile.personKey, entry)
            }
        }
    }

    private fun putLruEntry(key: String, entry: CachedPersonProfile) {
        personProfileMemoryCache.remove(key)
        personProfileMemoryCache[key] = entry
        while (personProfileMemoryCache.size > MAX_IN_MEMORY_PERSON_PROFILES) {
            val oldest = personProfileMemoryCache.keys.firstOrNull() ?: break
            personProfileMemoryCache.remove(oldest)
        }
    }

    private fun matchProfileWithTitles(
        profile: PersonProfile,
        titles: List<MediaTitleEntity>
    ): PersonProfile {
        if (titles.isEmpty()) {
            return profile.withMatchedLibrary { _, _ -> null }
        }
        return profile.withMatchedLibrary { creditType, creditIds ->
            val matched = findMatchingLibraryTitle(creditType, creditIds, titles)
            matched?.let { it.titleKey to it.mediaType }
        }
    }

    private fun findMatchingLibraryTitle(
        creditType: VideoMediaType,
        creditIds: MediaExternalIds,
        titles: List<MediaTitleEntity>
    ): MediaTitleEntity? {
        val creditIsMovie = creditType == VideoMediaType.MOVIE
        val creditImdb = creditIds.imdb?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val creditTmdb = creditIds.tmdb?.trim()?.takeIf { it.isNotEmpty() }
        val creditTvdb = creditIds.tvdb?.trim()?.takeIf { it.isNotEmpty() }
        val creditAni = creditIds.anilist?.trim()?.takeIf { it.isNotEmpty() }
        val creditMal = creditIds.mal?.trim()?.takeIf { it.isNotEmpty() }

        return titles.firstOrNull { title ->
            val titleIsMovie = title.mediaType == VideoMediaType.MOVIE.wireValue
            if (titleIsMovie != creditIsMovie) return@firstOrNull false
            (creditImdb != null && title.imdbId?.trim()?.equals(creditImdb, ignoreCase = true) == true) ||
                (creditTmdb != null && title.tmdbId?.trim() == creditTmdb) ||
                (creditTvdb != null && title.tvdbId?.trim() == creditTvdb) ||
                (creditAni != null && title.anilistId?.trim() == creditAni) ||
                (creditMal != null && title.malId?.trim() == creditMal)
        }
    }

    private data class CachedPersonProfile(
        val rawProfile: PersonProfile,
        val fetchedAt: Long
    )

    companion object {
        private const val CREDITS_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val PERSON_CACHE_FRESH_TTL_MS = 12L * 60L * 60L * 1000L
        const val PERSON_CACHE_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MAX_IN_MEMORY_PERSON_PROFILES = 48
        private val EPISODE_SCOPE_REGEX = Regex("""^episode:s(\d+)e(\d+)$""")
    }
}
