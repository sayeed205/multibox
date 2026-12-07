package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.NoOpMediaCreditsClient
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaCreditScopes
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExpectedEpisode
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.MediaSegment
import com.hitarashi.multibox.core.model.media.MediaStreamCaptionParser
import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.media.ParsedMediaCaption
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaCreditsCacheEntity
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaTitleWithEpisodesRelation
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.database.PersonProfileCacheEntity
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.database.VideoListEntity
import com.hitarashi.multibox.data.database.VideoListItemEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class VideoSyncReport(
    val scannedChannels: Int,
    val scannedMessages: Int,
    val parsedStreams: Int,
    val resolvedTitles: Int,
    val removedStreams: Int = 0
)

data class VideoPostNotificationSummary(
    val title: String,
    val body: String,
    val largeIconUrl: String?,
    val bigPictureUrl: String?,
    val titleKey: String? = null,
    val episodeKey: String? = null,
    val isMovie: Boolean = false
)

data class ResolvedPlaybackBundle(
    val episodeKey: String,
    val videoStream: TelegramMediaStreamEntity,
    val audioStream: TelegramMediaStreamEntity?,
    val subtitleStream: TelegramMediaStreamEntity?
)

data class StreamTrackPresentation(
    val primaryLabel: String,
    val supportingText: String? = null,
    val sizeLabel: String? = null,
    val isSecondary: Boolean = false
)

data class MediaEpisodeGroup(
    val episode: MediaEpisodeEntity,
    val videoStreams: List<TelegramMediaStreamEntity>,
    val audioStreams: List<TelegramMediaStreamEntity>,
    val subtitleStreams: List<TelegramMediaStreamEntity>,
    val progress: MediaWatchProgressEntity?
)

data class VideoListSummary(
    val listKey: String,
    val name: String,
    val mediaTypeScope: String,
    val titleKeys: List<String>,
    val updatedAt: Long
)

data class MediaSeasonSummary(
    val seasonNumber: Int,
    val label: String,
    val customName: String? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val airDate: String? = null,
    val averageEpisodeRating: Float? = null,
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList(),
    val episodes: List<MediaEpisodeGroup>,
    val extras: List<MediaEpisodeGroup>,
    val isMissing: Boolean = false,
    val expectedEpisodeCount: Int = 0,
    val missingEpisodeCount: Int = 0
) {
    val episodeCount: Int get() = episodes.size
    val unwatchedCount: Int get() = episodes.count { it.progress?.isWatched != true }
    val allWatched: Boolean get() = !isMissing && episodes.isNotEmpty() && unwatchedCount == 0
    val badgeCount: Int
        get() = when {
            isMissing -> 0
            episodes.isNotEmpty() -> unwatchedCount
            else -> extras.size
        }
    val primaryEpisode: MediaEpisodeGroup?
        get() = nextUpInSeason() ?: episodes.firstOrNull()

    fun nextUpInSeason(): MediaEpisodeGroup? {
        if (episodes.isEmpty()) return null
        val sorted = episodes.sortedBy { it.episode.episodeNumber }
        val inProgress = sorted
            .filter { p ->
                val prog = p.progress
                prog != null && !prog.isWatched && prog.positionMs > 0L
            }
            .maxByOrNull { it.progress?.lastWatchedAt ?: 0L }
        if (inProgress != null) return inProgress

        val lastWatched = sorted
            .filter { it.progress?.isWatched == true }
            .maxWithOrNull(
                compareBy<MediaEpisodeGroup> { it.progress?.lastWatchedAt ?: 0L }
                    .thenBy { it.episode.episodeNumber }
            ) ?: return sorted.firstOrNull()
        val idx = sorted.indexOfFirst { it.episode.episodeKey == lastWatched.episode.episodeKey }
        return if (idx >= 0 && idx + 1 < sorted.size) sorted[idx + 1] else sorted.firstOrNull()
    }
}

data class MediaTitleWithStreams(
    val title: MediaTitleEntity,
    val genres: List<String>,
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList(),
    val seasonsMetadata: List<MediaSeasonMetadata> = emptyList(),
    val episodes: List<MediaEpisodeGroup>,
    val extras: List<MediaEpisodeGroup> = emptyList(),
    val latestProgress: MediaWatchProgressEntity?,
    val isAvailableInLibrary: Boolean = true
) {
    fun buildSeasonSummaries(todayIso: String = LocalDate.now().toString()): List<MediaSeasonSummary> {
        if (title.mediaType == VideoMediaType.MOVIE.wireValue) return emptyList()
        val seasonMetaByNumber = seasonsMetadata.associateBy { it.seasonNumber }
        val episodesBySeason = episodes.groupBy { it.episode.seasonNumber }
        val extrasBySeason = extras.groupBy { it.episode.seasonNumber }
        val uploadedKeys = episodesBySeason.keys + extrasBySeason.keys
        val maxUploadedPositiveSeason = episodesBySeason.keys.filter { it >= 1 }.maxOrNull() ?: 0

        val apiPositiveSeasons = seasonsMetadata
            .asSequence()
            .filter { it.seasonNumber >= 1 }
            .filter { meta ->
                val metaAir = meta.airDate
                meta.seasonNumber in uploadedKeys ||
                    meta.seasonNumber < maxUploadedPositiveSeason ||
                    (meta.episodeCount ?: 0) > 0 ||
                    meta.episodes.any { ep ->
                        val epAir = ep.airDate
                        epAir.isNullOrBlank() || epAir <= todayIso
                    } ||
                    (!metaAir.isNullOrBlank() && metaAir <= todayIso)
            }
            .map { it.seasonNumber }
            .toSet()

        val gapPositiveSeasons = if (maxUploadedPositiveSeason >= 2) {
            (1 until maxUploadedPositiveSeason).filter { it !in uploadedKeys }
        } else {
            emptyList()
        }

        val seasonNumbers = (uploadedKeys + apiPositiveSeasons + gapPositiveSeasons)
            .distinct()
            .sortedWith(compareBy { if (it == 0) Int.MAX_VALUE else it })

        return seasonNumbers.map { season ->
            val meta = seasonMetaByNumber[season]
            val seasonEpisodes = episodesBySeason[season].orEmpty().sortedBy { it.episode.episodeNumber }
            val seasonExtras = extrasBySeason[season].orEmpty()
            val isMissingWholeSeason = seasonEpisodes.isEmpty() && seasonExtras.isEmpty()
            val display = buildVideoSeasonEpisodeDisplayList(
                seasonNumber = season,
                uploadedEpisodes = seasonEpisodes,
                seasonMeta = meta,
                todayIso = todayIso
            )
            val expectedCount = if (season > 0) {
                maxOf(
                    display.missingCount + seasonEpisodes.size,
                    meta?.episodeCount ?: 0
                )
            } else {
                seasonEpisodes.size
            }
            val ratedEps = seasonEpisodes.mapNotNull { it.episode.rating?.takeIf { r -> r > 0f } }
            val avgEpRating = if (ratedEps.isNotEmpty()) ratedEps.sum() / ratedEps.size.toFloat() else null
            val effectiveRating = meta?.rating?.takeIf { it > 0f } ?: avgEpRating
            val seasonArtworks = buildList {
                meta?.artworkOptions?.let(::addAll)
                meta?.posterUrl?.let { add(MediaArtworkOption(MediaArtworkKind.POSTER, "Season", it)) }
                meta?.bannerUrl?.let { add(MediaArtworkOption(MediaArtworkKind.BANNER, "Season", it)) }
            }.distinctBy { "${it.kind.wireValue}|${it.url}" }
            MediaSeasonSummary(
                seasonNumber = season,
                label = if (season == 0) "Specials" else "Season $season",
                customName = meta?.name?.takeIf { !it.equals("Season $season", ignoreCase = true) },
                overview = meta?.overview,
                posterUrl = meta?.posterUrl ?: title.posterUrl ?: title.backdropUrl,
                bannerUrl = meta?.bannerUrl ?: title.bannerUrl ?: title.backdropUrl ?: title.posterUrl,
                airDate = meta?.airDate ?: seasonEpisodes.firstNotNullOfOrNull { it.episode.airDate },
                averageEpisodeRating = effectiveRating,
                providerRatings = meta?.providerRatings.orEmpty(),
                artworkOptions = seasonArtworks,
                episodes = seasonEpisodes,
                extras = seasonExtras,
                isMissing = isMissingWholeSeason,
                expectedEpisodeCount = expectedCount,
                missingEpisodeCount = display.missingCount
            )
        }
    }

    val nextUpEpisode: MediaEpisodeGroup?
        get() {
            val sorted = episodes.sortedWith(
                compareBy({ it.episode.seasonNumber }, { it.episode.episodeNumber })
            )
            if (sorted.isEmpty()) return null
            val inProgress = episodes
                .filter { p ->
                    val prog = p.progress
                    prog != null && !prog.isWatched && prog.positionMs > 0L
                }
                .maxByOrNull { it.progress?.lastWatchedAt ?: 0L }
            if (inProgress != null) return inProgress

            val lastWatched = episodes
                .filter { it.progress?.isWatched == true }
                .maxWithOrNull(
                    compareBy<MediaEpisodeGroup> { it.progress?.lastWatchedAt ?: 0L }
                        .thenBy { it.episode.seasonNumber }
                        .thenBy { it.episode.episodeNumber }
                )
                ?: return sorted.firstOrNull()
            val idx = sorted.indexOfFirst { it.episode.episodeKey == lastWatched.episode.episodeKey }
            return if (idx >= 0 && idx + 1 < sorted.size) sorted[idx + 1] else null
        }
}

sealed interface VideoEpisodeListEntry {
    val stableKey: String
    val episodeNumber: Int

    data class Available(val group: MediaEpisodeGroup) : VideoEpisodeListEntry {
        override val stableKey: String get() = group.episode.episodeKey
        override val episodeNumber: Int get() = group.episode.episodeNumber
    }

    data class Missing(
        val seasonNumber: Int,
        override val episodeNumber: Int,
        val episodeTitle: String? = null,
        val overview: String? = null,
        val stillUrl: String? = null,
        val airDate: String? = null,
        val runtimeMinutes: Int? = null,
        val rating: Float? = null
    ) : VideoEpisodeListEntry {
        override val stableKey: String get() = "missing_s${seasonNumber}_e${episodeNumber}"
    }
}

data class VideoSeasonDisplayResult(
    val allItems: List<VideoEpisodeListEntry>,
    val missingNumbers: List<Int>,
    val missingCount: Int
)

