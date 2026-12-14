package com.hitarashi.multibox.data.applemusic

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCatalogSearchResults
import com.hitarashi.multibox.core.model.applemusic.AppleMusicChartsResult
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCuratorDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicGenre
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicStationDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.AppleAlbumEntity
import com.hitarashi.multibox.data.database.AppleArtistEntity
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.ApplePlaylistEntity
import com.hitarashi.multibox.data.database.ApplePlaylistTrackEntity
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.LocalPlaylistDao
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.PlaylistEntity
import com.hitarashi.multibox.data.database.SongArtistCrossRef
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.database.SourceType
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
import com.hitarashi.multibox.data.database.decodeStringListJson
import com.hitarashi.multibox.data.database.serializeArtistRefs
import com.hitarashi.multibox.data.database.toDomainModel
import com.hitarashi.multibox.data.database.toEntity
import com.hitarashi.multibox.data.database.toSong
import com.hitarashi.multibox.data.model.ArtistRef
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramPageScanOutcome
import com.hitarashi.multibox.utils.BoundedLruCache
import com.hitarashi.multibox.utils.DEFAULT_WORD_DELIMITERS
import com.hitarashi.multibox.utils.MultiboxDirectories
import com.hitarashi.multibox.utils.PlatformLock
import com.hitarashi.multibox.utils.platformIoDispatcher
import com.hitarashi.multibox.utils.splitArtistsByDelimiters
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

data class CatalogSyncReport(
    val scannedMessages: Int,
    val parsedVariants: Int,
    val cachedHits: Int,
    val fetchedFromApple: Int,
    val unresolvedTrackIds: Int,
    val removedVariants: Int = 0
)

data class MusicPostNotificationSummary(
    val title: String,
    val body: String,
    val artworkUrl: String?,
    val songId: String? = null,
    val albumId: Long? = null
)

data class AppleAlbumDetailBundle(
    val appleAlbum: AppleMusicAlbumSummary,
    val artists: List<AppleMusicArtistSummary>,
    val tracks: List<AppleMusicTrackMetadata>,
    val projectionAlbumId: Long,
    val ownedTrackToSongId: Map<String, Long>
)

data class AppleArtistDetailBundle(
    val detail: AppleMusicArtistDetail,
    val projectionArtistId: Long,
    val ownedTrackToSongId: Map<String, Long>,
    val ownedAlbumIds: Set<String>
)

data class ApplePlaylistDetailBundle(
    val detail: AppleMusicPlaylistDetail,
    val ownedTrackToSongId: Map<String, Long>,
    val isImported: Boolean,
    val localPlaylistId: String
)

data class ApplePlaylistImportResult(
    val localPlaylistId: String,
    val matchedCount: Int,
    val totalCount: Int
)

class AppleCatalogRepository internal constructor(
    private val telegramChannelFeedGateway: TelegramChannelFeedGateway,
    private val appleMusicScraper: AppleMusicCatalogClient,
    private val appleCatalogDao: AppleCatalogDao,
    private val musicDao: MusicDao,
    private val tokenStore: AppleMusicTokenStore,
    private val codecSupport: PlatformAudioCodecSupport,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val deleteOfflineFile: (String?) -> Boolean,
    private val localFileExists: (String) -> Boolean,
    private val localPlaylistDao: LocalPlaylistDao? = null
) {
    constructor(
        telegramChannelFeedGateway: TelegramChannelFeedGateway,
        appleMusicScraper: AppleMusicCatalogClient,
        appleCatalogDao: AppleCatalogDao,
        musicDao: MusicDao,
        tokenStore: AppleMusicTokenStore,
        codecSupport: PlatformAudioCodecSupport,
        userPreferencesRepository: UserPreferencesRepository,
        localPlaylistDao: LocalPlaylistDao
    ) : this(
        telegramChannelFeedGateway = telegramChannelFeedGateway,
        appleMusicScraper = appleMusicScraper,
        appleCatalogDao = appleCatalogDao,
        musicDao = musicDao,
        tokenStore = tokenStore,
        codecSupport = codecSupport,
        userPreferencesRepository = userPreferencesRepository,
        deleteOfflineFile = MultiboxDirectories::deleteManagedAudioFile,
        localFileExists = { path -> FileSystem.SYSTEM.exists(path.toPath()) },
        localPlaylistDao = localPlaylistDao
    )

    private val log = Logger.withTag("AppleCatalogRepo")
    private val syncMutex = Mutex()
    private val memoryCacheLock = PlatformLock()
    private val backfillAttemptedIds = HashSet<String>()
    private val artistHydrationAttemptedTrackIds = HashSet<String>()
    private val onDemandMutex = Mutex()
    private val inFlightOnDemandTrackIds = HashSet<String>()
    private val onDemandCooldownUntilMs = HashMap<String, Long>()
    private val artistDetailMemoryCache = BoundedLruCache<String, AppleMusicArtistDetail>(DETAIL_MEMORY_CACHE_CAPACITY)
    private val albumDetailMemoryCache = BoundedLruCache<String, AppleMusicAlbumDetail>(DETAIL_MEMORY_CACHE_CAPACITY)
    private val playlistDetailMemoryCache = BoundedLruCache<String, AppleMusicPlaylistDetail>(DETAIL_MEMORY_CACHE_CAPACITY)
    private val curatorDetailMemoryCache = BoundedLruCache<String, AppleMusicCuratorDetail>(DETAIL_MEMORY_CACHE_CAPACITY)
    private val inFlightRequestsMutex = Mutex()
    private val inFlightRequests = HashMap<String, CompletableDeferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> coalesceRequest(
        key: String,
        block: suspend () -> T?
    ): T? {
        while (true) {
            val existing: CompletableDeferred<Any?>?
            val owned: CompletableDeferred<Any?>?
            inFlightRequestsMutex.withLock {
                val active = inFlightRequests[key]
                if (active != null && active.isActive) {
                    existing = active
                    owned = null
                } else {
                    existing = null
                    owned = CompletableDeferred<Any?>().also { inFlightRequests[key] = it }
                }
            }
            if (existing != null) {
                return runCatching { existing.await() as T? }.getOrNull()
            }
            val deferred = checkNotNull(owned)
            return try {
                val result = block()
                deferred.complete(result)
                result
            } catch (t: Throwable) {
                deferred.completeExceptionally(t)
                throw t
            } finally {
                inFlightRequestsMutex.withLock {
                    if (inFlightRequests[key] === deferred) {
                        inFlightRequests.remove(key)
                    }
                }
            }
        }
    }

    suspend fun resolvePlaylistDetail(
        playlistId: String,
        preferredStorefront: String? = null,
        forceRefresh: Boolean = false
    ): ApplePlaylistDetailBundle? = withContext(platformIoDispatcher) {
        val cleanedId = playlistId.trim().removePrefix(APPLE_ROUTE_PREFIX)
        if (cleanedId.isBlank()) return@withContext null

        val detail = if (!forceRefresh) {
            playlistDetailMemoryCache[cleanedId]
        } else {
            null
        } ?: coalesceRequest("playlist:$cleanedId") {
            runCatching {
                appleMusicScraper.fetchPlaylistDetail(cleanedId, preferredStorefront)
            }.getOrNull()?.also { fetched ->
                playlistDetailMemoryCache.put(cleanedId, fetched)
            }
        } ?: return@withContext null

        val matcher = buildOwnedLibraryMatcher()
        val matched = LinkedHashMap<String, Long>()
        detail.tracks.forEach { track ->
            matcher.matchTrack(
                appleTrackId = track.trackId,
                isrc = track.isrc,
                title = track.title,
                artistName = track.artistName
            )?.let { songId -> matched[track.trackId] = songId }
        }
        val localPlaylistId = "$APPLE_PLAYLIST_LOCAL_PREFIX${detail.playlist.playlistId}"
        val imported = localPlaylistDao?.getPlaylistById(localPlaylistId) != null

        ApplePlaylistDetailBundle(
            detail = detail,
            ownedTrackToSongId = matched,
            isImported = imported,
            localPlaylistId = localPlaylistId
        )
    }

    suspend fun importApplePlaylist(
        detail: AppleMusicPlaylistDetail
    ): ApplePlaylistImportResult = withContext(platformIoDispatcher) {
        val dao = localPlaylistDao
            ?: throw IllegalStateException("LocalPlaylistDao is unavailable for playlist import")
        val appleId = detail.playlist.playlistId
        val localPlaylistId = "$APPLE_PLAYLIST_LOCAL_PREFIX$appleId"
        val nowMs = Clock.System.now().toEpochMilliseconds()
        val existingPlaylist = dao.getPlaylistById(localPlaylistId)

        dao.upsertPlaylist(
            PlaylistEntity(
                id = localPlaylistId,
                name = detail.playlist.name,
                createdAt = existingPlaylist?.createdAt ?: nowMs,
                lastModified = nowMs,
                isQueueGenerated = false,
                coverImageUri = detail.playlist.artworkUrl(900),
                source = APPLE_PLAYLIST_SOURCE
            )
        )

        val playlistEntity = ApplePlaylistEntity(
            applePlaylistId = appleId,
            localPlaylistId = localPlaylistId,
            name = detail.playlist.name,
            curatorName = detail.playlist.curatorName ?: detail.curator?.name,
            curatorId = detail.playlist.curatorId ?: detail.curator?.curatorId,
            artworkUrlTemplate = detail.playlist.artworkUrlTemplate,
            description = detail.playlist.descriptionStandard ?: detail.playlist.descriptionShort,
            storefront = detail.playlist.storefront,
            lastSyncedAt = nowMs
        )
        val trackEntities = detail.tracks.mapIndexed { index, track ->
            ApplePlaylistTrackEntity(
                applePlaylistId = appleId,
                sortOrder = index,
                appleTrackId = track.trackId,
                title = track.title,
                artistName = track.artistName,
                albumName = track.albumName,
                albumCatalogId = track.albumCatalogId,
                composerName = track.composerName,
                workName = track.workName,
                movementName = track.movementName,
                isrc = track.isrc,
                artworkUrlTemplate = track.artworkUrlTemplate,
                durationMs = track.durationMs,
                contentRating = track.contentRating
            )
        }
        appleCatalogDao.replaceApplePlaylistWithTracks(playlistEntity, trackEntities)

        val matcher = buildOwnedLibraryMatcher()
        val matchedSongIds = trackEntities.mapNotNull { entry ->
            matcher.matchTrack(
                appleTrackId = entry.appleTrackId,
                isrc = entry.isrc,
                title = entry.title,
                artistName = entry.artistName
            )?.toString()
        }.distinct()
        dao.replacePlaylistSongs(localPlaylistId, matchedSongIds)

        ApplePlaylistImportResult(
            localPlaylistId = localPlaylistId,
            matchedCount = matchedSongIds.size,
            totalCount = trackEntities.size
        )
    }

    suspend fun refreshImportedApplePlaylist(localPlaylistId: String): ApplePlaylistImportResult? =
        withContext(platformIoDispatcher) {
            val applePlaylist = appleCatalogDao.getApplePlaylistByLocalId(localPlaylistId) ?: return@withContext null
            val detail = appleMusicScraper.fetchPlaylistDetail(
                playlistId = applePlaylist.applePlaylistId,
                preferredStorefront = applePlaylist.storefront
            ) ?: return@withContext null
            playlistDetailMemoryCache.put(applePlaylist.applePlaylistId, detail)
            importApplePlaylist(detail)
        }

    fun observeImportedApplePlaylistTracks(localPlaylistId: String): Flow<List<ApplePlaylistTrackEntity>> =
        appleCatalogDao.observeApplePlaylistByLocalId(localPlaylistId)
            .combine(observeOwnedTrackIds()) { pl, _ -> pl }
            .let { flow ->
                kotlinx.coroutines.flow.flow {
                    flow.collect { pl ->
                        if (pl == null) emit(emptyList())
                        else emit(appleCatalogDao.getApplePlaylistTracks(pl.applePlaylistId))
                    }
                }
            }

    suspend fun getImportedApplePlaylistMetadata(
        localPlaylistId: String
    ): Pair<ApplePlaylistEntity, List<ApplePlaylistTrackEntity>>? = withContext(platformIoDispatcher) {
        val pl = appleCatalogDao.getApplePlaylistByLocalId(localPlaylistId) ?: return@withContext null
        val tracks = appleCatalogDao.getApplePlaylistTracks(pl.applePlaylistId)
        pl to tracks
    }

    suspend fun resolveCuratorDetail(
        curatorId: String,
        preferredStorefront: String? = null
    ): AppleMusicCuratorDetail? = withContext(platformIoDispatcher) {
        val cleaned = curatorId.trim().removePrefix(APPLE_ROUTE_PREFIX)
        if (cleaned.isBlank()) return@withContext null
        curatorDetailMemoryCache[cleaned] ?: coalesceRequest("curator:$cleaned") {
            runCatching {
                appleMusicScraper.fetchCuratorDetail(cleaned, preferredStorefront)
            }.getOrNull()?.also { fetched ->
                curatorDetailMemoryCache.put(cleaned, fetched)
            }
        }
    }

    suspend fun resolveCharts(
        genreId: String? = null,
        limit: Int = 25,
        preferredStorefront: String? = null
    ): AppleMusicChartsResult = withContext(platformIoDispatcher) {
        appleMusicScraper.fetchCharts(
            genreId = genreId,
            limit = limit,
            preferredStorefront = preferredStorefront
        )
    }

    suspend fun resolveGenres(
        preferredStorefront: String? = null
    ): List<AppleMusicGenre> = withContext(platformIoDispatcher) {
        appleMusicScraper.fetchGenres(preferredStorefront = preferredStorefront)
    }

    suspend fun resolveStationDetail(
        stationId: String,
        preferredStorefront: String? = null
    ): AppleMusicStationDetail? = withContext(platformIoDispatcher) {
        appleMusicScraper.fetchStationDetail(stationId, preferredStorefront)
    }

    suspend fun matchAppleTracksToOwnedSongIds(
        tracks: Collection<AppleMusicTrackMetadata>
    ): Map<String, Long> = withContext(platformIoDispatcher) {
        if (tracks.isEmpty()) return@withContext emptyMap()
        val matcher = buildOwnedLibraryMatcher()
        buildMap {
            tracks.forEach { track ->
                matcher.matchTrack(
                    appleTrackId = track.trackId,
                    isrc = track.isrc,
                    title = track.title,
                    artistName = track.artistName
                )?.let { put(track.trackId, it) }
            }
        }
    }

    internal suspend fun reconcileImportedPlaylists() {
        val dao = localPlaylistDao ?: return
        val importedPlaylists = runCatching { appleCatalogDao.getAllApplePlaylists() }.getOrDefault(emptyList())
        if (importedPlaylists.isEmpty()) return

        val matcher = buildOwnedLibraryMatcher()
        for (pl in importedPlaylists) {
            val localExists = dao.getPlaylistById(pl.localPlaylistId) != null
            if (!localExists) {
                appleCatalogDao.deleteApplePlaylistAndTracks(pl.applePlaylistId)
                continue
            }
            val tracks = appleCatalogDao.getApplePlaylistTracks(pl.applePlaylistId)
            val matchedSongIds = tracks.mapNotNull { entry ->
                matcher.matchTrack(
                    appleTrackId = entry.appleTrackId,
                    isrc = entry.isrc,
                    title = entry.title,
                    artistName = entry.artistName
                )?.toString()
            }.distinct()
            dao.replacePlaylistSongs(pl.localPlaylistId, matchedSongIds)
        }
    }

    private class OwnedLibraryMatcher(
        private val ownedSongIdByTrackId: Map<String, Long>,
        private val ownedSongIdByIsrc: Map<String, Long>,
        private val ownedSongIdByTitleArtist: Map<String, Long>
    ) {
        fun matchTrack(
            appleTrackId: String,
            isrc: String?,
            title: String,
            artistName: String
        ): Long? {
            ownedSongIdByTrackId[appleTrackId]?.let { return it }
            isrc?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()?.let { normIsrc ->
                ownedSongIdByIsrc[normIsrc]?.let { return it }
            }
            val normKey = normalizeTitleArtistKey(title, artistName)
            if (normKey.isNotEmpty()) {
                ownedSongIdByTitleArtist[normKey]?.let { return it }
            }
            return null
        }
    }

    private suspend fun buildOwnedLibraryMatcher(): OwnedLibraryMatcher {
        val cached = runCatching { appleCatalogDao.getCachedTracksWithVariants() }.getOrDefault(emptyList())
        val allVariants = runCatching { appleCatalogDao.getAllVariants() }.getOrDefault(emptyList())

        val byTrackId = HashMap<String, Long>()
        allVariants.forEach { v ->
            byTrackId[v.appleTrackId] = stableNegativeId("tg_song", v.appleTrackId)
        }

        val byIsrc = HashMap<String, Long>()
        val byTitleArtist = HashMap<String, Long>()
        cached.forEach { rel ->
            if (rel.variants.isEmpty()) return@forEach
            val songId = stableNegativeId("tg_song", rel.track.trackId)
            byTrackId[rel.track.trackId] = songId
            rel.track.isrc?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()?.let { isrc ->
                byIsrc.putIfAbsent(isrc, songId)
            }
            val key = normalizeTitleArtistKey(rel.track.title, rel.track.artistName)
            if (key.isNotEmpty()) {
                byTitleArtist.putIfAbsent(key, songId)
            }
        }
        return OwnedLibraryMatcher(byTrackId, byIsrc, byTitleArtist)
    }

    suspend fun searchAppleCatalog(
        query: String,
        limit: Int = 15
    ): AppleMusicCatalogSearchResults = withContext(platformIoDispatcher) {
        appleMusicScraper.searchCatalog(query = query, limit = limit)
    }

    suspend fun resolveAlbumIdForTrack(trackId: String): String? = withContext(platformIoDispatcher) {
        appleCatalogDao.getTracksByIds(listOf(trackId)).firstOrNull()?.albumCatalogId
            ?: runCatching { appleMusicScraper.fetchSongsByIds(listOf(trackId))[trackId]?.albumCatalogId }
                .getOrNull()
    }

    fun observeOwnedTrackIds(): Flow<Set<String>> =
        appleCatalogDao.observeDistinctVariantTrackIds().map { it.toHashSet() }

    fun observeOwnedAlbumIds(): Flow<Set<String>> =
        appleCatalogDao.observeOwnedAlbumIdsSql().map { it.toHashSet() }

    fun observeOwnedArtistIds(): Flow<Set<String>> =
        appleCatalogDao.observeOwnedArtistCatalogIdsJsonSql().map { rawArtistLists ->
            val owned = HashSet<String>()
            rawArtistLists.forEach { raw ->
                decodeStringListJson(raw).forEach { owned.add(it) }
            }
            owned
        }

    suspend fun findProjectionArtistIdByAppleId(appleArtistId: String): Long? =
        withContext(platformIoDispatcher) {
            appleCatalogDao.getAppleArtistById(appleArtistId)?.projectionArtistId
        }

    suspend fun findProjectionAlbumIdByAppleId(appleAlbumId: String): Long? =
        withContext(platformIoDispatcher) {
            appleCatalogDao.getAppleAlbumById(appleAlbumId)?.projectionAlbumId
        }

    suspend fun resolveAlbumDetail(
        albumIdParam: String
    ): AppleAlbumDetailBundle? = withContext(platformIoDispatcher) {
        val (appleAlbumEntity, fallbackProjectionId) = resolveAlbumEntityAndProjectionId(albumIdParam)
        val appleAlbumId = appleAlbumEntity?.albumId
            ?: albumIdParam.removePrefix(APPLE_ROUTE_PREFIX).takeIf { albumIdParam.startsWith(APPLE_ROUTE_PREFIX) }
            ?: return@withContext null

        val cachedDetail = albumDetailMemoryCache[appleAlbumId]
        val fetchedDetail = cachedDetail ?: coalesceRequest("album:$appleAlbumId") {
            runCatching {
                appleMusicScraper.fetchAlbumDetail(
                    albumId = appleAlbumId,
                    preferredStorefront = appleAlbumEntity?.storefront
                )
            }.getOrNull()?.also { detail ->
                albumDetailMemoryCache.put(appleAlbumId, detail)
                persistAlbumDetailSummary(detail)
            }
        }

        val summary = fetchedDetail?.album ?: appleAlbumEntity?.toDomainModel() ?: return@withContext null
        val artists = fetchedDetail?.artists?.takeIf { it.isNotEmpty() }
            ?: summary.artistCatalogIds.let { ids ->
                if (ids.isEmpty()) emptyList() else appleCatalogDao.getAppleArtistsByIds(ids).map { it.toDomainModel() }
            }
        val tracks = fetchedDetail?.tracks.orEmpty()
        val projectionAlbumId = fallbackProjectionId ?: stableNegativeId("tg_album", summary.albumId)

        val candidateTrackIds = (tracks.map { it.trackId } +
            appleCatalogDao.getTracksByAlbumCatalogId(summary.albumId).map { it.trackId }).distinct()
        val ownedVariantTrackIds = if (candidateTrackIds.isEmpty()) {
            emptySet()
        } else {
            candidateTrackIds.chunked(900)
                .flatMap { chunk -> appleCatalogDao.getVariantsForTrackIds(chunk) }
                .mapTo(HashSet()) { it.appleTrackId }
        }
        val ownedMap = ownedVariantTrackIds.associateWith { stableNegativeId("tg_song", it) }

        AppleAlbumDetailBundle(
            appleAlbum = summary,
            artists = artists,
            tracks = tracks,
            projectionAlbumId = projectionAlbumId,
            ownedTrackToSongId = ownedMap
        )
    }

    suspend fun resolveArtistDetail(
        artistIdParam: String
    ): AppleArtistDetailBundle? = withContext(platformIoDispatcher) {
        val (appleArtistEntity, fallbackProjectionId) = resolveArtistEntityAndProjectionId(artistIdParam)
        val appleArtistId = appleArtistEntity?.artistId
            ?: artistIdParam.removePrefix(APPLE_ROUTE_PREFIX).takeIf { artistIdParam.startsWith(APPLE_ROUTE_PREFIX) }
            ?: return@withContext null

        val cachedDetail = artistDetailMemoryCache[appleArtistId]
        val detail = cachedDetail ?: coalesceRequest("artist:$appleArtistId") {
            runCatching {
                appleMusicScraper.fetchArtistDetail(
                    artistId = appleArtistId,
                    preferredStorefront = appleArtistEntity?.storefront
                )
            }.getOrNull()?.also { loaded ->
                artistDetailMemoryCache.put(appleArtistId, loaded)
                val projId = fallbackProjectionId ?: stableNegativeId("tg_artist", loaded.artist.artistId)
                appleCatalogDao.upsertArtists(listOf(loaded.artist.toEntity(projId)))
                loaded.artist.artworkUrl(800)?.let { url ->
                    val existing = musicDao.getArtistsByIds(listOf(projId)).firstOrNull()
                    if (existing != null && existing.imageUrl != url) {
                        musicDao.updateArtists(listOf(existing.copy(imageUrl = url)))
                    }
                }
            }
        } ?: appleArtistEntity?.let { entity ->
            AppleMusicArtistDetail(artist = entity.toDomainModel())
        } ?: return@withContext null

        val ownedRelations = appleCatalogDao.getCachedTracksWithVariants()
        val ownedTrackIds = ownedRelations
            .filter { it.variants.isNotEmpty() }
            .mapTo(HashSet()) { it.track.trackId }
        val ownedAlbumIds = ownedRelations
            .filter { it.variants.isNotEmpty() }
            .mapNotNullTo(HashSet()) { it.track.albumCatalogId }
        val ownedMap = ownedTrackIds.associateWith { stableNegativeId("tg_song", it) }
        val projectionArtistId = fallbackProjectionId ?: stableNegativeId("tg_artist", detail.artist.artistId)

        AppleArtistDetailBundle(
            detail = detail,
            projectionArtistId = projectionArtistId,
            ownedTrackToSongId = ownedMap,
            ownedAlbumIds = ownedAlbumIds
        )
    }

    private suspend fun resolveAlbumEntityAndProjectionId(albumIdParam: String): Pair<AppleAlbumEntity?, Long?> {
        if (albumIdParam.startsWith(APPLE_ROUTE_PREFIX)) {
            val rawAppleId = albumIdParam.removePrefix(APPLE_ROUTE_PREFIX)
            val entity = appleCatalogDao.getAppleAlbumById(rawAppleId)
            return entity to (entity?.projectionAlbumId ?: stableNegativeId("tg_album", rawAppleId))
        }
        val projectionId = albumIdParam.toLongOrNull() ?: return null to null
        return appleCatalogDao.getAppleAlbumByProjectionId(projectionId) to projectionId
    }

    private suspend fun resolveArtistEntityAndProjectionId(artistIdParam: String): Pair<AppleArtistEntity?, Long?> {
        if (artistIdParam.startsWith(APPLE_ROUTE_PREFIX)) {
            val rawAppleId = artistIdParam.removePrefix(APPLE_ROUTE_PREFIX)
            val entity = appleCatalogDao.getAppleArtistById(rawAppleId)
            return entity to (entity?.projectionArtistId ?: stableNegativeId("tg_artist", rawAppleId))
        }
        val projectionId = artistIdParam.toLongOrNull() ?: return null to null
        return appleCatalogDao.getAppleArtistByProjectionId(projectionId) to projectionId
    }

    private suspend fun persistAlbumDetailSummary(detail: AppleMusicAlbumDetail) {
        val albumProjId = stableNegativeId("tg_album", detail.album.albumId)
        appleCatalogDao.upsertAlbums(listOf(detail.album.toEntity(albumProjId)))
        if (detail.artists.isNotEmpty()) {
            appleCatalogDao.upsertArtists(
                detail.artists.map { artist ->
                    artist.toEntity(stableNegativeId("tg_artist", artist.artistId))
                }
            )
        }
    }

    private suspend fun persistEnrichedTracks(tracks: Collection<AppleMusicTrackMetadata>) {
        if (tracks.isEmpty()) return
        appleCatalogDao.upsertTracks(tracks.map { it.toEntity() })

        val artists = LinkedHashMap<String, AppleArtistEntity>()
        val albums = LinkedHashMap<String, AppleAlbumEntity>()
        tracks.forEach { track ->
            track.artists.forEach { artist ->
                val projArtistId = stableNegativeId("tg_artist", artist.artistId)
                artists[artist.artistId] = artist.toEntity(projArtistId)
            }
            track.albumSummary?.let { album ->
                val projAlbumId = stableNegativeId("tg_album", album.albumId)
                albums[album.albumId] = album.toEntity(projAlbumId)
            }
        }
        if (artists.isNotEmpty()) {
            appleCatalogDao.upsertArtists(artists.values.toList())
        }
        if (albums.isNotEmpty()) {
            appleCatalogDao.upsertAlbums(albums.values.toList())
        }
    }

    suspend fun setPreferredCodecAndRefresh(codec: TelegramPreferredCodec) {
        userPreferencesRepository.setTelegramPreferredCodec(codec)
        refreshMusicLibraryProjection()
    }

    fun observeCatalogTracks(): Flow<List<AppleMusicTrackWithVariants>> {
        val dolbySupported = codecSupport.supportsDolbyEac3()
        return combine(
            appleCatalogDao.observeAllCachedTracks(),
            appleCatalogDao.observeAllVariants(),
            userPreferencesRepository.telegramPreferredCodecFlow
        ) { cachedTracks, allVariants, preferredCodec ->
            val enrichedMap = cachedTracks.associateBy { it.trackId }
            val variantsByTrack = allVariants.groupBy { it.appleTrackId }
            variantsByTrack.keys.map { trackId ->
                val domainVariants = variantsByTrack[trackId].orEmpty()
                    .map { it.toDomainModel() }
                    .sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
                val metadata = enrichedMap[trackId]?.toDomainModel()
                AppleMusicTrackWithVariants(
                    appleTrackId = trackId,
                    metadata = metadata,
                    variants = domainVariants,
                    preferredVariant = AudioCodecVariantSelector.selectDefault(
                        domainVariants,
                        dolbySupported,
                        preferredCodec
                    )
                )
            }.sortedWith(
                compareBy<AppleMusicTrackWithVariants> { it.metadata == null }
                    .thenBy { it.metadata?.title?.lowercase() ?: it.appleTrackId }
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeDownloadedCatalogTracks(): Flow<List<AppleMusicTrackWithVariants>> {
        val dolbySupported = codecSupport.supportsDolbyEac3()
        return combine(
            appleCatalogDao.observeDownloadedTracksWithVariants(),
            userPreferencesRepository.telegramPreferredCodecFlow
        ) { relations, preferredCodec ->
            relations.map { it.toDomainModel(dolbySupported, preferredCodec) }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun getTrackMetadataMap(trackIds: Collection<String>): Map<String, AppleMusicTrackMetadata> =
        withContext(platformIoDispatcher) {
            if (trackIds.isEmpty()) return@withContext emptyMap()
            val result = HashMap<String, AppleMusicTrackMetadata>(trackIds.size)
            for (chunk in trackIds.distinct().chunked(500)) {
                for (entity in appleCatalogDao.getTracksByIds(chunk)) {
                    result[entity.trackId] = entity.toDomainModel()
                }
            }
            result
        }

    fun observeCachedTrackCount(): Flow<Int> = appleCatalogDao.observeCachedTrackCount()

    fun observeVariantCount(): Flow<Int> = appleCatalogDao.observeVariantCount()

    suspend fun getSelectedChat(): Pair<Long, String>? = tokenStore.getSelectedMusicChat()

    suspend fun clearRemoteIndex() = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            appleCatalogDao.clearRemoteIndex()
            tokenStore.clearSelectedMusicChat()
            refreshMusicLibraryProjection()
        }
    }

    suspend fun resolveNotificationSummary(
        chatId: Long,
        messageId: Long,
        rawCaption: String?,
        fallbackPreview: String
    ): MusicPostNotificationSummary = withContext(platformIoDispatcher) {
        val track = appleCatalogDao.findTrackByTelegramMessage(chatId, messageId)?.toDomainModel()
        val parsed = TrackCaptionParser.parse(rawCaption)
        val codecLabel = parsed?.codec?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
        if (track != null) {
            val detail = listOfNotNull(
                track.artistName.takeIf { it.isNotBlank() },
                track.albumName.takeIf { it.isNotBlank() },
                codecLabel
            ).joinToString(" · ").ifBlank { fallbackPreview }
            val songId = stableNegativeId("tg_song", track.trackId).toString()
            val albumKey = track.albumCatalogId?.takeIf { it.isNotBlank() }
                ?: "${track.artistName.lowercase()}|${track.albumName.lowercase()}"
            val albumId = stableNegativeId("tg_album", albumKey)
            MusicPostNotificationSummary(
                title = track.title,
                body = detail,
                artworkUrl = track.artworkUrl(720),
                songId = songId,
                albumId = albumId
            )
        } else {
            val title = fallbackPreview.ifBlank { "New music track" }
            val body = listOfNotNull(codecLabel, fallbackPreview.takeIf { it != title && it.isNotBlank() })
                .joinToString(" · ")
                .ifBlank { "Added to Music" }
            MusicPostNotificationSummary(title = title, body = body, artworkUrl = null)
        }
    }

    suspend fun syncIncrementalTelegramChat(
        chatId: Long,
        chatTitle: String,
        maxMessages: Int = 2_000
    ): Result<CatalogSyncReport> = withContext(platformIoDispatcher) {
        val latestId = appleCatalogDao.getLatestMessageIdForChat(chatId)
        if (latestId == null || latestId <= 0L) {
            return@withContext syncTelegramChat(chatId, chatTitle, maxMessages)
        }
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = telegramChannelFeedGateway.scanChatAudio(
                    chatId = chatId,
                    afterMessageId = latestId,
                    maxMessages = maxMessages
                ).getOrThrow()
                if (scanResult.messages.isEmpty()) {
                    val (fetched, unresolved, cached) = retryMissingMetadataIfNeeded()
                    return@runCatching CatalogSyncReport(
                        scannedMessages = 0,
                        parsedVariants = 0,
                        cachedHits = cached,
                        fetchedFromApple = fetched,
                        unresolvedTrackIds = unresolved
                    )
                }
                val report = ingestDeltaAudioMessagesLocked(chatId, scanResult.messages)
                val (extraFetched, _, _) = retryMissingMetadataIfNeeded()
                if (extraFetched > 0) {
                    report.copy(fetchedFromApple = report.fetchedFromApple + extraFetched)
                } else {
                    report
                }
            }
        }
    }

    suspend fun syncMusicChannelPage(
        chatId: Long,
        chatTitle: String,
        beforeMessageId: Long? = null,
        afterMessageId: Long? = null,
        pageSize: Int = 400,
        enrichInline: Boolean = true
    ): Result<TelegramPageScanOutcome> = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = if (beforeMessageId == null) {
                    telegramChannelFeedGateway.scanChatAudio(
                        chatId = chatId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                } else {
                    telegramChannelFeedGateway.scanChatAudioPage(
                        chatId = chatId,
                        beforeMessageId = beforeMessageId,
                        afterMessageId = afterMessageId,
                        maxMessages = pageSize
                    )
                }.getOrThrow()

                val msgIds = scanResult.messages.map { it.messageId }.distinct()
                val existingByTrackCodec = if (msgIds.isEmpty()) {
                    emptyMap()
                } else {
                    msgIds.chunked(900)
                        .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(chatId, chunk) }
                        .associateBy { it.appleTrackId to it.codec }
                }
                val variants = buildVariantsFromMessages(scanResult.messages, existingByTrackCodec)
                if (variants.isNotEmpty()) {
                    appleCatalogDao.upsertVariants(variants)
                    val trackIds = variants.map { it.appleTrackId }.distinct()
                    if (enrichInline) {
                        fetchMissingMetadata(trackIds, refreshProjection = false)
                    }
                    projectTracksToLibrary(trackIds)
                } else if (scanResult.reachedHistoryEnd && enrichInline) {
                    refreshMusicLibraryProjection()
                }
                TelegramPageScanOutcome(
                    scannedMessages = scanResult.messages.size,
                    parsedItems = variants.size,
                    oldestScannedMessageId = scanResult.oldestScannedMessageId,
                    newestScannedMessageId = scanResult.messages.maxOfOrNull { it.messageId },
                    reachedHistoryEnd = scanResult.reachedHistoryEnd
                )
            }
        }
    }

    suspend fun ingestIncomingAudioMessages(
        chatId: Long,
        chatTitle: String,
        messages: List<TelegramCatalogAudioMessage>
    ): Result<CatalogSyncReport> = withContext(platformIoDispatcher) {
        if (messages.isEmpty()) {
            return@withContext Result.success(CatalogSyncReport(0, 0, 0, 0, 0))
        }
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                ingestDeltaAudioMessagesLocked(chatId, messages)
            }
        }
    }

    private suspend fun ingestDeltaAudioMessagesLocked(
        chatId: Long,
        messages: List<TelegramCatalogAudioMessage>
    ): CatalogSyncReport {
        val msgIds = messages.map { it.messageId }.distinct()
        val existingByTrackCodec = msgIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(chatId, chunk) }
            .associateBy { it.appleTrackId to it.codec }
        val variants = buildVariantsFromMessages(messages, existingByTrackCodec)
        if (variants.isNotEmpty()) {
            appleCatalogDao.upsertVariants(variants)
        }
        val distinctTrackIds = variants.map { it.appleTrackId }.distinct()
        val (fetchedCount, unresolvedCount, cachedHits) = if (distinctTrackIds.isNotEmpty()) {
            fetchMissingMetadata(distinctTrackIds, refreshProjection = false)
        } else {
            Triple(0, 0, 0)
        }
        if (variants.isNotEmpty()) {
            projectTracksToLibrary(distinctTrackIds, reconcilePlaylists = true)
        }
        return CatalogSyncReport(
            scannedMessages = messages.size,
            parsedVariants = variants.size,
            cachedHits = cachedHits,
            fetchedFromApple = fetchedCount,
            unresolvedTrackIds = unresolvedCount
        )
    }

    private fun buildVariantsFromMessages(
        messages: List<TelegramCatalogAudioMessage>,
        existingByTrackCodec: Map<Pair<String, String>, TelegramTrackVariantEntity>
    ): List<TelegramTrackVariantEntity> = messages.mapNotNull { msg ->
        val parsed = TrackCaptionParser.parse(msg.caption) ?: return@mapNotNull null
        val existingSameVariant = existingByTrackCodec[parsed.trackId to parsed.codec]
        val preservedLocalPath = existingSameVariant?.localPath
            ?.takeIf { path ->
                path.isNotBlank() &&
                    localFileExists(path) &&
                    (existingSameVariant.uniqueFileId.isBlank() ||
                        existingSameVariant.uniqueFileId == msg.uniqueFileId ||
                        existingSameVariant.fileId == msg.fileId)
            }
        if (existingSameVariant?.localPath != null && preservedLocalPath == null) {
            deleteOfflineFile(existingSameVariant.localPath)
        }
        TelegramTrackVariantEntity(
            appleTrackId = parsed.trackId,
            codec = parsed.codec,
            telegramChatId = msg.chatId,
            telegramMessageId = msg.messageId,
            fileId = msg.fileId,
            uniqueFileId = msg.uniqueFileId,
            fileName = msg.fileName,
            mimeType = msg.mimeType,
            fileSizeBytes = msg.fileSizeBytes,
            durationSec = msg.durationSec,
            localPath = preservedLocalPath,
            addedAt = msg.dateEpochSec * 1000L
        )
    }

    suspend fun syncTelegramChat(
        chatId: Long,
        chatTitle: String,
        maxMessages: Int = 2_000
    ): Result<CatalogSyncReport> = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            runCatching {
                tokenStore.saveSelectedMusicChat(chatId, chatTitle)
                val scanResult = telegramChannelFeedGateway.scanChatAudio(
                    chatId = chatId,
                    afterMessageId = null,
                    maxMessages = maxMessages
                ).getOrThrow()
                val messages = scanResult.messages
                val existingForChat = appleCatalogDao.getVariantsForChat(chatId)
                val existingByTrackCodec = existingForChat.associateBy { it.appleTrackId to it.codec }
                val scannedMessageIds = messages.map { it.messageId }.toSet()

                val variants = buildVariantsFromMessages(messages, existingByTrackCodec)

                val newKeys = variants.mapTo(HashSet()) { it.appleTrackId to it.codec }
                val oldestScanned = scanResult.oldestScannedMessageId
                val removedVariants = existingForChat.filter { old ->
                    val keyStillActive = (old.appleTrackId to old.codec) in newKeys
                    if (keyStillActive) return@filter false
                    when {
                        old.telegramMessageId in scannedMessageIds -> true
                        scanResult.reachedHistoryEnd -> true
                        oldestScanned != null && old.telegramMessageId >= oldestScanned -> true
                        else -> false
                    }
                }

                removedVariants.forEach { stale ->
                    deleteOfflineFile(stale.localPath)
                    appleCatalogDao.deleteVariant(stale.appleTrackId, stale.codec)
                }

                if (variants.isNotEmpty()) {
                    appleCatalogDao.upsertVariants(variants)
                }
                if (removedVariants.isNotEmpty()) {
                    appleCatalogDao.deleteOrphanAppleTracks()
                }

                val distinctTrackIds = variants.map { it.appleTrackId }.distinct()
                val (fetchedCount, unresolvedCount, cachedHits) = fetchMissingMetadata(distinctTrackIds)
                refreshMusicLibraryProjection()

                CatalogSyncReport(
                    scannedMessages = messages.size,
                    parsedVariants = variants.size,
                    cachedHits = cachedHits,
                    fetchedFromApple = fetchedCount,
                    unresolvedTrackIds = unresolvedCount,
                    removedVariants = removedVariants.size
                )
            }
        }
    }

    suspend fun applyChannelMutation(mutation: TelegramChannelMutation): Boolean = withContext(platformIoDispatcher) {
        syncMutex.withLock {
            when (mutation) {
                is TelegramChannelMutation.Deleted -> {
                    val ids = mutation.messageIds.distinct()
                    if (ids.isEmpty()) return@withLock false
                    val existing = ids.chunked(900)
                        .flatMap { chunk -> appleCatalogDao.getVariantsByMessages(mutation.chatId, chunk) }
                    if (existing.isEmpty()) return@withLock false

                    existing.forEach { variant ->
                        deleteOfflineFile(variant.localPath)
                    }
                    ids.chunked(900).forEach { chunk ->
                        appleCatalogDao.deleteVariantsByMessages(mutation.chatId, chunk)
                    }
                    appleCatalogDao.deleteOrphanAppleTracks()
                    refreshMusicLibraryProjection()
                    log.i { "Reconciled ${existing.size} deleted channel post(s) for chat=${mutation.chatId}" }
                    true
                }

                is TelegramChannelMutation.Edited -> {
                    val existingForMsg = appleCatalogDao.getVariantsByMessages(
                        chatId = mutation.chatId,
                        messageIds = listOf(mutation.messageId)
                    )
                    val audioMsg = mutation.audioMessage
                    val parsed = audioMsg?.let { TrackCaptionParser.parse(it.caption) }

                    if (audioMsg == null || parsed == null) {
                        if (existingForMsg.isEmpty()) return@withLock false
                        existingForMsg.forEach { stale -> deleteOfflineFile(stale.localPath) }
                        appleCatalogDao.deleteVariantsByMessages(mutation.chatId, listOf(mutation.messageId))
                        appleCatalogDao.deleteOrphanAppleTracks()
                        refreshMusicLibraryProjection()
                        return@withLock true
                    }

                    val matchingExisting = existingForMsg.firstOrNull {
                        it.appleTrackId == parsed.trackId && it.codec == parsed.codec
                    }
                    // Delete any prior variant identity tied to this message if trackId or codec changed.
                    existingForMsg
                        .filterNot { it.appleTrackId == parsed.trackId && it.codec == parsed.codec }
                        .forEach { old ->
                            deleteOfflineFile(old.localPath)
                            appleCatalogDao.deleteVariant(old.appleTrackId, old.codec)
                        }

                    val preservedLocalPath = matchingExisting?.localPath?.takeIf { path ->
                        path.isNotBlank() &&
                            localFileExists(path) &&
                            (matchingExisting.uniqueFileId.isBlank() ||
                                matchingExisting.uniqueFileId == audioMsg.uniqueFileId ||
                                matchingExisting.fileId == audioMsg.fileId)
                    }
                    if (matchingExisting?.localPath != null && preservedLocalPath == null) {
                        deleteOfflineFile(matchingExisting.localPath)
                    }

                    appleCatalogDao.upsertVariants(
                        listOf(
                            TelegramTrackVariantEntity(
                                appleTrackId = parsed.trackId,
                                codec = parsed.codec,
                                telegramChatId = mutation.chatId,
                                telegramMessageId = mutation.messageId,
                                fileId = audioMsg.fileId,
                                uniqueFileId = audioMsg.uniqueFileId,
                                fileName = audioMsg.fileName,
                                mimeType = audioMsg.mimeType,
                                fileSizeBytes = audioMsg.fileSizeBytes,
                                durationSec = audioMsg.durationSec,
                                localPath = preservedLocalPath,
                                addedAt = matchingExisting?.addedAt ?: (audioMsg.dateEpochSec * 1000L)
                            )
                        )
                    )
                    if (existingForMsg.any { it.appleTrackId != parsed.trackId }) {
                        appleCatalogDao.deleteOrphanAppleTracks()
                    }
                    fetchMissingMetadata(listOf(parsed.trackId), refreshProjection = false)
                    projectTracksToLibrary(listOf(parsed.trackId), reconcilePlaylists = true)
                    log.i { "Reconciled edited channel post chat=${mutation.chatId} msg=${mutation.messageId} -> track=${parsed.trackId} codec=${parsed.codec}" }
                    true
                }
            }
        }
    }

    suspend fun fetchMissingMetadata(
        candidateTrackIds: List<String>? = null,
        refreshProjection: Boolean = true
    ): Triple<Int, Int, Int> =
        withContext(platformIoDispatcher) {
            val allIds = (candidateTrackIds ?: appleCatalogDao.getAllVariantTrackIds()).distinct()
            if (allIds.isEmpty()) return@withContext Triple(0, 0, 0)

            val alreadyCached = allIds.chunked(900)
                .flatMap { chunk -> appleCatalogDao.getCachedTrackIds(chunk) }
                .toSet()
            val missing = allIds.filterNot { it in alreadyCached }

            if (missing.isEmpty()) {
                return@withContext Triple(0, 0, alreadyCached.size)
            }

            val resolvedById = LinkedHashMap<String, com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata>()
            // Persist each chunk immediately so large catalogs never lose enriched tracks on transient
            // HTTP errors or foreground scope cancellation.
            try {
                for (batch in missing.chunked(METADATA_FLUSH_BATCH_SIZE)) {
                    val fetched = runCatching { appleMusicScraper.fetchSongsByIds(batch) }
                        .onFailure { err ->
                            log.w(err) { "Apple Music metadata fetch failed for ${batch.size} track ID(s)" }
                        }
                        .getOrNull()
                        .orEmpty()
                    if (fetched.isNotEmpty()) {
                        persistEnrichedTracks(fetched.values)
                        resolvedById.putAll(fetched)
                    }
                }

                // Delisted compilation track IDs return 0 matches across storefronts; resolve them
                // via Apple Music catalog search using hints parsed from their Telegram filename.
                val stillMissing = missing.filterNot { it in resolvedById }
                if (stillMissing.isNotEmpty() && stillMissing.size <= MAX_SEARCH_FALLBACK_PER_SYNC) {
                    val variantsByTrack = runCatching { appleCatalogDao.getAllVariants() }
                        .getOrDefault(emptyList())
                        .groupBy { it.appleTrackId }
                    val searchRecovered = ArrayList<com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata>()
                    for (trackId in stillMissing) {
                        val preferredVariant = variantsByTrack[trackId]
                            ?.sortedByDescending { AudioCodecVariantSelector.preferenceScore(it.codec) }
                            ?.firstOrNull()
                            ?: continue
                        val hint = parseSearchHintFromFileName(preferredVariant.fileName) ?: continue
                        val matched = runCatching {
                            appleMusicScraper.searchSongMetadata(
                                query = hint.query,
                                hintTokens = hint.tokens,
                                targetDurationSec = preferredVariant.durationSec
                            )
                        }.getOrNull() ?: continue
                        // Key by the variant's original apple_track_id so variants & songs link directly.
                        val remapped = matched.copy(trackId = trackId)
                        resolvedById[trackId] = remapped
                        searchRecovered += remapped
                    }
                    if (searchRecovered.isNotEmpty()) {
                        persistEnrichedTracks(searchRecovered)
                    }
                }
            } finally {
                if (refreshProjection && resolvedById.isNotEmpty()) {
                    withContext(NonCancellable) {
                        projectTracksToLibrary(resolvedById.keys)
                    }
                }
            }
            Triple(
                resolvedById.size,
                (missing.size - resolvedById.size).coerceAtLeast(0),
                alreadyCached.size
            )
        }

    suspend fun retryMissingMetadataIfNeeded(force: Boolean = false): Triple<Int, Int, Int> =
        withContext(platformIoDispatcher) {
            val allIds = if (force) {
                runCatching { appleCatalogDao.getAllVariantTrackIds() }.getOrDefault(emptyList()).distinct()
            } else {
                // Keep automatic catch-up bounded to the newest entries so massive libraries don't flood
                // Apple Music on first login; older items enrich on-demand via search/viewport/playback.
                runCatching { appleCatalogDao.getRecentVariantTrackIds(INITIAL_BACKGROUND_ENRICH_CAP) }
                    .getOrDefault(emptyList())
                    .ifEmpty {
                        runCatching { appleCatalogDao.getAllVariantTrackIds() }.getOrDefault(emptyList())
                            .take(INITIAL_BACKGROUND_ENRICH_CAP)
                    }
                    .distinct()
            }
            if (allIds.isEmpty()) return@withContext Triple(0, 0, 0)

            val alreadyCached = allIds.chunked(900)
                .flatMap { chunk -> runCatching { appleCatalogDao.getCachedTrackIds(chunk) }.getOrDefault(emptyList()) }
                .toSet()
            val missing = allIds.filterNot { it in alreadyCached }
            if (missing.isEmpty()) {
                backfillRichArtistsAndAlbumsIfNeeded()
                return@withContext Triple(0, 0, alreadyCached.size)
            }

            val nowMs = Clock.System.now().toEpochMilliseconds()
            val previousState = runCatching { tokenStore.getMetadataRetryState() }.getOrNull()
            val withinCooldown = previousState != null &&
                previousState.third == METADATA_RETRY_STRATEGY_VERSION &&
                previousState.second == missing.size &&
                (nowMs - previousState.first) in 0L until UNRESOLVED_RETRY_COOLDOWN_MS
            if (!force && withinCooldown) {
                backfillRichArtistsAndAlbumsIfNeeded()
                return@withContext Triple(0, missing.size, alreadyCached.size)
            }

            val (fetched, unresolved, cached) = fetchMissingMetadata(missing)
            backfillRichArtistsAndAlbumsIfNeeded()
            runCatching {
                tokenStore.saveMetadataRetryState(nowMs, unresolved, METADATA_RETRY_STRATEGY_VERSION)
            }
            Triple(fetched, unresolved, cached)
        }

    /**
     * Backfills canonical individual [AppleArtistEntity] portraits and [AppleAlbumEntity] details
     * for already-cached tracks synced before rich artist/album caching was added.
     */
    suspend fun backfillRichArtistsAndAlbumsIfNeeded() = withContext(platformIoDispatcher) {
        val cachedRelations = runCatching { appleCatalogDao.getCachedTracksWithVariants() }.getOrDefault(emptyList())
        if (cachedRelations.isEmpty()) return@withContext

        val cachedArtistIds = runCatching { appleCatalogDao.getAllAppleArtists() }
            .getOrDefault(emptyList())
            .mapTo(HashSet()) { it.artistId }
        val cachedAlbumIds = runCatching { appleCatalogDao.getAllAppleAlbums() }
            .getOrDefault(emptyList())
            .mapTo(HashSet()) { it.albumId }

        val attemptedSnapshot = memoryCacheLock.withLock { backfillAttemptedIds.toSet() }
        val rawTracksNeedingBackfill = cachedRelations
            .asSequence()
            .filter { it.variants.isNotEmpty() }
            .map { it.track.toDomainModel() }
            .filter { meta ->
                meta.trackId !in attemptedSnapshot && (
                    meta.artistCatalogIds.any { it !in cachedArtistIds } ||
                        (meta.albumCatalogId != null && meta.albumCatalogId !in cachedAlbumIds)
                    )
            }
            .toList()

        // One song from an album with include=albums,artists hydrates that album and its artists
        // for every track sharing the same album + artist set, avoiding N redundant API calls.
        val representativeTrackIds = rawTracksNeedingBackfill
            .distinctBy { meta ->
                val albumKey = meta.albumCatalogId ?: meta.trackId
                val artistKey = meta.artistCatalogIds.sorted().joinToString(",")
                "$albumKey|$artistKey"
            }
            .map { it.trackId }

        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (representativeTrackIds.isEmpty()) {
            if (attemptedSnapshot.isEmpty()) {
                val prev = runCatching { tokenStore.getBackfillRetryState() }.getOrNull()
                if (prev != null && prev.second > 0) {
                    runCatching { tokenStore.saveBackfillRetryState(nowMs, 0, BACKFILL_STRATEGY_VERSION) }
                }
            }
            return@withContext
        }

        val previousState = runCatching { tokenStore.getBackfillRetryState() }.getOrNull()
        val withinCooldown = previousState != null &&
            previousState.third == BACKFILL_STRATEGY_VERSION &&
            previousState.second == representativeTrackIds.size &&
            (nowMs - previousState.first) in 0L until UNRESOLVED_BACKFILL_COOLDOWN_MS
        if (withinCooldown) return@withContext

        memoryCacheLock.withLock { backfillAttemptedIds.addAll(rawTracksNeedingBackfill.map { it.trackId }) }

        var abortedEarly = false
        var anyPersisted = false
        val updatedArtists = HashSet(cachedArtistIds)
        val updatedAlbums = HashSet(cachedAlbumIds)
        for (batch in representativeTrackIds.chunked(METADATA_FLUSH_BATCH_SIZE)) {
            val fetchedResult = runCatching { appleMusicScraper.fetchSongsByIds(batch) }
            if (fetchedResult.isFailure) {
                log.w(fetchedResult.exceptionOrNull()) {
                    "Stopping artist/album backfill early after failure (${representativeTrackIds.size} pending)"
                }
                abortedEarly = true
                break
            }
            val fetched = fetchedResult.getOrDefault(emptyMap())
            if (fetched.isNotEmpty()) {
                persistEnrichedTracks(fetched.values)
                fetched.values.forEach { meta ->
                    meta.artists.forEach { updatedArtists += it.artistId }
                    meta.albumSummary?.let { updatedAlbums += it.albumId }
                }
                anyPersisted = true
            }
        }
        val remainingPending = if (abortedEarly) {
            representativeTrackIds.count { trackId ->
                rawTracksNeedingBackfill.firstOrNull { it.trackId == trackId }?.let { meta ->
                    meta.artistCatalogIds.any { it !in updatedArtists } ||
                        (meta.albumCatalogId != null && meta.albumCatalogId !in updatedAlbums)
                } == true
            }
        } else {
            // Re-evaluate against the representative keys that still lack artist/album rows even after
            // fetching, so unreturned collaborators enter the 7-day cooldown instead of looping on launch.
            val repById = rawTracksNeedingBackfill.associateBy { it.trackId }
            representativeTrackIds.count { trackId ->
                val meta = repById[trackId] ?: return@count false
                meta.artistCatalogIds.any { it !in updatedArtists } ||
                    (meta.albumCatalogId != null && meta.albumCatalogId !in updatedAlbums)
            }
        }
        runCatching {
            tokenStore.saveBackfillRetryState(nowMs, remainingPending, BACKFILL_STRATEGY_VERSION)
        }
        if (anyPersisted) {
            withContext(NonCancellable) {
                projectTracksToLibrary(representativeTrackIds)
            }
        }
    }

    /**
     * Ensures canonical individual artists from Apple Music are hydrated and projected into Room
     * for the given projected Telegram [songId], resolving unlinked collaborators safely when an
     * Apple track credits multiple artists (e.g. "Artist A & Artist B") without splitting band names.
     */
    suspend fun ensureSongArtistsHydrated(
        songId: Long,
        chatId: Long,
        messageId: Long
    ) = withContext(platformIoDispatcher) {
        if (songId >= 0L) return@withContext
        coalesceRequest("hydrate_song_artists:$songId") {
            val trackEntity = runCatching {
                appleCatalogDao.findTrackByTelegramMessage(chatId, messageId)
            }.getOrNull() ?: return@coalesceRequest null

            var domainMeta = trackEntity.toDomainModel()
            val cachedArtistsById = if (domainMeta.artistCatalogIds.isEmpty()) {
                emptyMap()
            } else {
                runCatching { appleCatalogDao.getAppleArtistsByIds(domainMeta.artistCatalogIds) }
                    .getOrDefault(emptyList())
                    .associate { it.artistId to it.toDomainModel() }
            }

            val existingSong = runCatching { musicDao.getSongByIdOnce(songId) }.getOrNull()
            val existingCrossRefCount = runCatching { musicDao.getArtistsForSongList(songId).size }.getOrDefault(0)
            val existingSongJsonCount = runCatching {
                existingSong?.toSong()?.artists?.size ?: 0
            }.getOrDefault(0)

            val delimiters = runCatching { userPreferencesRepository.artistDelimitersFlow.first() }
                .getOrDefault(UserPreferencesRepository.DEFAULT_ARTIST_DELIMITERS)
            val splitNames = domainMeta.artistName
                .splitArtistsByDelimiters(delimiters, DEFAULT_WORD_DELIMITERS)
            val singleLinkedNameMatchesWhole = cachedArtistsById.values.singleOrNull()
                ?.name
                ?.equals(domainMeta.artistName, ignoreCase = true) == true
            val missingArtistIds = domainMeta.artistCatalogIds.any { it !in cachedArtistsById }
            val needsRemoteHydration =
                domainMeta.artistCatalogIds.isEmpty() ||
                    missingArtistIds ||
                    (domainMeta.artistCatalogIds.size <= 1 &&
                        splitNames.size > 1 &&
                        !singleLinkedNameMatchesWhole)

            val canAttemptRemote = needsRemoteHydration && memoryCacheLock.withLock {
                artistHydrationAttemptedTrackIds.add(domainMeta.trackId)
            }

            var updatedMeta = false
            if (canAttemptRemote) {
                val refreshed = runCatching {
                    appleMusicScraper.fetchSongsByIds(listOf(domainMeta.trackId))[domainMeta.trackId]
                }.getOrNull()
                if (refreshed != null) {
                    domainMeta = refreshed
                    updatedMeta = true
                }
                val collaboratorMeta = resolveCollaboratorArtistsIfNeeded(domainMeta, splitNames)
                if (collaboratorMeta != null) {
                    domainMeta = collaboratorMeta
                    updatedMeta = true
                }
                if (updatedMeta) {
                    persistEnrichedTracks(listOf(domainMeta))
                }
            }

            val finalCachedCount = if (domainMeta.artistCatalogIds.isEmpty()) {
                0
            } else {
                runCatching { appleCatalogDao.getAppleArtistsByIds(domainMeta.artistCatalogIds).size }
                    .getOrDefault(0)
            }
            val expectedProjectedCount = finalCachedCount.coerceAtLeast(1)
            if (updatedMeta ||
                existingCrossRefCount != expectedProjectedCount ||
                existingSongJsonCount != expectedProjectedCount
            ) {
                withContext(NonCancellable) {
                    projectTracksToLibrary(setOf(domainMeta.trackId))
                }
            }
            Unit
        }
    }

    private suspend fun resolveCollaboratorArtistsIfNeeded(
        meta: AppleMusicTrackMetadata,
        splitNames: List<String>
    ): AppleMusicTrackMetadata? {
        val linkedSingleMatchesWhole = meta.artists.singleOrNull()
            ?.name
            ?.equals(meta.artistName, ignoreCase = true) == true
        if (meta.artistCatalogIds.size > 1 || splitNames.size <= 1 || linkedSingleMatchesWhole) {
            return null
        }

        val linkedByName = meta.artists.associateBy { it.name.lowercase() }.toMutableMap()
        val resolvedList = ArrayList<AppleMusicArtistSummary>(splitNames.size)
        for (candidateName in splitNames.take(4)) {
            val match = linkedByName[candidateName.lowercase()]
                ?: runCatching {
                    appleCatalogDao.findAppleArtistByExactName(candidateName)?.toDomainModel()
                }.getOrNull()
                ?: runCatching {
                    appleMusicScraper.searchCatalog(candidateName, limit = 5)
                        .artists
                        .firstOrNull { it.name.equals(candidateName, ignoreCase = true) }
                }.getOrNull()
            if (match != null) {
                resolvedList += match
                linkedByName[candidateName.lowercase()] = match
            }
        }
        meta.artists.forEach { artist ->
            if (resolvedList.none { it.artistId == artist.artistId }) {
                resolvedList += artist
            }
        }
        val distinctResolved = resolvedList.distinctBy { it.artistId }
        if (distinctResolved.size <= meta.artists.size &&
            distinctResolved.map { it.artistId } == meta.artistCatalogIds
        ) {
            return null
        }
        return meta.copy(
            artists = distinctResolved,
            artistCatalogIds = distinctResolved.map { it.artistId }
        )
    }

    /**
     * Enriches Telegram music tracks for visible/upcoming UI items or opened detail screens,
     * persisting resolved metadata in Room and skipping items already cached or on cooldown.
     */
    suspend fun enrichTrackIdsOnDemand(trackIds: Collection<String>): Int =
        withContext(platformIoDispatcher) {
            val requested = trackIds.asSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .toList()
            if (requested.isEmpty()) return@withContext 0

            val ownedIds = requested.chunked(900)
                .flatMap { chunk -> runCatching { appleCatalogDao.getExistingVariantTrackIds(chunk) }.getOrDefault(emptyList()) }
                .toSet()
            if (ownedIds.isEmpty()) return@withContext 0

            val alreadyCached = ownedIds.chunked(900)
                .flatMap { chunk -> runCatching { appleCatalogDao.getCachedTrackIds(chunk) }.getOrDefault(emptyList()) }
                .toSet()

            val nowMs = Clock.System.now().toEpochMilliseconds()
            val candidates = onDemandMutex.withLock {
                ownedIds.filter { id ->
                    id !in alreadyCached &&
                        id !in inFlightOnDemandTrackIds &&
                        (onDemandCooldownUntilMs[id] ?: 0L) <= nowMs
                }.also { inFlightOnDemandTrackIds.addAll(it) }
            }
            if (candidates.isEmpty()) return@withContext 0

            val resolvedIds = ArrayList<String>(candidates.size)
            try {
                for (batch in candidates.chunked(METADATA_FLUSH_BATCH_SIZE)) {
                    val fetchedResult = runCatching { appleMusicScraper.fetchSongsByIds(batch) }
                    if (fetchedResult.isFailure) {
                        val backoffUntil = Clock.System.now().toEpochMilliseconds() + ON_DEMAND_ERROR_COOLDOWN_MS
                        onDemandMutex.withLock {
                            batch.forEach { onDemandCooldownUntilMs[it] = backoffUntil }
                        }
                        break
                    }
                    val fetched = fetchedResult.getOrDefault(emptyMap())
                    if (fetched.isNotEmpty()) {
                        persistEnrichedTracks(fetched.values)
                        resolvedIds.addAll(fetched.keys)
                    }
                    val missedAt = Clock.System.now().toEpochMilliseconds()
                    onDemandMutex.withLock {
                        batch.forEach { id ->
                            if (id in fetched) {
                                onDemandCooldownUntilMs.remove(id)
                            } else {
                                onDemandCooldownUntilMs[id] = missedAt + ON_DEMAND_UNRESOLVED_COOLDOWN_MS
                            }
                        }
                    }
                }
            } finally {
                onDemandMutex.withLock {
                    inFlightOnDemandTrackIds.removeAll(candidates.toSet())
                }
                if (resolvedIds.isNotEmpty()) {
                    withContext(NonCancellable) {
                        projectTracksToLibrary(resolvedIds)
                    }
                }
            }
            resolvedIds.size
        }

    /**
     * Resolves Apple track IDs for visible `(telegramChatId, telegramMessageId)` pairs and
     * hydrates any missing entries on demand.
     */
    suspend fun enrichTelegramMessagesOnDemand(
        chatMessagePairs: Collection<Pair<Long, Long>>
    ): Int = withContext(platformIoDispatcher) {
        if (chatMessagePairs.isEmpty()) return@withContext 0
        val trackIds = LinkedHashSet<String>()
        chatMessagePairs.groupBy({ it.first }, { it.second }).forEach { (chatId, msgIds) ->
            msgIds.distinct().chunked(900).forEach { chunk ->
                val resolved = runCatching { appleCatalogDao.getTrackIdsByMessageIds(chatId, chunk) }
                    .getOrDefault(emptyList())
                trackIds.addAll(resolved)
            }
        }
        if (trackIds.isEmpty()) return@withContext 0
        enrichTrackIdsOnDemand(trackIds)
    }

    /**
     * Cross-matches Apple Music catalog search hits against Telegram track variants in Room. Any
     * matching owned track missing Apple metadata is enriched immediately from the search payload
     * (and full track details when needed) and projected into the local Search/Library tables.
     */
    suspend fun matchAndEnrichOwnedFromSearch(
        searchResults: AppleMusicCatalogSearchResults
    ): Int = withContext(platformIoDispatcher) {
        if (searchResults.songs.isEmpty()) return@withContext 0
        val hitById = searchResults.songs.associateBy { it.trackId }
        val ownedIds = hitById.keys.toList().chunked(900)
            .flatMap { chunk -> runCatching { appleCatalogDao.getExistingVariantTrackIds(chunk) }.getOrDefault(emptyList()) }
            .distinct()
        if (ownedIds.isEmpty()) return@withContext 0

        val alreadyCached = ownedIds.chunked(900)
            .flatMap { chunk -> runCatching { appleCatalogDao.getCachedTrackIds(chunk) }.getOrDefault(emptyList()) }
            .toSet()
        val missingIds = ownedIds.filterNot { it in alreadyCached }
        if (missingIds.isEmpty()) return@withContext 0

        // Persist matched search metadata immediately so local Room search can surface these songs
        // right away even if full album/artist detail enrichment fails or runs asynchronously.
        val fromSearch = missingIds.mapNotNull { hitById[it] }
        if (fromSearch.isNotEmpty()) {
            persistEnrichedTracks(fromSearch)
        }
        // Also fetch full track details (with canonical artist IDs and album summaries) for those
        // matched owned IDs when not recently attempted.
        val enrichedFromApi = runCatching {
            appleMusicScraper.fetchSongsByIds(missingIds)
        }.getOrDefault(emptyMap())
        if (enrichedFromApi.isNotEmpty()) {
            persistEnrichedTracks(enrichedFromApi.values)
        }
        val persistedIds = (fromSearch.map { it.trackId } + enrichedFromApi.keys).distinct()
        if (persistedIds.isNotEmpty()) {
            withContext(NonCancellable) {
                projectTracksToLibrary(persistedIds)
            }
        }
        persistedIds.size
    }

    suspend fun projectTracksToLibrary(
        trackIds: Collection<String>,
        reconcilePlaylists: Boolean = false
    ) = withContext(platformIoDispatcher) {
        val distinctTrackIds = trackIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        if (distinctTrackIds.isEmpty()) return@withContext

        val variants = distinctTrackIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getVariantsForTrackIds(chunk) }
        if (variants.isEmpty()) return@withContext

        val metaEntities = distinctTrackIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getTracksByIds(chunk) }
        val metaByTrackId = metaEntities.associateBy { it.trackId }

        val artistIds = metaEntities.asSequence()
            .flatMap { decodeStringListJson(it.artistCatalogIdsJson).asSequence() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        val appleArtistsById = artistIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getAppleArtistsByIds(chunk) }
            .associateBy { it.artistId }

        val albumIds = metaEntities.asSequence()
            .mapNotNull { it.albumCatalogId?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .toList()
        val appleAlbumsById = albumIds.chunked(900)
            .flatMap { chunk -> appleCatalogDao.getAppleAlbumsByIds(chunk) }
            .associateBy { it.albumId }

        val targetSongIds = distinctTrackIds.map { stableNegativeId("tg_song", it) }
        val existingSongsById = targetSongIds.chunked(900)
            .flatMap { chunk -> musicDao.getSongsByIdsForSync(chunk) }
            .associateBy { it.id }

        projectVariantGroupsToLibrary(
            allVariants = variants,
            metaByTrackId = metaByTrackId,
            appleArtistsById = appleArtistsById,
            appleAlbumsById = appleAlbumsById,
            existingSongsById = existingSongsById,
            deletedSongIds = emptyList(),
            reconcilePlaylists = reconcilePlaylists
        )
    }

    suspend fun refreshMusicLibraryProjection() = withContext(platformIoDispatcher) {
        val allVariants = appleCatalogDao.getAllVariants()
        val existingTelegramSongIds = musicDao.getSongIdsBySourceType(SourceType.TELEGRAM)

        if (allVariants.isEmpty()) {
            if (existingTelegramSongIds.isNotEmpty()) {
                musicDao.deleteSongsAndRelatedData(existingTelegramSongIds)
            }
            return@withContext
        }

        val existingSongsById = existingTelegramSongIds
            .chunked(900)
            .flatMap { chunk -> musicDao.getSongsByIdsForSync(chunk) }
            .associateBy { it.id }

        val enrichedRelations = appleCatalogDao.getCachedTracksWithVariants()
        val metaByTrackId = enrichedRelations.associate { it.track.trackId to it.track }
        val appleArtistsById = appleCatalogDao.getAllAppleArtists().associateBy { it.artistId }
        val appleAlbumsById = appleCatalogDao.getAllAppleAlbums().associateBy { it.albumId }
        val projectedTrackIds = allVariants.asSequence().map { it.appleTrackId }.distinct().toSet()
        val keepSongIds = projectedTrackIds.map { stableNegativeId("tg_song", it) }.toSet()
        val deletedSongIds = existingTelegramSongIds.filterNot { it in keepSongIds }

        projectVariantGroupsToLibrary(
            allVariants = allVariants,
            metaByTrackId = metaByTrackId,
            appleArtistsById = appleArtistsById,
            appleAlbumsById = appleAlbumsById,
            existingSongsById = existingSongsById,
            deletedSongIds = deletedSongIds,
            reconcilePlaylists = true
        )
    }

    private suspend fun projectVariantGroupsToLibrary(
        allVariants: List<TelegramTrackVariantEntity>,
        metaByTrackId: Map<String, AppleTrackEntity>,
        appleArtistsById: Map<String, AppleArtistEntity>,
        appleAlbumsById: Map<String, AppleAlbumEntity>,
        existingSongsById: Map<Long, SongEntity>,
        deletedSongIds: List<Long>,
        reconcilePlaylists: Boolean
    ) {
        val selectedChatTitle = tokenStore.getSelectedMusicChat()?.second ?: "Telegram Music"
        val dolbySupported = codecSupport.supportsDolbyEac3()
        val preferredCodec = userPreferencesRepository.telegramPreferredCodecFlow.first()

        val songsToUpsert = mutableListOf<SongEntity>()
        val albumsById = LinkedHashMap<Long, AlbumEntity>()
        val artistsById = LinkedHashMap<Long, ArtistEntity>()
        val crossRefs = mutableListOf<SongArtistCrossRef>()

        allVariants.groupBy { it.appleTrackId }.forEach { (trackId, variantEntities) ->
            val domainVariants = variantEntities.map { it.toDomainModel() }
            val preferred = AudioCodecVariantSelector.selectPreferredForPlayback(
                variants = domainVariants,
                dolbySupported = dolbySupported,
                preferredCodec = preferredCodec,
                isLocalFileAvailable = localFileExists
            ) ?: return@forEach
            val validLocalPath = preferred.localPath
                ?.takeIf { it.isNotBlank() && localFileExists(it) }
                .orEmpty()
            val meta = metaByTrackId[trackId]?.toDomainModel()

            val title = meta?.title?.takeIf { it.isNotBlank() }
                ?: preferred.fileName.substringBeforeLast('.').ifBlank { "Track $trackId" }
            val rawArtistCredit = meta?.artistName?.takeIf { it.isNotBlank() } ?: "Telegram Music"
            val cachedAlbum = meta?.albumCatalogId?.let { appleAlbumsById[it] }?.toDomainModel()
            val albumName = cachedAlbum?.title?.takeIf { it.isNotBlank() }
                ?: meta?.albumName?.takeIf { it.isNotBlank() }
                ?: selectedChatTitle
            val genre = meta?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: cachedAlbum?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }
            val artworkUrl = meta?.artworkUrl(1200) ?: cachedAlbum?.artworkUrl(1200)
            val releaseYear = (meta?.releaseDate ?: cachedAlbum?.releaseDate)?.take(4)?.toIntOrNull() ?: 0
            val durationMs = when {
                (meta?.durationMs ?: 0L) > 0L -> meta!!.durationMs
                preferred.durationSec > 0 -> preferred.durationSec * 1000L
                else -> 0L
            }

            // Build canonical individual artists when available from Apple catalog; otherwise fall
            // back cleanly per normalized credit string so collaboration strings never inherit an
            // individual artist's ID or overwrite their portrait.
            val canonicalArtists = meta?.artistCatalogIds
                ?.mapNotNull { id -> appleArtistsById[id]?.toDomainModel() }
                .orEmpty()
            val resolvedArtistEntries: List<Pair<Long, ArtistEntity>> = if (canonicalArtists.isNotEmpty()) {
                canonicalArtists.map { artist ->
                    val projId = stableNegativeId("tg_artist", artist.artistId)
                    projId to ArtistEntity(
                        id = projId,
                        name = artist.name,
                        trackCount = 0,
                        imageUrl = artist.artworkUrl(800)
                    )
                }
            } else {
                val fallbackKey = "name:${rawArtistCredit.lowercase()}"
                val projId = stableNegativeId("tg_artist", fallbackKey)
                listOf(
                    projId to ArtistEntity(
                        id = projId,
                        name = rawArtistCredit,
                        trackCount = 0,
                        imageUrl = null
                    )
                )
            }

            val primaryArtistId = resolvedArtistEntries.first().first
            val songId = stableNegativeId("tg_song", trackId)
            val albumKey = meta?.albumCatalogId?.takeIf { it.isNotBlank() }
                ?: "${rawArtistCredit.lowercase()}|${albumName.lowercase()}"
            val albumId = stableNegativeId("tg_album", albumKey)
            val albumPrimaryArtistId = cachedAlbum?.artistCatalogIds?.firstOrNull()
                ?.takeIf { it in appleArtistsById }
                ?.let { stableNegativeId("tg_artist", it) }
                ?: primaryArtistId
            val albumArtistCredit = cachedAlbum?.artistName?.takeIf { it.isNotBlank() } ?: rawArtistCredit

            val existing = existingSongsById[songId]
            val addedAt = variantEntities.maxOfOrNull { it.addedAt }?.takeIf { it > 0L }
                ?: Clock.System.now().toEpochMilliseconds()

            resolvedArtistEntries.forEachIndexed { index, (projArtistId, entity) ->
                val current = artistsById[projArtistId]
                artistsById[projArtistId] = if (current == null) {
                    entity
                } else {
                    current.copy(imageUrl = current.imageUrl ?: entity.imageUrl)
                }
                crossRefs += SongArtistCrossRef(
                    songId = songId,
                    artistId = projArtistId,
                    isPrimary = (index == 0)
                )
            }

            val currentAlbum = albumsById[albumId]
            albumsById[albumId] = AlbumEntity(
                id = albumId,
                title = albumName,
                artistName = albumArtistCredit,
                artistId = albumPrimaryArtistId,
                albumArtUriString = currentAlbum?.albumArtUriString ?: artworkUrl,
                songCount = 0,
                dateAdded = maxOf(currentAlbum?.dateAdded ?: 0L, addedAt),
                year = maxOf(currentAlbum?.year ?: 0, releaseYear),
                albumArtist = albumArtistCredit
            )

            val artistRefsForSong = resolvedArtistEntries.mapIndexed { index, (projArtistId, entity) ->
                ArtistRef(
                    id = projArtistId,
                    name = entity.name,
                    isPrimary = (index == 0)
                )
            }

            songsToUpsert += SongEntity(
                id = songId,
                title = title,
                artistName = rawArtistCredit,
                artistId = primaryArtistId,
                artistsJson = serializeArtistRefs(artistRefsForSong),
                albumArtist = albumArtistCredit,
                albumArtistId = albumPrimaryArtistId,
                albumName = albumName,
                albumId = albumId,
                contentUriString = buildTelegramStreamUri(
                    chatId = preferred.telegramChatId,
                    messageId = preferred.telegramMessageId,
                    fileId = preferred.fileId
                ),
                albumArtUriString = artworkUrl,
                duration = durationMs,
                genre = genre,
                filePath = validLocalPath,
                parentDirectoryPath = "",
                isFavorite = existing?.isFavorite ?: false,
                lyrics = existing?.lyrics,
                trackNumber = meta?.trackNumber ?: 0,
                discNumber = meta?.discNumber,
                year = releaseYear,
                dateAdded = addedAt,
                mimeType = AudioCodecVariantSelector.preferredMimeType(preferred.codec)
                    ?: preferred.mimeType?.takeIf { it.isNotBlank() }
                    ?: "audio/mp4",
                bitrate = estimateBitrateBps(
                    codec = preferred.codec,
                    fileSizeBytes = preferred.fileSizeBytes,
                    durationSec = preferred.durationSec
                ),
                sampleRate = if (preferred.codec == "alac") 44_100 else 48_000,
                sourceType = SourceType.TELEGRAM
            )
        }

        musicDao.incrementalSyncMusicData(
            songs = songsToUpsert,
            albums = albumsById.values.toList(),
            artists = artistsById.values.toList(),
            crossRefs = crossRefs,
            deletedSongIds = deletedSongIds
        )
        if (reconcilePlaylists) {
            reconcileImportedPlaylists()
        }
    }

    suspend fun markVariantLocalPath(trackId: String, codec: String, localPath: String) {
        appleCatalogDao.updateVariantLocalPath(trackId, codec, localPath)
    }

    fun buildTrackFromVariant(variant: AppleMusicAudioVariant): AppleMusicTrackWithVariants =
        AppleMusicTrackWithVariants(
            appleTrackId = variant.appleTrackId,
            metadata = null,
            variants = listOf(variant),
            preferredVariant = variant
        )

    companion object {
        const val APPLE_ROUTE_PREFIX = "apple:"
        const val APPLE_PLAYLIST_LOCAL_PREFIX = "apple_pl:"
        const val APPLE_PLAYLIST_SOURCE = "APPLE_MUSIC"
        private const val DETAIL_MEMORY_CACHE_CAPACITY = 64
        private const val METADATA_FLUSH_BATCH_SIZE = 50
        private const val INITIAL_BACKGROUND_ENRICH_CAP = 350
        private const val ON_DEMAND_ERROR_COOLDOWN_MS = 5L * 60L * 1000L
        private const val ON_DEMAND_UNRESOLVED_COOLDOWN_MS = 12L * 60L * 60L * 1000L
        private const val MAX_SEARCH_FALLBACK_PER_SYNC = 25
        private const val METADATA_RETRY_STRATEGY_VERSION = 3L
        private const val UNRESOLVED_RETRY_COOLDOWN_MS = 12L * 60L * 60L * 1000L
        private const val BACKFILL_STRATEGY_VERSION = 1L
        private const val UNRESOLVED_BACKFILL_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1000L

        internal fun normalizeTitleArtistKey(title: String, artistName: String): String {
            val cleanTitle = title.lowercase()
                .replace(Regex("""\((?:remaster|deluxe|live|from\s|feat|with\s|bonus)[^)]*\)"""), " ")
                .replace(Regex("""[^a-z0-9]+"""), " ")
                .trim()
            if (cleanTitle.isEmpty()) return ""
            val primaryArtist = artistName.lowercase()
                .split(Regex("""[,&]|feat\.?|ft\.?|and\b"""), limit = 2)
                .firstOrNull()
                ?.replace(Regex("""[^a-z0-9]+"""), "")
                ?.trim()
                .orEmpty()
            return "$cleanTitle|$primaryArtist"
        }

        internal data class FileNameSearchHint(
            val query: String,
            val tokens: Set<String>
        )

        private val TRAILING_CODEC_TAG_REGEX =
            Regex("""\s*\[(?:ALAC|AAC|FLAC|MP3|ATMOS|DOLBY[^\]]*|EC-?3)]\s*$""", RegexOption.IGNORE_CASE)
        private val LEADING_TRACK_NUM_REGEX = Regex("""^\s*\d{1,3}(?:\s*\.\s*|\s*_\s*|\s+-\s+)""")
        private val FROM_PARENTHETICAL_REGEX = Regex("""\(?\s*from\s+[^)]+\)?""", RegexOption.IGNORE_CASE)
        private val TOKEN_SPLIT_REGEX = Regex("""[^a-z0-9]+""")

        internal fun parseSearchHintFromFileName(fileName: String): FileNameSearchHint? {
            var base = fileName.substringBeforeLast('.')
                .replace(TRAILING_CODEC_TAG_REGEX, "")
                .replace(LEADING_TRACK_NUM_REGEX, "")
                .replace('_', ' ')
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (base.isBlank()) return null

            val tokens = base.lowercase()
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.length >= 3 && it != "from" }
                .toSet()

            val dashIdx = base.indexOf(" - ")
            val query = if (dashIdx > 0) {
                val titlePart = base.substring(0, dashIdx)
                    .replace(FROM_PARENTHETICAL_REGEX, " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                val artistPart = base.substring(dashIdx + 3).trim()
                "$titlePart $artistPart".trim()
            } else {
                val beforeFrom = base.split(Regex("""\bfrom\b""", RegexOption.IGNORE_CASE), limit = 2)
                    .firstOrNull()
                    ?.trim()
                    .orEmpty()
                beforeFrom.ifBlank {
                    base.split(' ').filter { !it.equals("from", ignoreCase = true) }.take(5).joinToString(" ")
                }
            }.trim()

            return query.takeIf { it.isNotBlank() }?.let { FileNameSearchHint(query = it, tokens = tokens) }
        }

        fun buildTelegramStreamUri(chatId: Long, messageId: Long, fileId: Int): String =
            "tg://chat/$chatId/msg/$messageId?file=$fileId"

        fun stableNegativeId(namespace: String, key: String): Long {
            val digest = "$namespace:$key".encodeUtf8().sha256().toByteArray()
            var raw = 0L
            for (i in 0 until 8) {
                raw = (raw shl 8) or (digest[i].toLong() and 0xffL)
            }
            val positive = (raw ushr 2) + 10_000_000L
            return -positive
        }

        private fun estimateBitrateBps(codec: String, fileSizeBytes: Long, durationSec: Int): Int? {
            if (fileSizeBytes > 0L && durationSec > 0) {
                return ((fileSizeBytes * 8L) / durationSec).toInt().coerceAtLeast(64_000)
            }
            return when (codec.lowercase()) {
                "alac" -> 1_411_000
                "ec-3" -> 768_000
                "aac" -> 256_000
                else -> null
            }
        }
    }
}