/**
 * Computes missing positive integer episodes for [seasonNumber] across start gaps,
 * in-between gaps, and aired API-known trailing episodes while avoiding false positives
 * on multi-part/split episode uploads.
 */
fun buildVideoSeasonEpisodeDisplayList(
    seasonNumber: Int,
    uploadedEpisodes: List<MediaEpisodeGroup>,
    seasonMeta: MediaSeasonMetadata?,
    todayIso: String = LocalDate.now().toString()
): VideoSeasonDisplayResult {
    val sortedUploaded = uploadedEpisodes.sortedBy { it.episode.episodeNumber }
    if (seasonNumber <= 0) {
        return VideoSeasonDisplayResult(
            allItems = sortedUploaded.map { VideoEpisodeListEntry.Available(it) },
            missingNumbers = emptyList(),
            missingCount = 0
        )
    }

    val coveredIntegers = sortedUploaded
        .map { it.episode.episodeNumber }
        .filter { it >= 1 }
        .toHashSet()
    val maxUploadedEp = coveredIntegers.maxOrNull() ?: 0

    val airedApiEpisodesByNum = seasonMeta?.episodes
        .orEmpty()
        .asSequence()
        .filter { ep ->
            val epAir = ep.airDate
            ep.episodeNumber >= 1 && (epAir.isNullOrBlank() || epAir <= todayIso)
        }
        .associateBy { it.episodeNumber }
    val maxApiMetaEp = airedApiEpisodesByNum.keys.maxOrNull() ?: 0
    val apiDeclaredCount = seasonMeta?.episodeCount?.takeIf { it >= 1 } ?: 0
    val apiTargetMax = maxOf(apiDeclaredCount, maxApiMetaEp)

    val includeTrailingFromApi = sortedUploaded.isEmpty() ||
        (apiTargetMax > maxUploadedEp && sortedUploaded.size < apiTargetMax)
    val expectedMax = if (includeTrailingFromApi) {
        maxOf(maxUploadedEp, apiTargetMax)
    } else {
        maxUploadedEp
    }

    val missingNumbers = if (expectedMax >= 1) {
        (1..expectedMax).filter { n -> n !in coveredIntegers }
    } else {
        emptyList()
    }

    val availableEntries = sortedUploaded.map { VideoEpisodeListEntry.Available(it) }
    val missingEntries = missingNumbers.map { epNum ->
        val metaEp = airedApiEpisodesByNum[epNum]
        VideoEpisodeListEntry.Missing(
            seasonNumber = seasonNumber,
            episodeNumber = epNum,
            episodeTitle = metaEp?.episodeTitle,
            overview = metaEp?.overview,
            stillUrl = metaEp?.stillUrl ?: seasonMeta?.bannerUrl ?: seasonMeta?.posterUrl,
            airDate = metaEp?.airDate,
            runtimeMinutes = metaEp?.runtimeMinutes,
            rating = metaEp?.rating
        )
    }

    val ordered = (availableEntries + missingEntries).sortedWith(
        compareBy<VideoEpisodeListEntry> { it.episodeNumber }
            .thenBy { it is VideoEpisodeListEntry.Missing }
    )
    return VideoSeasonDisplayResult(
        allItems = ordered,
        missingNumbers = missingNumbers,
        missingCount = missingNumbers.size
    )
}

/**
 * Coordinates split-media Telegram channel scanning (`video`, `audio`, `subtitle`), JSON caption
 * indexing, cross-ID grouping into unified Movies/Shows/Anime items, metadata hydration, and
 * Jellyfin-style sticky stream selection & watch-progress persistence.
 */
@Singleton
class VideoCatalogRepository @Inject constructor(
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val mediaCatalogDao: MediaCatalogDao,
    private val tokenStore: AppleMusicTokenStore,
    private val metadataClient: MediaMetadataClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    private val creditsClient: MediaCreditsClient = NoOpMediaCreditsClient
) {
    private val syncMutex = Mutex()
    private val personCacheLock = Any()
    private val lastCatalogChangeAtMs = AtomicLong(0L)
    private val onlinePreviewTitlesFlow = MutableStateFlow<Map<String, MediaTitleWithStreams>>(emptyMap())
    private val onlinePreviewCreditsFlow = MutableStateFlow<Map<String, MediaCreditsBundle>>(emptyMap())
    private val previewHitsByKey = ConcurrentHashMap<String, MediaSearchHit>()
    @Volatile
    private var latestLibraryTitlesSnapshot: List<MediaTitleEntity>? = null
    private val personProfileMemoryCache = object : LinkedHashMap<String, CachedPersonProfile>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedPersonProfile>?): Boolean =
            size > MAX_IN_MEMORY_PERSON_PROFILES
    }

    fun observeCatalogTitles(): Flow<List<MediaTitleWithStreams>> =
        mediaCatalogDao.observeAllTitlesWithDetails().map { relations ->
            relations.map { it.toDomain() }
        }

    fun observeLibraryTitles(): Flow<List<MediaTitleEntity>> =
        mediaCatalogDao.observeAllTitles().onEach { titles ->
            latestLibraryTitlesSnapshot = titles
        }

    fun getCachedPersonProfileSnapshot(personKey: String): PersonProfile? {
        if (personKey.isBlank()) return null
        val cached = synchronized(personCacheLock) {
            personProfileMemoryCache[personKey]?.rawProfile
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

    fun observeTitle(titleKey: String): Flow<MediaTitleWithStreams?> =
        mediaCatalogDao.observeTitleWithDetails(titleKey).map { it?.toDomain() }

    fun observeTitleOrPreview(titleKey: String): Flow<MediaTitleWithStreams?> =
        combine(
            observeTitle(titleKey),
            onlinePreviewTitlesFlow
        ) { local, previews ->
            local ?: previews[titleKey]
        }.onStart {
            if (titleKey.isNotBlank() && mediaCatalogDao.getTitleByKey(titleKey) == null) {
                refreshOnlinePreview(titleKey, force = false)
            }
        }

    suspend fun searchOnlineTitles(
        query: String,
        type: VideoMediaType? = null
    ): List<MediaSearchHit> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext emptyList()
        metadataClient.searchTitles(clean, type).getOrDefault(emptyList())
    }

    fun cacheOnlinePreviewHit(hit: MediaSearchHit): String {
        val titleKey = hit.ids.canonicalTitleKey(hit.type)
        previewHitsByKey[titleKey] = hit
        if (onlinePreviewTitlesFlow.value[titleKey] == null) {
            val initial = buildPreviewTitleModel(
                titleKey = titleKey,
                hit = hit,
                resolved = null
            )
            onlinePreviewTitlesFlow.update { it + (titleKey to initial) }
        }
        return titleKey
    }

    suspend fun refreshOnlinePreview(titleKey: String, force: Boolean = true): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val hit = previewHitsByKey[titleKey] ?: return@runCatching
                val existing = onlinePreviewTitlesFlow.value[titleKey]
                val alreadyFetched = existing?.title?.metadataFetchedAt ?: 0L
                if (!force && alreadyFetched > 0L) return@runCatching
                if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@runCatching

                val seasonsNeeded = existing?.seasonsMetadata
                    ?.map { it.seasonNumber }
                    ?.filter { it > 0 }
                    ?.toSet()
                    .orEmpty()
                    .ifEmpty { setOf(1) }
                val meta = metadataClient.resolveMedia(hit.type, hit.ids, seasonsNeeded).getOrNull()
                    ?: return@runCatching
                val updated = buildPreviewTitleModel(
                    titleKey = titleKey,
                    hit = hit,
                    resolved = meta
                )
                onlinePreviewTitlesFlow.update { it + (titleKey to updated) }
            }
        }

    suspend fun ensureSeasonMetadataLoaded(titleKey: String, seasonNumber: Int): Boolean =
        withContext(Dispatchers.IO) {
            if (titleKey.isBlank() || seasonNumber <= 0) return@withContext false
            if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext false

            val roomEntity = mediaCatalogDao.getTitleByKey(titleKey)
            val previewModel = onlinePreviewTitlesFlow.value[titleKey]
            val targetEntity = roomEntity ?: previewModel?.title ?: return@withContext false
            val existingSeasons = roomEntity?.let { parseSeasonsJson(it.seasonsJson) }
                ?: previewModel?.seasonsMetadata.orEmpty()
            if (existingSeasons.firstOrNull { it.seasonNumber == seasonNumber }?.episodes?.isNotEmpty() == true) {
                return@withContext false
            }

            val type = VideoMediaType.fromWire(targetEntity.mediaType) ?: return@withContext false
            if (type == VideoMediaType.MOVIE) return@withContext false
            val ids = MediaExternalIds(
                tmdb = targetEntity.tmdbId,
                imdb = targetEntity.imdbId,
                anilist = targetEntity.anilistId,
                mal = targetEntity.malId,
                tvdb = targetEntity.tvdbId
            )
            val meta = metadataClient.resolveMedia(type, ids, setOf(seasonNumber)).getOrNull()
                ?: return@withContext false
            if (meta.seasons.isEmpty()) return@withContext false

            val mergedByNum = LinkedHashMap<Int, MediaSeasonMetadata>()
            existingSeasons.forEach { mergedByNum[it.seasonNumber] = it }
            meta.seasons.forEach { incoming ->
                val prev = mergedByNum[incoming.seasonNumber]
                mergedByNum[incoming.seasonNumber] = if (prev == null) {
                    incoming
                } else {
                    prev.copy(
                        name = prev.name ?: incoming.name,
                        overview = prev.overview ?: incoming.overview,
                        posterUrl = prev.posterUrl ?: incoming.posterUrl,
                        bannerUrl = prev.bannerUrl ?: incoming.bannerUrl,
                        airDate = prev.airDate ?: incoming.airDate,
                        rating = prev.rating ?: incoming.rating,
                        episodeCount = incoming.episodeCount ?: prev.episodeCount,
                        episodes = if (incoming.episodes.isNotEmpty()) incoming.episodes else prev.episodes,
                        providerRatings = (prev.providerRatings + incoming.providerRatings).distinctBy { it.provider },
                        artworkOptions = (prev.artworkOptions + incoming.artworkOptions).distinctBy { "${it.kind.wireValue}|${it.url}" }
                    )
                }
            }
            val mergedSeasons = mergedByNum.values.sortedBy { it.seasonNumber }

            if (roomEntity != null) {
                mediaCatalogDao.upsertTitles(
                    listOf(roomEntity.copy(seasonsJson = catalogJson.encodeToString(mergedSeasons)))
                )
            } else if (previewModel != null) {
                val updatedPreview = previewModel.copy(
                    title = previewModel.title.copy(seasonsJson = catalogJson.encodeToString(mergedSeasons)),
                    seasonsMetadata = mergedSeasons
                )
                onlinePreviewTitlesFlow.update { it + (titleKey to updatedPreview) }
            }
            true
        }

    private fun buildPreviewTitleModel(
        titleKey: String,
        hit: MediaSearchHit,
        resolved: ResolvedMediaMetadata?
    ): MediaTitleWithStreams {
        val mergedIds = MediaExternalIds(
            tmdb = resolved?.tmdbId ?: hit.ids.tmdb,
            imdb = resolved?.imdbId ?: hit.ids.imdb,
            anilist = resolved?.anilistId ?: hit.ids.anilist,
            mal = resolved?.malId ?: hit.ids.mal,
            tvdb = resolved?.tvdbId ?: hit.ids.tvdb
        )
        val genres = resolved?.genres.orEmpty()
        val providerRatings = resolved?.providerRatings.orEmpty()
        val artworks = resolved?.artworkOptions.orEmpty()
        val seasons = resolved?.seasons.orEmpty()
        val entity = MediaTitleEntity(
            titleKey = titleKey,
            mediaType = hit.type.wireValue,
            title = resolved?.title?.takeIf { it.isNotBlank() } ?: hit.title,
            originalTitle = resolved?.originalTitle,
            overview = resolved?.overview ?: hit.overview,
            releaseYear = resolved?.releaseYear ?: hit.releaseYear,
            endYear = resolved?.endYear,
            posterUrl = resolved?.posterUrl ?: hit.posterUrl,
            backdropUrl = resolved?.backdropUrl ?: resolved?.bannerUrl ?: hit.posterUrl,
            bannerUrl = resolved?.bannerUrl ?: resolved?.backdropUrl ?: hit.posterUrl,
            logoUrl = resolved?.logoUrl,
            thumbUrl = resolved?.thumbUrl ?: resolved?.backdropUrl ?: hit.posterUrl,
            genresJson = JSONArray(genres).toString(),
            rating = resolved?.rating,
            ratingsJson = catalogJson.encodeToString(providerRatings),
            artworkOptionsJson = catalogJson.encodeToString(artworks),
            seasonsJson = catalogJson.encodeToString(seasons),
            status = resolved?.status,
            totalEpisodes = resolved?.totalEpisodes,
            tmdbId = mergedIds.tmdb,
            imdbId = mergedIds.imdb,
            anilistId = mergedIds.anilist,
            malId = mergedIds.mal,
            tvdbId = mergedIds.tvdb,
            lookupTokensCsv = mergedIds.lookupTokens(hit.type).joinToString(TOKEN_DELIM, TOKEN_DELIM, TOKEN_DELIM),
            metadataFetchedAt = if (resolved != null) System.currentTimeMillis() else 0L
        )
        return MediaTitleWithStreams(
            title = entity,
            genres = genres,
            providerRatings = providerRatings,
            artworkOptions = artworks,
            seasonsMetadata = seasons,
            episodes = emptyList(),
            extras = emptyList(),
            latestProgress = null,
            isAvailableInLibrary = false
        )
    }

    suspend fun syncAssignedVideoChannels(maxMessagesPerChannel: Int = 2_000): Result<VideoSyncReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                syncMutex.withLock {
                    val channels = tokenStore.observeBotBinding().first()?.channels.orEmpty()
                        .filter { it.purpose.isVideoMediaCatalog }
                    if (channels.isEmpty()) {
                        return@withLock VideoSyncReport(0, 0, 0, 0)
                    }

                    var totalMessages = 0
                    val collectedStreams = mutableListOf<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>()
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                    val removedCount = channels.sumOf { channel ->
                        val scanResult = telegramGateway.scanChatMediaHistory(channel.chatId, maxMessagesPerChannel)
                            .getOrElse { err ->
                                Timber.w(err, "Skipping video channel scan for chat=%d", channel.chatId)
                                return@sumOf 0
                            }
                        totalMessages += scanResult.messages.size
                        val existingRows = mediaCatalogDao.getStreamsForChat(channel.chatId)
                        existingRows.forEach { row ->
                            existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                        }
                        scanResult.messages.forEach { msg ->
                            val parsed = MediaStreamCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                collectedStreams += parsed to msg
                            }
                        }
                        if (scanResult.reachedHistoryEnd) {
                            val liveIds = scanResult.messages.mapTo(HashSet()) { it.messageId }
                            val staleIds = existingRows
                                .filter { it.telegramMessageId !in liveIds }
                                .map { it.telegramMessageId }
                            if (staleIds.isNotEmpty()) {
                                mediaCatalogDao.deleteStreamsByMessages(channel.chatId, staleIds)
                            }
                            staleIds.size
                        } else {
                            0
                        }
                    }

                    ingestParsedStreams(collectedStreams, existingLocalPaths)
                    mediaCatalogDao.deleteStreamsNotInChats(channels.map { it.chatId })
                    mediaCatalogDao.deleteFontStreams()
                    mediaCatalogDao.deleteImageVideoStreams()
                    mediaCatalogDao.deleteOrphanEpisodes()
                    mediaCatalogDao.deleteOrphanTitles()
                    mediaCatalogDao.deleteOrphanCreditsCache()
                    val now = System.currentTimeMillis()
                    mediaCatalogDao.pruneExpiredPersonProfiles(now - PERSON_CACHE_MAX_AGE_MS)
                    if (removedCount > 0) {
                        markCatalogChanged(now)
                    }

                    val hydrated = hydrateMissingMetadata()
                    VideoSyncReport(
                        scannedChannels = channels.size,
                        scannedMessages = totalMessages,
                        parsedStreams = collectedStreams.size,
                        resolvedTitles = hydrated,
                        removedStreams = removedCount
                    )
                }
            }
        }

    /**
     * Delta-only sync for background/foreground open: fetches only messages newer than the
     * latest synced message ID per channel, falling back to full history only for empty channels.
     */
    suspend fun syncIncrementalVideoChannels(maxMessagesPerChannel: Int = 2_000): Result<VideoSyncReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                syncMutex.withLock {
                    val channels = tokenStore.observeBotBinding().first()?.channels.orEmpty()
                        .filter { it.purpose.isVideoMediaCatalog }
                    if (channels.isEmpty()) {
                        return@withLock VideoSyncReport(0, 0, 0, 0)
                    }

                    var totalMessages = 0
                    val collectedStreams = mutableListOf<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>()
                    val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()

                    for (channel in channels) {
                        val latestId = mediaCatalogDao.getLatestMessageIdForChat(channel.chatId)
                        val scanResult = if (latestId != null && latestId > 0L) {
                            telegramGateway.scanChatMediaSince(channel.chatId, latestId, maxMessagesPerChannel)
                        } else {
                            telegramGateway.scanChatMediaHistory(channel.chatId, maxMessagesPerChannel)
                        }.getOrElse { err ->
                            Timber.w(err, "Skipping incremental video channel scan for chat=%d", channel.chatId)
                            continue
                        }
                        totalMessages += scanResult.messages.size
                        scanResult.messages.forEach { msg ->
                            val parsed = MediaStreamCaptionParser.parse(msg.caption)
                            if (parsed != null) {
                                collectedStreams += parsed to msg
                            }
                        }
                    }

                    if (collectedStreams.isNotEmpty()) {
                        collectedStreams.groupBy { it.second.chatId }.forEach { (chatId, list) ->
                            val ids = list.map { it.second.messageId }.distinct()
                            ids.chunked(900).forEach { chunk ->
                                mediaCatalogDao.getStreamsByMessages(chatId, chunk).forEach { row ->
                                    existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                                }
                            }
                        }
                        ingestParsedStreams(collectedStreams, existingLocalPaths)
                        mediaCatalogDao.deleteFontStreams()
                        mediaCatalogDao.deleteImageVideoStreams()
                    }
                    val hydrated = hydrateMissingMetadata()
                    VideoSyncReport(
                        scannedChannels = channels.size,
                        scannedMessages = totalMessages,
                        parsedStreams = collectedStreams.size,
                        resolvedTitles = hydrated,
                        removedStreams = 0
                    )
                }
            }
        }

    /**
     * Directly ingests newly arrived TDLib channel messages without refetching chat history from Telegram.
     */
    suspend fun ingestIncomingMediaMessages(
        messages: List<TelegramCatalogMediaMessage>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val parsedStreams = messages.mapNotNull { msg ->
                val parsed = MediaStreamCaptionParser.parse(msg.caption) ?: return@mapNotNull null
                parsed to msg
            }
            if (parsedStreams.isEmpty()) return@runCatching 0
            syncMutex.withLock {
                val existingLocalPaths = HashMap<Pair<Long, Long>, String?>()
                parsedStreams.groupBy { it.second.chatId }.forEach { (chatId, list) ->
                    list.map { it.second.messageId }.distinct().chunked(900).forEach { chunk ->
                        mediaCatalogDao.getStreamsByMessages(chatId, chunk).forEach { row ->
                            existingLocalPaths[row.telegramChatId to row.telegramMessageId] = row.localPath
                        }
                    }
                }
                ingestParsedStreams(parsedStreams, existingLocalPaths)
                mediaCatalogDao.deleteFontStreams()
                mediaCatalogDao.deleteImageVideoStreams()
                hydrateMissingMetadata()
                parsedStreams.size
            }
        }
    }

    suspend fun applyChannelMutation(mutation: TelegramChannelMutation) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            when (mutation) {
                is TelegramChannelMutation.Deleted -> {
                    if (mutation.messageIds.isNotEmpty()) {
                        mediaCatalogDao.deleteStreamsByMessages(mutation.chatId, mutation.messageIds)
                        mediaCatalogDao.deleteOrphanEpisodes()
                        mediaCatalogDao.deleteOrphanTitles()
                        markCatalogChanged()
                    }
                }
                is TelegramChannelMutation.Edited -> {
                    val media = mutation.mediaMessage
                    val parsed = media?.let { MediaStreamCaptionParser.parse(it.caption) }
                    if (media == null || parsed == null) {
                        mediaCatalogDao.deleteStreamsByMessages(mutation.chatId, listOf(mutation.messageId))
                        mediaCatalogDao.deleteOrphanEpisodes()
                        mediaCatalogDao.deleteOrphanTitles()
                        markCatalogChanged()
                    } else {
                        val existing = mediaCatalogDao
                            .getStreamsByMessages(mutation.chatId, listOf(mutation.messageId))
                            .associate { (it.telegramChatId to it.telegramMessageId) to it.localPath }
                        ingestParsedStreams(listOf(parsed to media), existing)
                        hydrateMissingMetadata()
                    }
                }
            }
        }
    }

    suspend fun hydrateMissingMetadata(): Int = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext 0
        val pending = mediaCatalogDao.getTitlesPendingMetadata()
        if (pending.isEmpty()) return@withContext 0

        var updated = 0
        for (entity in pending) {
            if (hydrateTitleEntity(entity)) updated++
        }
        updated
    }

    suspend fun refreshTitleMetadata(titleKey: String): Boolean = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext false
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext false
        hydrateTitleEntity(entity)
    }

    suspend fun ensureLatestEnrichment(titleKey: String): Boolean = withContext(Dispatchers.IO) {
        if (titleKey.isBlank() || userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext false
        }
        if (userPreferencesRepository.isTitleEnrichedAtLatest(titleKey)) {
            return@withContext false
        }
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext false
        hydrateTitleEntity(entity)
    }

    private suspend fun hydrateTitleEntity(entity: MediaTitleEntity): Boolean {
        val now = System.currentTimeMillis()
        val type = VideoMediaType.fromWire(entity.mediaType) ?: return false
        val ids = MediaExternalIds(
            tmdb = entity.tmdbId,
            imdb = entity.imdbId,
            anilist = entity.anilistId,
            mal = entity.malId,
            tvdb = entity.tvdbId
        )
        val existingEpisodes = mediaCatalogDao.getEpisodesForTitle(entity.titleKey)
        val seasonsNeeded = existingEpisodes
            .map { it.seasonNumber }
            .filter { it >= 0 }
            .ifEmpty { listOf(1) }
            .toSet()

        val meta = metadataClient.resolveMedia(type, ids, seasonsNeeded).getOrNull() ?: return false
        val mergedIds = MediaExternalIds(
            tmdb = meta.tmdbId ?: entity.tmdbId,
            imdb = meta.imdbId ?: entity.imdbId,
            anilist = meta.anilistId ?: entity.anilistId,
            mal = meta.malId ?: entity.malId,
            tvdb = meta.tvdbId ?: entity.tvdbId
        )
        val updatedTitle = entity.copy(
            title = meta.title,
            originalTitle = meta.originalTitle ?: entity.originalTitle,
            overview = meta.overview ?: entity.overview,
            releaseYear = meta.releaseYear ?: entity.releaseYear,
            endYear = meta.endYear ?: entity.endYear,
            posterUrl = meta.posterUrl ?: entity.posterUrl,
            backdropUrl = meta.backdropUrl ?: entity.backdropUrl,
            bannerUrl = entity.bannerUrl ?: meta.bannerUrl,
            logoUrl = entity.logoUrl ?: meta.logoUrl,
            thumbUrl = entity.thumbUrl ?: meta.thumbUrl,
            genresJson = JSONArray(meta.genres).toString(),
            rating = meta.rating ?: entity.rating,
            ratingsJson = catalogJson.encodeToString(meta.providerRatings),
            artworkOptionsJson = catalogJson.encodeToString(meta.artworkOptions),
            seasonsJson = catalogJson.encodeToString(meta.seasons),
            status = meta.status ?: entity.status,
            totalEpisodes = meta.totalEpisodes ?: entity.totalEpisodes,
            tmdbId = mergedIds.tmdb,
            imdbId = mergedIds.imdb,
            anilistId = mergedIds.anilist,
            malId = mergedIds.mal,
            tvdbId = mergedIds.tvdb,
            lookupTokensCsv = mergedIds.lookupTokens(type).joinToString(TOKEN_DELIM, TOKEN_DELIM, TOKEN_DELIM),
            metadataFetchedAt = now,
            updatedAt = maxOf(entity.updatedAt, now)
        )
        mediaCatalogDao.upsertTitles(listOf(updatedTitle))
        if (entity.metadataFetchedAt == 0L) {
            markCatalogChanged(now)
        }

        if (type == VideoMediaType.MOVIE) {
            val movieThumb = meta.backdropUrl ?: meta.posterUrl
            val updatedMovies = existingEpisodes
                .filterNot { it.isExtra }
                .map { epEntity ->
                    val resolvedTitle = if (
                        epEntity.episodeTitle.isNullOrBlank() ||
                        epEntity.episodeTitle == entity.title
                    ) {
                        updatedTitle.title
                    } else {
                        epEntity.episodeTitle
                    }
                    epEntity.copy(
                        episodeTitle = resolvedTitle,
                        overview = meta.overview ?: epEntity.overview,
                        stillUrl = epEntity.stillUrl ?: movieThumb,
                        airDate = epEntity.airDate ?: meta.releaseYear?.toString(),
                        metadataFetchedAt = now
                    )
                }
            if (updatedMovies.isNotEmpty()) {
                mediaCatalogDao.upsertEpisodes(updatedMovies)
            }
        } else if (meta.episodes.isNotEmpty()) {
            val metaByPair = meta.episodes.associateBy { it.seasonNumber to it.episodeNumber }
            val updatedEpisodes = existingEpisodes
                .filterNot { it.isExtra }
                .mapNotNull { epEntity ->
                    val epMeta = metaByPair[epEntity.seasonNumber to epEntity.episodeNumber] ?: return@mapNotNull null
                epEntity.copy(
                    episodeTitle = epMeta.episodeTitle ?: epEntity.episodeTitle,
                    overview = epMeta.overview ?: epEntity.overview,
                    stillUrl = epMeta.stillUrl ?: epEntity.stillUrl,
                    airDate = epMeta.airDate ?: epEntity.airDate,
                    runtimeMinutes = epMeta.runtimeMinutes ?: epEntity.runtimeMinutes,
                    rating = epMeta.rating ?: epEntity.rating,
                    metadataFetchedAt = now
                )
            }
            if (updatedEpisodes.isNotEmpty()) {
                mediaCatalogDao.upsertEpisodes(updatedEpisodes)
            }
        }
        userPreferencesRepository.markTitleEnrichedAtLatest(entity.titleKey)
        return true
    }

    suspend fun toggleTitleFavorite(titleKey: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        mediaCatalogDao.setTitleFavorite(titleKey, favorite)
    }

    suspend fun toggleTitleWatchlist(titleKey: String, watchlist: Boolean) = withContext(Dispatchers.IO) {
        mediaCatalogDao.setTitleWatchlist(titleKey, watchlist)
        val title = mediaCatalogDao.getTitleByKey(titleKey)
        val type = title?.let { VideoMediaType.fromWire(it.mediaType) }
        if (title != null && type != null) {
            val ids = MediaExternalIds(
                tmdb = title.tmdbId,
                imdb = title.imdbId,
                anilist = title.anilistId,
                mal = title.malId,
                tvdb = title.tvdbId
            )
            if (ids.hasAnyId) {
                scrobbleCoordinator.syncWatchlistAcrossConnected(type, ids, watchlist)
            }
        }
    }

    suspend fun toggleEpisodeFavorite(episodeKey: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        mediaCatalogDao.setEpisodeFavorite(episodeKey, favorite)
    }

    suspend fun setSeasonWatched(
        episodesInSeason: List<MediaEpisodeGroup>,
        watched: Boolean
    ) {
        for (episode in episodesInSeason) {
            if ((episode.progress?.isWatched == true) != watched) {
                setEpisodeWatched(episode, watched)
            }
        }
    }

    suspend fun setArtworkSelection(
        titleKey: String,
        kind: MediaArtworkKind,
        url: String?
    ) = withContext(Dispatchers.IO) {
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext
        val clean = url?.trim()?.takeIf { it.isNotEmpty() }
        mediaCatalogDao.updateTitleArtwork(
            titleKey = titleKey,
            posterUrl = if (kind == MediaArtworkKind.POSTER) clean else entity.posterUrl,
            backdropUrl = if (kind == MediaArtworkKind.BACKDROP) clean else entity.backdropUrl,
            bannerUrl = if (kind == MediaArtworkKind.BANNER) clean else entity.bannerUrl,
            logoUrl = if (kind == MediaArtworkKind.LOGO) clean else entity.logoUrl,
            thumbUrl = if (kind == MediaArtworkKind.THUMB) clean else entity.thumbUrl
        )
    }

    suspend fun setSeasonArtworkSelection(
        titleKey: String,
        seasonNumber: Int,
        kind: MediaArtworkKind,
        url: String?
    ) = withContext(Dispatchers.IO) {
        val entity = mediaCatalogDao.getTitleByKey(titleKey) ?: return@withContext
        val clean = url?.trim()?.takeIf { it.isNotEmpty() }
        val existingSeasons = parseSeasonsJson(entity.seasonsJson).toMutableList()
        val idx = existingSeasons.indexOfFirst { it.seasonNumber == seasonNumber }
        val base = if (idx >= 0) existingSeasons[idx] else MediaSeasonMetadata(seasonNumber = seasonNumber)
        val updatedArtworks = if (clean != null) {
            (listOf(MediaArtworkOption(kind, "Custom", clean)) + base.artworkOptions)
                .distinctBy { "${it.kind.wireValue}|${it.url}" }
        } else {
            base.artworkOptions
        }
        val updatedSeason = base.copy(
            posterUrl = if (kind == MediaArtworkKind.POSTER) clean else base.posterUrl,
            bannerUrl = if (kind == MediaArtworkKind.BANNER || kind == MediaArtworkKind.BACKDROP) clean else base.bannerUrl,
            artworkOptions = updatedArtworks
        )
        if (idx >= 0) existingSeasons[idx] = updatedSeason else existingSeasons.add(updatedSeason)
        mediaCatalogDao.upsertTitles(
            listOf(entity.copy(seasonsJson = catalogJson.encodeToString(existingSeasons.sortedBy { it.seasonNumber })))
        )
    }

    fun observeVideoLists(): Flow<List<VideoListSummary>> =
        mediaCatalogDao.observeVideoListsWithItems().map { relations ->
            relations.map { rel ->
                VideoListSummary(
                    listKey = rel.list.listKey,
                    name = rel.list.name,
                    mediaTypeScope = rel.list.mediaTypeScope,
                    titleKeys = rel.items.sortedByDescending { it.addedAt }.map { it.titleKey },
                    updatedAt = rel.list.updatedAt
                )
            }
        }

    suspend fun createVideoList(name: String, scope: String = "all"): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val listKey = "vlist_${now}_${name.trim().lowercase(Locale.ROOT).hashCode()}"
        mediaCatalogDao.upsertVideoList(
            VideoListEntity(
                listKey = listKey,
                name = name.trim(),
                mediaTypeScope = scope,
                createdAt = now,
                updatedAt = now
            )
        )
        listKey
    }

    suspend fun addTitleToList(listKey: String, titleKey: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        mediaCatalogDao.addTitleToVideoList(
            VideoListItemEntity(listKey = listKey, titleKey = titleKey, addedAt = now)
        )
    }

    suspend fun removeTitleFromList(listKey: String, titleKey: String) = withContext(Dispatchers.IO) {
        mediaCatalogDao.removeTitleFromVideoList(listKey, titleKey)
    }

    suspend fun deleteVideoList(listKey: String) = withContext(Dispatchers.IO) {
        mediaCatalogDao.clearVideoListItems(listKey)
        mediaCatalogDao.deleteVideoList(listKey)
    }

    suspend fun saveWatchProgress(
        episodeKey: String,
        titleKey: String,
        seasonNumber: Int,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        preferredVideoQuality: String? = null,
        preferredAudioLang: String? = null,
        preferredSubLang: String? = null
    ) = withContext(Dispatchers.IO) {
        val existing = mediaCatalogDao.getProgressForEpisode(episodeKey)
        val watched = (existing?.isWatched == true) ||
            (durationMs > 0L && positionMs.toFloat() / durationMs.toFloat() >= WATCHED_THRESHOLD_RATIO)
        mediaCatalogDao.upsertWatchProgress(
            MediaWatchProgressEntity(
                episodeKey = episodeKey,
                titleKey = titleKey,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                isWatched = watched,
                lastWatchedAt = System.currentTimeMillis(),
                preferredVideoQuality = preferredVideoQuality ?: existing?.preferredVideoQuality,
                preferredAudioLang = preferredAudioLang ?: existing?.preferredAudioLang,
                preferredSubLang = preferredSubLang ?: existing?.preferredSubLang
            )
        )
        val isExtra = mediaCatalogDao.getEpisodeByKey(episodeKey)?.isExtra == true
        if (watched && !isExtra && scrobbleCoordinator != null) {
            val title = mediaCatalogDao.getTitleByKey(titleKey)
            val mediaType = title?.let { VideoMediaType.fromWire(it.mediaType) }
            if (title != null && mediaType != null) {
                scrobbleCoordinator.enqueueScrobble(
                    MediaScrobbleEvent(
                        type = mediaType,
                        ids = MediaExternalIds(
                            tmdb = title.tmdbId,
                            imdb = title.imdbId,
                            anilist = title.anilistId,
                            mal = title.malId,
                            tvdb = title.tvdbId
                        ),
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        progressPercent = if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat() * 100f).coerceIn(0f, 100f)
                        } else {
                            100f
                        },
                        watchedAtEpochSec = System.currentTimeMillis() / 1000L,
                        isCompleted = true
                    )
                )
            }
        }
    }

    suspend fun setEpisodeWatched(
        episodeGroup: MediaEpisodeGroup,
        watched: Boolean
    ) = withContext(Dispatchers.IO) {
        val ep = episodeGroup.episode
        val existing = mediaCatalogDao.getProgressForEpisode(ep.episodeKey)
        val durationMs = existing?.durationMs?.takeIf { it > 0L }
            ?: ((episodeGroup.videoStreams.firstOrNull()?.durationSec ?: 0) * 1_000L)
        if (!watched) {
            mediaCatalogDao.upsertWatchProgress(
                MediaWatchProgressEntity(
                    episodeKey = ep.episodeKey,
                    titleKey = ep.titleKey,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    positionMs = 0L,
                    durationMs = durationMs,
                    isWatched = false,
                    lastWatchedAt = existing?.lastWatchedAt ?: 0L,
                    preferredVideoQuality = existing?.preferredVideoQuality,
                    preferredAudioLang = existing?.preferredAudioLang,
                    preferredSubLang = existing?.preferredSubLang
                )
            )
            return@withContext
        }

        val targetPos = durationMs.takeIf { it > 0L } ?: 1L
        saveWatchProgress(
            episodeKey = ep.episodeKey,
            titleKey = ep.titleKey,
            seasonNumber = ep.seasonNumber,
            episodeNumber = ep.episodeNumber,
            positionMs = targetPos,
            durationMs = durationMs.coerceAtLeast(targetPos)
        )
    }

    suspend fun resolvePlaybackBundle(
        episodeGroup: MediaEpisodeGroup,
        title: MediaTitleWithStreams
    ): ResolvedPlaybackBundle? = resolvePlaybackBundleSync(episodeGroup, title)

    private suspend fun ingestParsedStreams(
        parsedItems: List<Pair<com.hitarashi.multibox.core.model.media.ParsedMediaCaption, TelegramCatalogMediaMessage>>,
        existingLocalPaths: Map<Pair<Long, Long>, String?>
    ) {
        if (parsedItems.isEmpty()) return
        val existingTitles = mediaCatalogDao.getAllTitles()
        val existingByKey = existingTitles.associateBy { it.titleKey }
        val tokenToTitle = HashMap<String, MediaTitleEntity>()
        val titleMap = LinkedHashMap<String, MediaTitleEntity>()
        existingTitles.forEach { entity ->
            titleMap[entity.titleKey] = entity
            entity.lookupTokensCsv
                .split(TOKEN_DELIM)
                .filter { it.isNotBlank() }
                .forEach { token -> tokenToTitle[token] = entity }
        }

        val now = System.currentTimeMillis()
        val episodesToUpsert = LinkedHashMap<String, MediaEpisodeEntity>()
        val streamsToUpsert = ArrayList<TelegramMediaStreamEntity>(parsedItems.size)

        for ((parsed, msg) in parsedItems) {
            val tokens = parsed.ids.lookupTokens(parsed.type)
            val matchedEntity = tokens.firstNotNullOfOrNull { tokenToTitle[it] }
            val resolvedKey = matchedEntity?.titleKey ?: parsed.ids.canonicalTitleKey(parsed.type)

            val currentEntity = titleMap[resolvedKey] ?: matchedEntity
            val mergedIds = MediaExternalIds(
                tmdb = currentEntity?.tmdbId ?: parsed.ids.tmdb,
                imdb = currentEntity?.imdbId ?: parsed.ids.imdb,
                anilist = currentEntity?.anilistId ?: parsed.ids.anilist,
                mal = currentEntity?.malId ?: parsed.ids.mal,
                tvdb = currentEntity?.tvdbId ?: parsed.ids.tvdb
            )
            val allTokens = (tokens + currentEntity?.lookupTokensCsv
                .orEmpty()
                .split(TOKEN_DELIM)
                .filter { it.isNotBlank() })
                .distinct()

            val fallbackTitle = deriveFallbackTitle(msg.fileName, resolvedKey)
            val titleEntity = (currentEntity ?: MediaTitleEntity(
                titleKey = resolvedKey,
                mediaType = parsed.type.wireValue,
                title = fallbackTitle,
                updatedAt = now
            )).copy(
                tmdbId = mergedIds.tmdb,
                imdbId = mergedIds.imdb,
                anilistId = mergedIds.anilist,
                malId = mergedIds.mal,
                tvdbId = mergedIds.tvdb,
                lookupTokensCsv = allTokens.joinToString(TOKEN_DELIM, TOKEN_DELIM, TOKEN_DELIM),
                updatedAt = maxOf(currentEntity?.updatedAt ?: 0L, msg.dateEpochSec * 1_000L)
            )
            titleMap[resolvedKey] = titleEntity
            allTokens.forEach { tokenToTitle[it] = titleEntity }

            val episodeKey = parsed.episodeKey(resolvedKey)
            val existingEpisodesMap = mediaCatalogDao.getEpisodesForTitle(resolvedKey)
                .associateBy { it.episodeKey }
            val prevEpisode = episodesToUpsert[episodeKey] ?: existingEpisodesMap[episodeKey]
            val parsedExtra = parsed.extra
            val existingStill = prevEpisode?.stillUrl?.takeIf {
                !it.startsWith("/") || File(it).exists()
            }
            val extraStillUrl = existingStill ?: resolveExtraStillUrl(parsed, msg)
            episodesToUpsert[episodeKey] =
                when {
                    prevEpisode != null && parsedExtra != null -> prevEpisode.copy(
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = 0,
                        episodeTitle = parsedExtra.name,
                        stillUrl = extraStillUrl ?: prevEpisode.stillUrl,
                        isExtra = true,
                        extraCategory = parsedExtra.category.wireValue
                    )
                    prevEpisode != null -> prevEpisode
                    parsedExtra != null -> MediaEpisodeEntity(
                        episodeKey = episodeKey,
                        titleKey = resolvedKey,
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = 0,
                        episodeTitle = parsedExtra.name,
                        stillUrl = extraStillUrl,
                        isExtra = true,
                        extraCategory = parsedExtra.category.wireValue
                    )
                    else -> MediaEpisodeEntity(
                        episodeKey = episodeKey,
                        titleKey = resolvedKey,
                        seasonNumber = parsed.effectiveSeason,
                        episodeNumber = parsed.effectiveEpisode,
                        episodeTitle = when {
                            parsed.type == VideoMediaType.MOVIE && !parsed.edition.isNullOrBlank() ->
                                parsed.edition
                            parsed.type == VideoMediaType.MOVIE -> titleEntity.title
                            else -> "Episode ${parsed.effectiveEpisode}"
                        }
                    )
                }

            streamsToUpsert += TelegramMediaStreamEntity(
                episodeKey = episodeKey,
                titleKey = resolvedKey,
                mediaType = parsed.type.wireValue,
                seasonNumber = parsed.effectiveSeason,
                episodeNumber = parsed.effectiveEpisode,
                kind = parsed.kind.wireValue,
                lang = parsed.lang,
                fontTitle = parsed.group ?: parsed.title,
                telegramChatId = msg.chatId,
                telegramMessageId = msg.messageId,
                fileId = msg.fileId,
                uniqueFileId = msg.uniqueFileId,
                fileName = msg.fileName,
                mimeType = msg.mimeType,
                fileSizeBytes = msg.fileSizeBytes,
                durationSec = msg.durationSec,
                width = msg.width,
                height = msg.height,
                qualityLabel = deriveQualityLabel(parsed, msg.height, msg.fileName),
                segmentsJson = if (parsed.kind == MediaStreamKind.VIDEO) {
                    MediaSegment.encodeList(parsed.segments)
                } else {
                    ""
                },
                localPath = existingLocalPaths[msg.chatId to msg.messageId],
                dateEpochSec = msg.dateEpochSec
            )
        }

        mediaCatalogDao.upsertTitles(titleMap.values.toList())
        mediaCatalogDao.upsertEpisodes(episodesToUpsert.values.toList())
        mediaCatalogDao.upsertStreams(streamsToUpsert)
        val libraryChanged = titleMap.any { (key, updated) ->
            val prev = existingByKey[key]
            prev == null ||
                prev.tmdbId != updated.tmdbId ||
                prev.imdbId != updated.imdbId ||
                prev.tvdbId != updated.tvdbId ||
                prev.anilistId != updated.anilistId ||
                prev.malId != updated.malId
        }
        if (libraryChanged) {
            markCatalogChanged(now)
        }
    }

    private fun MediaTitleWithEpisodesRelation.toDomain(): MediaTitleWithStreams {
        val progressByEp = progress.associateBy { it.episodeKey }
        val streamsByEp = streams.groupBy { it.episodeKey }
        val epGroups = episodes
            .filter { ep -> streamsByEp[ep.episodeKey].orEmpty().isNotEmpty() }
            .map { ep ->
                val epStreams = streamsByEp[ep.episodeKey].orEmpty()
                MediaEpisodeGroup(
                    episode = ep,
                    videoStreams = epStreams.filter { it.kind == MediaStreamKind.VIDEO.wireValue },
                    audioStreams = epStreams
                        .filter { it.kind == MediaStreamKind.AUDIO.wireValue }
                        .sortedWith(
                            compareBy<TelegramMediaStreamEntity> { isCommentaryStream(it) }
                                .thenByDescending { it.fileSizeBytes }
                                .thenBy { it.telegramMessageId }
                        ),
                    subtitleStreams = epStreams
                        .filter { it.kind == MediaStreamKind.SUBTITLE.wireValue }
                        .sortedWith(
                            compareBy<TelegramMediaStreamEntity> { isCommentaryStream(it) }
                                .thenByDescending { it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true) }
                                .thenBy { isHearingImpairedLabel(it.qualityLabel) }
                                .thenBy { it.lang.orEmpty().lowercase() }
                                .thenBy { it.telegramMessageId }
                        ),
                    progress = progressByEp[ep.episodeKey]
                )
            }
        val (extraGroups, regularGroups) = epGroups.partition { it.episode.isExtra }
        val sortedExtras = extraGroups.sortedWith(
            compareBy<MediaEpisodeGroup> { it.episode.seasonNumber }
                .thenBy { it.episode.extraCategory.orEmpty() }
                .thenBy { it.episode.episodeTitle.orEmpty() }
        )
        val regularKeys = regularGroups.mapTo(HashSet()) { it.episode.episodeKey }
        return MediaTitleWithStreams(
            title = title,
            genres = parseGenresJson(title.genresJson),
            providerRatings = parseProviderRatingsJson(title.ratingsJson),
            artworkOptions = parseArtworkOptionsJson(title.artworkOptionsJson),
            seasonsMetadata = parseSeasonsJson(title.seasonsJson),
            episodes = regularGroups,
            extras = sortedExtras,
            latestProgress = progress.filter { it.episodeKey in regularKeys }.maxByOrNull { it.lastWatchedAt }
        )
    }

    private fun parseProviderRatingsJson(raw: String): List<MediaProviderRating> = runCatching {
        catalogJson.decodeFromString<List<MediaProviderRating>>(raw)
    }.getOrDefault(emptyList())

    private fun parseArtworkOptionsJson(raw: String): List<MediaArtworkOption> = runCatching {
        catalogJson.decodeFromString<List<MediaArtworkOption>>(raw)
    }.getOrDefault(emptyList())

    private fun parseSeasonsJson(raw: String): List<MediaSeasonMetadata> = runCatching {
        catalogJson.decodeFromString<List<MediaSeasonMetadata>>(raw)
    }.getOrDefault(emptyList())

    private fun parseGenresJson(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    suspend fun resolveNotificationSummary(
        chatId: Long,
        messageId: Long,
        rawCaption: String?,
        fileName: String?
    ): VideoPostNotificationSummary? = withContext(Dispatchers.IO) {
        val stream = mediaCatalogDao.getStreamsByMessages(chatId, listOf(messageId)).firstOrNull()
        val parsed = MediaStreamCaptionParser.parse(rawCaption)
        if (stream == null && parsed == null) return@withContext null

        val titleEntity = when {
            stream?.titleKey != null -> mediaCatalogDao.getTitleByKey(stream.titleKey)
            parsed != null -> {
                val tokens = parsed.ids.lookupTokens(parsed.type).toSet()
                mediaCatalogDao.getAllTitles().firstOrNull { entity ->
                    entity.lookupTokensCsv
                        .split(TOKEN_DELIM)
                        .any { it.isNotBlank() && it in tokens }
                }
            }
            else -> null
        }
        val resolvedTitleKey = stream?.titleKey ?: titleEntity?.titleKey
        val resolvedEpisodeKey = stream?.episodeKey ?: resolvedTitleKey?.let { parsed?.episodeKey(it) }
        val isMovie = (parsed?.type == VideoMediaType.MOVIE) ||
            (stream?.mediaType == VideoMediaType.MOVIE.wireValue)
        val season = stream?.seasonNumber ?: parsed?.effectiveSeason
        val episode = stream?.episodeNumber ?: parsed?.effectiveEpisode
        val episodeEntity = resolvedEpisodeKey?.let { mediaCatalogDao.getEpisodeByKey(it) }
        val isExtra = parsed?.isExtra == true || episodeEntity?.isExtra == true
        val extraCategoryLabel = parsed?.extra?.category?.displayLabel
            ?: MediaExtraCategory.fromWire(episodeEntity?.extraCategory)?.displayLabel
        val extraName = parsed?.extra?.name ?: episodeEntity?.episodeTitle
        val episodeTag = when {
            isExtra -> listOfNotNull(
                if (!isMovie && season != null && season > 0) "S%02d".format(Locale.ROOT, season) else null,
                extraCategoryLabel ?: "Extra",
                extraName
            ).joinToString(" · ")
            isMovie -> parsed?.edition ?: episodeEntity?.episodeTitle?.takeIf {
                it.isNotBlank() && !it.equals(titleEntity?.title, ignoreCase = true)
            }
            !isMovie && season != null && episode != null && (season > 0 || episode > 0) ->
                "S%02dE%02d".format(Locale.ROOT, season, episode)
            else -> null
        }
        val mediaName = titleEntity?.title?.takeIf { it.isNotBlank() }
            ?: cleanNotificationTitle(fileName, titleEntity?.titleKey)
        val notificationTitle = listOfNotNull(mediaName, episodeTag).joinToString(" · ")
            .ifBlank { episodeTag ?: "New media added" }

        val streamDetails = parsed?.let {
            deriveNotificationTrackSummary(it, stream?.height ?: 0, fileName.orEmpty())
        } ?: stream?.qualityLabel?.takeIf { it.isNotBlank() }
            ?: "New ${stream?.kind ?: "track"}"

        val segmentSummary = parsed?.segments
            ?.takeIf { parsed.kind == MediaStreamKind.VIDEO && it.isNotEmpty() }
            ?.joinToString(", ") { it.type.displayLabel }
        val body = listOfNotNull(streamDetails, segmentSummary).joinToString(" · ")

        VideoPostNotificationSummary(
            title = notificationTitle,
            body = body,
            largeIconUrl = titleEntity?.posterUrl ?: titleEntity?.thumbUrl ?: titleEntity?.backdropUrl,
            bigPictureUrl = titleEntity?.backdropUrl ?: titleEntity?.thumbUrl ?: titleEntity?.posterUrl,
            titleKey = resolvedTitleKey,
            episodeKey = resolvedEpisodeKey,
            isMovie = isMovie
        )
    }

    private fun cleanNotificationTitle(rawFileName: String?, titleKey: String?): String {
        val cleaned = rawFileName.orEmpty()
            .substringBeforeLast('.')
            .replace(Regex("""^\[[^\]]+]\s*"""), "")
            .replace(
                Regex(
                    """(?:[._\s-]+|\s*\()(?:S\d{1,2}E\d{1,3}|S\d{1,2}\b|(?:19|20)\d{2}\)?|2160p|1080p|720p).*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex(
                    """\s*\[(?:Featurette|Deleted Scene|Interview|Behind The Scenes|Trailer|Short|Gag Reel|Extra)\].*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace('_', ' ')
            .replace('.', ' ')
            .trim(' ', '-', '_')
        return cleaned.ifBlank { titleKey.orEmpty() }
    }

    private fun deriveNotificationTrackSummary(
        parsed: ParsedMediaCaption,
        height: Int,
        fileName: String
    ): String {
        val langFull = prettyLanguageName(parsed.lang)
        return when (parsed.kind) {
            MediaStreamKind.VIDEO -> deriveQualityLabel(parsed, height, fileName)
            MediaStreamKind.AUDIO -> {
                val codec = prettyCodecName(parsed.codec)
                    ?: fileName.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.isNotBlank() }
                val formatSpec = listOfNotNull(codec, parsed.channels).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(langFull, formatSpec, parsed.title, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { "Audio" }
            }
            MediaStreamKind.SUBTITLE -> {
                val langsList = (if (parsed.langs.isNotEmpty()) parsed.langs else listOfNotNull(parsed.lang))
                    .mapNotNull(::prettyLanguageName)
                    .distinct()
                val langsPart = langsList.takeIf { it.isNotEmpty() }?.joinToString(", ")
                val singleLang = langsList.size <= 1
                val subNames = parsed.subs.map { entry ->
                    if (singleLang) entry.substringAfter(": ", entry).trim() else entry.trim()
                }.filter { it.isNotBlank() }
                val subsSummary = when {
                    subNames.isNotEmpty() && subNames.size <= 3 -> subNames.joinToString(", ")
                    subNames.isNotEmpty() -> "${subNames.take(3).joinToString(", ")} (+${subNames.size - 3})"
                    else -> parsed.title?.takeUnless {
                        Regex("""\d+\s+subs,\s+\d+\s+fonts""", RegexOption.IGNORE_CASE).matches(it)
                    }
                }
                listOfNotNull(langsPart, subsSummary, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { deriveQualityLabel(parsed, height, fileName) }
            }
        }
    }

    private fun prettyLanguageName(code: String?): String? {
        val norm = code?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() && it != "und" }
            ?: return null
        return LANGUAGE_DISPLAY_NAMES[norm]
            ?: Locale.forLanguageTag(norm).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(norm, ignoreCase = true) }
            ?: norm.uppercase(Locale.ROOT)
    }

    private suspend fun resolveExtraStillUrl(
        parsed: ParsedMediaCaption,
        msg: TelegramCatalogMediaMessage
    ): String? {
        if (!parsed.isExtra || parsed.kind != MediaStreamKind.VIDEO) return null
        val thumbId = msg.thumbnailFileId?.takeIf { it > 0 } ?: return null
        // Old uploads attached portrait series posters (`cover.jpg`); only accept landscape scene frames.
        if (msg.thumbnailWidth <= 0 || msg.thumbnailWidth < msg.thumbnailHeight) return null
        return telegramGateway.downloadMessageThumbnail(msg.chatId, msg.messageId, thumbId)
    }

    private fun deriveFallbackTitle(fileName: String, titleKey: String): String {
        val base = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        return base.takeIf { it.isNotBlank() } ?: titleKey
    }

    private fun deriveQualityLabel(
        parsed: ParsedMediaCaption,
        height: Int,
        fileName: String
    ): String {
        val langTag = parsed.lang?.takeUnless { it == "und" }?.uppercase(Locale.ROOT)
        return when (parsed.kind) {
            MediaStreamKind.VIDEO -> {
                val res = parsed.res?.takeIf { it.isNotBlank() } ?: when {
                    height >= 2000 || fileName.contains("2160p", ignoreCase = true) -> "2160p"
                    height >= 1400 || fileName.contains("1440p", ignoreCase = true) -> "1440p"
                    height >= 1000 || fileName.contains("1080p", ignoreCase = true) -> "1080p"
                    height >= 700 || fileName.contains("720p", ignoreCase = true) -> "720p"
                    height > 0 -> "${height}p"
                    else -> "Video"
                }
                val codec = prettyCodecName(parsed.codec) ?: when {
                    fileName.contains("hevc", true) || fileName.contains("x265", true) -> "HEVC"
                    fileName.contains("av1", true) -> "AV1"
                    fileName.contains("x264", true) || fileName.contains("h264", true) -> "H.264"
                    else -> null
                }
                val bitSuffix = parsed.bitDepth?.takeIf { it >= 10 }?.let { "${it}-bit" }
                val techSpec = listOfNotNull(codec, bitSuffix, parsed.hdr).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(res, techSpec, parsed.group).joinToString(" · ")
            }
            MediaStreamKind.AUDIO -> {
                val codec = prettyCodecName(parsed.codec)
                    ?: fileName.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.isNotBlank() }
                val formatSpec = listOfNotNull(codec, parsed.channels).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(langTag, formatSpec, parsed.title, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { "Audio" }
            }
            MediaStreamKind.SUBTITLE -> {
                val langsList = (if (parsed.langs.isNotEmpty()) parsed.langs else listOfNotNull(parsed.lang))
                    .map { it.uppercase(Locale.ROOT) }
                    .distinct()
                    .takeUnless { it.singleOrNull() == "UND" }
                    .orEmpty()
                val langsPart = langsList.takeIf { it.isNotEmpty() }?.joinToString(", ")

                val singleLang = langsList.size <= 1
                val subNames = parsed.subs.map { entry ->
                    val stripped = if (singleLang) entry.substringAfter(": ", entry) else entry
                    stripped.trim()
                }.filter { it.isNotBlank() }

                val subsSummary = when {
                    subNames.isNotEmpty() && subNames.size <= 3 -> subNames.joinToString(", ")
                    subNames.isNotEmpty() -> {
                        val extra = subNames.size - 3
                        "${subNames.take(3).joinToString(", ")} (+$extra)"
                    }
                    else -> parsed.title?.takeUnless {
                        Regex("""\d+\s+subs,\s+\d+\s+fonts""", RegexOption.IGNORE_CASE).matches(it)
                    }
                }
                listOfNotNull(langsPart, subsSummary, parsed.group).distinct().joinToString(" · ").ifBlank {
                    val ext = fileName.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.isNotBlank() }
                    listOfNotNull(langTag, ext).joinToString(" ").ifBlank { "Subtitles" }
                }
            }
        }
    }

    private fun prettyCodecName(rawCodec: String?): String? {
        return when (rawCodec?.trim()?.lowercase(Locale.ROOT)) {
            null, "" -> null
            "hevc", "h265", "x265" -> "HEVC"
            "h264", "avc", "x264" -> "H.264"
            "av1" -> "AV1"
            "vp9" -> "VP9"
            "opus" -> "Opus"
            "aac" -> "AAC"
            "eac3" -> "DDP"
            "ac3" -> "AC3"
            "truehd", "mlp" -> "TrueHD"
            "dts", "dca" -> "DTS"
            "flac" -> "FLAC"
            "vorbis" -> "Vorbis"
            "subrip", "srt" -> "SRT"
            "ass", "ssa" -> "ASS"
            "mks" -> "MKS"
            else -> rawCodec.trim().uppercase(Locale.ROOT)
        }
    }

    fun observeCredits(titleKey: String, scopeKey: String): Flow<MediaCreditsBundle?> =
        combine(
            mediaCatalogDao.observeCreditsCache(titleKey, scopeKey),
            onlinePreviewCreditsFlow
        ) { cached, previewMap ->
            cached?.bundleJson?.let(MediaCreditsBundle::decode)
                ?: previewMap["$titleKey|$scopeKey"]
        }

    suspend fun ensureCreditsLoaded(
        titleKey: String,
        scopeKey: String,
        forceRefresh: Boolean = false
    ): MediaCreditsBundle? = withContext(Dispatchers.IO) {
        if (titleKey.isBlank() || scopeKey.isBlank()) return@withContext null
        val cached = mediaCatalogDao.getCreditsCache(titleKey, scopeKey)
        val cachedBundle = cached?.bundleJson?.let(MediaCreditsBundle::decode)
        val previewCacheKey = "$titleKey|$scopeKey"
        val previewCached = onlinePreviewCreditsFlow.value[previewCacheKey]
        val now = System.currentTimeMillis()
        val isFresh = cached != null && cachedBundle != null && (now - cached.fetchedAt) < CREDITS_CACHE_TTL_MS
        if (!forceRefresh && (isFresh || previewCached != null)) {
            return@withContext cachedBundle ?: previewCached
        }
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) {
            return@withContext cachedBundle ?: previewCached
        }
        val titleEntity = mediaCatalogDao.getTitleByKey(titleKey)
        val previewTitle = onlinePreviewTitlesFlow.value[titleKey]?.title
        val effectiveEntity = titleEntity ?: previewTitle ?: return@withContext cachedBundle ?: previewCached
        val type = VideoMediaType.fromWire(effectiveEntity.mediaType) ?: return@withContext cachedBundle ?: previewCached
        val ids = MediaExternalIds(
            tmdb = effectiveEntity.tmdbId,
            imdb = effectiveEntity.imdbId,
            anilist = effectiveEntity.anilistId,
            mal = effectiveEntity.malId,
            tvdb = effectiveEntity.tvdbId
        )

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
                onlinePreviewCreditsFlow.update { it + (previewCacheKey to resolved) }
            }
            return@withContext resolved
        }
        cachedBundle ?: previewCached
    }

    suspend fun ensurePersonProfileLoaded(
        personKey: String,
        idsHint: MediaPersonIds? = null,
        forceRefresh: Boolean = false
    ): PersonProfile? = withContext(Dispatchers.IO) {
        if (personKey.isBlank()) return@withContext null
        val cachedEntry = getOrLoadCachedPersonProfile(personKey)
        val cachedProfile = cachedEntry?.rawProfile
        val now = System.currentTimeMillis()
        val latestTitleUpdateMs = mediaCatalogDao.getLatestTitleUpdatedAt() ?: 0L
        val latestCatalogTouchMs = maxOf(lastCatalogChangeAtMs.get(), latestTitleUpdateMs)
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
    ): PersonProfile? = withContext(Dispatchers.IO) {
        val rawProfile = ensurePersonProfileLoaded(
            personKey = personKey,
            idsHint = idsHint,
            forceRefresh = forceRefresh
        ) ?: return@withContext null
        matchPersonProfileAgainstLibrary(rawProfile)
    }

    private suspend fun getOrLoadCachedPersonProfile(personKey: String): CachedPersonProfile? {
        synchronized(personCacheLock) {
            personProfileMemoryCache[personKey]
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
        synchronized(personCacheLock) {
            val entry = CachedPersonProfile(rawProfile = profile, fetchedAt = fetchedAt)
            personProfileMemoryCache[personKey] = entry
            if (profile.personKey != personKey) {
                personProfileMemoryCache[profile.personKey] = entry
            }
        }
    }

    private fun markCatalogChanged(timestampMs: Long = System.currentTimeMillis()) {
        lastCatalogChangeAtMs.updateAndGet { prev -> maxOf(prev, timestampMs) }
    }

    suspend fun matchPersonProfileAgainstLibrary(
        profile: PersonProfile,
        libraryTitles: List<MediaTitleEntity>? = null
    ): PersonProfile = withContext(Dispatchers.IO) {
        val titles = libraryTitles ?: mediaCatalogDao.getAllTitles()
        latestLibraryTitlesSnapshot = titles
        matchProfileWithTitles(profile, titles)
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
        val creditImdb = creditIds.imdb?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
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
        private const val PERSON_CACHE_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MAX_IN_MEMORY_PERSON_PROFILES = 48
        private val EPISODE_SCOPE_REGEX = Regex("""^episode:s(\d+)e(\d+)$""")
        private const val TOKEN_DELIM = "|"
        private const val WATCHED_THRESHOLD_RATIO = 0.90f
        const val SUB_OFF_SENTINEL = "off"
        private const val TRACK_PREFIX = "track:"
        private val catalogJson = Json { ignoreUnknownKeys = true }

        fun trackPreferenceKey(stream: TelegramMediaStreamEntity): String {
            return "$TRACK_PREFIX${stream.telegramMessageId}|${stream.lang.orEmpty()}|${stream.qualityLabel}"
        }

        fun formatAudioChipLabel(stream: TelegramMediaStreamEntity): String {
            val parts = stream.qualityLabel.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 3 && parts[2].startsWith(parts[1], ignoreCase = true)) {
                return (listOf(parts[0]) + parts.drop(2)).joinToString(" · ")
            }
            return stream.qualityLabel
        }

        fun formatSubtitleChipLabel(stream: TelegramMediaStreamEntity): String {
            val packGroup = stream.fontTitle?.takeIf {
                it.isNotBlank() && !it.contains("subs,", ignoreCase = true)
            }
            return if (packGroup != null && !stream.qualityLabel.contains(packGroup, ignoreCase = true)) {
                "$packGroup · ${stream.qualityLabel}"
            } else {
                stream.qualityLabel
            }
        }

        /** Human-readable binary file size matching Telegram's MiB/GiB display (e.g. `2.62 GB`, `145 MB`). */
        fun formatStreamFileSize(bytes: Long): String? {
            if (bytes <= 0L) return null
            val kib = 1024.0
            val mib = kib * 1024.0
            val gib = mib * 1024.0
            return when {
                bytes >= gib -> String.format(Locale.US, "%.2f GB", bytes / gib)
                bytes >= 100.0 * mib -> String.format(Locale.US, "%.0f MB", bytes / mib)
                bytes >= mib -> String.format(Locale.US, "%.1f MB", bytes / mib)
                bytes >= kib -> String.format(Locale.US, "%.0f KB", bytes / kib)
                else -> "$bytes B"
            }
        }

        private fun estimateBitrateLabel(bytes: Long, durationSec: Int): String? {
            if (bytes <= 0L || durationSec <= 0) return null
            val bps = (bytes * 8.0) / durationSec
            return when {
                bps >= 1_000_000.0 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
                bps >= 1_000.0 -> String.format(Locale.US, "%.0f kbps", bps / 1_000.0)
                else -> null
            }
        }

        fun presentVideoStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
            val parts = stream.qualityLabel.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
            val resolutionPart = parts.firstOrNull { Regex("""\d{3,4}p|4k|uhd""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                ?: stream.height.takeIf { it > 0 }?.let { "${it}p" }
            val remaining = parts.filter { it != resolutionPart }
            val primaryParts = buildList {
                resolutionPart?.let(::add)
                if (remaining.isNotEmpty()) {
                    add(remaining.first())
                } else if (resolutionPart == null) {
                    add(stream.qualityLabel.ifBlank { "Video" })
                }
            }
            val groupParts = remaining.drop(1)
            val supporting = buildList {
                groupParts.forEach(::add)
                if (stream.width > 0 && stream.height > 0) {
                    add("${stream.width}×${stream.height}")
                }
                estimateBitrateLabel(stream.fileSizeBytes, stream.durationSec)?.let(::add)
            }.joinToString(" • ").takeIf { it.isNotEmpty() }

            return StreamTrackPresentation(
                primaryLabel = primaryParts.joinToString(" · "),
                supportingText = supporting,
                sizeLabel = formatStreamFileSize(stream.fileSizeBytes)
            )
        }

        fun presentAudioStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
            val label = formatAudioChipLabel(stream)
            val isCommentary = isCommentaryStream(stream)
            val langHint = stream.lang
                ?.trim()
                ?.uppercase(Locale.ENGLISH)
                ?.takeIf { code -> code.isNotEmpty() && code != "UND" && !label.contains(code, ignoreCase = true) }
            val bitrate = estimateBitrateLabel(stream.fileSizeBytes, stream.durationSec)
            val supporting = buildList {
                if (isCommentary) add("Commentary track")
                langHint?.let(::add)
                bitrate?.let(::add)
            }.joinToString(" • ").takeIf { it.isNotEmpty() }

            return StreamTrackPresentation(
                primaryLabel = label,
                supportingText = supporting,
                sizeLabel = formatStreamFileSize(stream.fileSizeBytes),
                isSecondary = isCommentary
            )
        }

        fun presentSubtitleStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
            val label = formatSubtitleChipLabel(stream)
            val isCommentary = isCommentaryStream(stream)
            val isForced = stream.qualityLabel.contains("forced", ignoreCase = true) ||
                stream.fileName.contains("forced", ignoreCase = true)
            val isSdh = isHearingImpairedLabel(stream.qualityLabel) || isHearingImpairedLabel(stream.fontTitle)
            val langHint = stream.lang
                ?.trim()
                ?.uppercase(Locale.ENGLISH)
                ?.takeIf { code -> code.isNotEmpty() && code != "UND" && !label.contains(code, ignoreCase = true) }
            val supporting = buildList {
                if (isCommentary) add("Commentary")
                if (isForced) add("Forced")
                if (isSdh && !label.contains("SDH", ignoreCase = true)) add("SDH")
                langHint?.let(::add)
            }.joinToString(" • ").takeIf { it.isNotEmpty() }

            return StreamTrackPresentation(
                primaryLabel = label,
                supportingText = supporting,
                sizeLabel = formatStreamFileSize(stream.fileSizeBytes),
                isSecondary = isCommentary
            )
        }

        fun formatWatchCtaSubtitle(
            bundle: ResolvedPlaybackBundle,
            runtimeMinutes: Int?,
            remainingMinutes: Long?,
            hasResume: Boolean
        ): String {
            return buildList {
                if (hasResume && remainingMinutes != null && remainingMinutes > 0L) {
                    add("${remainingMinutes}m left")
                } else {
                    runtimeMinutes?.let { add("${it}m") }
                }
                val videoSpec = presentVideoStream(bundle.videoStream)
                val qualityText = listOfNotNull(videoSpec.primaryLabel, videoSpec.sizeLabel)
                    .joinToString(" • ")
                    .takeIf { it.isNotBlank() }
                qualityText?.let(::add)
                bundle.audioStream?.lang?.let { add(it.uppercase(Locale.ENGLISH)) }
                bundle.subtitleStream?.lang?.let { add("SUB:${it.uppercase(Locale.ENGLISH)}") }
            }.joinToString(" · ")
        }

        fun resolvePlaybackBundleSync(
            episodeGroup: MediaEpisodeGroup,
            title: MediaTitleWithStreams
        ): ResolvedPlaybackBundle? {
            val videos = episodeGroup.videoStreams
            if (videos.isEmpty()) return null
            val stickyPrefs = episodeGroup.progress ?: title.latestProgress

            val chosenVideo = stickyPrefs?.preferredVideoQuality?.let { prefQuality ->
                videos.firstOrNull { it.qualityLabel.equals(prefQuality, ignoreCase = true) }
            } ?: videos.maxWithOrNull(compareBy<TelegramMediaStreamEntity> { it.height }.thenBy { it.fileSizeBytes })
                ?: videos.first()

            val chosenAudio = stickyPrefs?.preferredAudioLang?.let { prefAudio ->
                matchPreferredStream(episodeGroup.audioStreams, prefAudio)
            } ?: episodeGroup.audioStreams.firstOrNull { !isCommentaryStream(it) }
                ?: episodeGroup.audioStreams.firstOrNull()

            val chosenSub = stickyPrefs?.preferredSubLang?.let { prefSub ->
                if (prefSub == SUB_OFF_SENTINEL) null
                else matchPreferredStream(episodeGroup.subtitleStreams, prefSub)
            } ?: episodeGroup.subtitleStreams.firstOrNull {
                (it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true)) &&
                    !isCommentaryStream(it)
            } ?: episodeGroup.subtitleStreams.firstOrNull {
                it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true)
            } ?: episodeGroup.subtitleStreams.firstOrNull { !isCommentaryStream(it) }
                ?: episodeGroup.subtitleStreams.firstOrNull()

            return ResolvedPlaybackBundle(
                episodeKey = episodeGroup.episode.episodeKey,
                videoStream = chosenVideo,
                audioStream = chosenAudio,
                subtitleStream = chosenSub
            )
        }

        private fun matchPreferredStream(
            streams: List<TelegramMediaStreamEntity>,
            pref: String
        ): TelegramMediaStreamEntity? {
            if (streams.isEmpty()) return null
            if (pref.startsWith(TRACK_PREFIX)) {
                val parts = pref.removePrefix(TRACK_PREFIX).split("|", limit = 3)
                val msgId = parts.getOrNull(0)?.toLongOrNull()
                val prefLang = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                val prefLabel = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                val prefIsCommentary = prefLabel?.let(::isCommentaryLabel) == true
                return msgId?.let { id -> streams.firstOrNull { it.telegramMessageId == id } }
                    ?: prefLabel?.let { lbl -> streams.firstOrNull { it.qualityLabel.equals(lbl, ignoreCase = true) } }
                    ?: prefLang?.let { lang ->
                        streams.firstOrNull {
                            it.lang.equals(lang, ignoreCase = true) && isCommentaryStream(it) == prefIsCommentary
                        } ?: streams.firstOrNull { it.lang.equals(lang, ignoreCase = true) }
                    }
            }
            if (pref.startsWith("msg:")) {
                val msgId = pref.removePrefix("msg:").toLongOrNull()
                return streams.firstOrNull { it.telegramMessageId == msgId }
            }
            return streams.firstOrNull { it.qualityLabel.equals(pref, ignoreCase = true) }
                ?: streams.firstOrNull { it.lang.equals(pref, ignoreCase = true) && !isCommentaryStream(it) }
                ?: streams.firstOrNull { it.lang.equals(pref, ignoreCase = true) }
        }

        internal fun isCommentaryStream(stream: TelegramMediaStreamEntity): Boolean =
            isCommentaryLabel(stream.qualityLabel) || isCommentaryLabel(stream.fontTitle)

        private fun isCommentaryLabel(label: String?): Boolean =
            label?.contains("commentary", ignoreCase = true) == true

        private fun isHearingImpairedLabel(label: String?): Boolean =
            label?.let {
                it.contains("SDH", ignoreCase = true) ||
                    it.contains("(HI)", ignoreCase = true) ||
                    it.contains("Hearing", ignoreCase = true)
            } == true
        private val LANGUAGE_DISPLAY_NAMES = mapOf(
            "jpn" to "Japanese", "ja" to "Japanese",
            "eng" to "English", "en" to "English", "enm" to "English",
            "spa" to "Spanish", "es" to "Spanish",
            "por" to "Portuguese", "pt" to "Portuguese",
            "fra" to "French", "fre" to "French", "fr" to "French",
            "deu" to "German", "ger" to "German", "de" to "German",
            "ita" to "Italian", "it" to "Italian",
            "rus" to "Russian", "ru" to "Russian",
            "ara" to "Arabic", "ar" to "Arabic",
            "kor" to "Korean", "ko" to "Korean",
            "zho" to "Chinese", "chi" to "Chinese", "zh" to "Chinese",
            "ben" to "Bengali", "bn" to "Bengali",
            "hin" to "Hindi", "hi" to "Hindi"
        )
    }
}
