package com.hitarashi.multibox.shared.presentation.viewmodel

import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.data.model.LyricsSourcePreference
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.LyricsSearchResult
import com.hitarashi.multibox.data.repository.LyricsSearchStreamEvent
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.repository.NoLyricsFoundException
import com.hitarashi.multibox.lyrics.LyricsAutoTranslationHeuristics
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import com.hitarashi.multibox.presentation.viewmodel.LyricsSearchUiState
import com.hitarashi.multibox.presentation.viewmodel.OwnerStack
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.utils.LyricsUtils
import com.hitarashi.multibox.utils.ValidatedLyricsImport
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Callback interface for lyrics loading results.
 * Used to update StablePlayerState in PlayerViewModel.
 */
interface LyricsLoadCallback {
    fun onLoadingStarted(songId: String)
    fun onLyricsLoaded(songId: String, lyrics: Lyrics?)
}

/**
 * Manages online-only cached lyrics loading, live multi-provider search state, and sync offset.
 */
open class LyricsStateHolder(
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val lyricsAlreadyAvailableResId: Int = 0
) {
    private var scope: CoroutineScope? = null
    private var loadingJob: Job? = null
    private var prefetchJob: Job? = null
    private var autoTranslateJob: Job? = null
    private var loadingScope: CoroutineScope? = null
    private var pendingLoad: Pair<Song, LyricsSourcePreference>? = null
    private var loadCallback: LyricsLoadCallback? = null
    private val owners = OwnerStack<Pair<CoroutineScope, LyricsLoadCallback>> { it.first }

    private val _currentSongSyncOffset = MutableStateFlow(0)
    val currentSongSyncOffset: StateFlow<Int> = _currentSongSyncOffset.asStateFlow()

    private val _searchUiState = MutableStateFlow<LyricsSearchUiState>(LyricsSearchUiState.Idle)
    val searchUiState: StateFlow<LyricsSearchUiState> = _searchUiState.asStateFlow()

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics: StateFlow<Boolean> = _isTranslatingLyrics.asStateFlow()

    private val _songUpdates = MutableSharedFlow<Pair<Song, Lyrics?>>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val songUpdates = _songUpdates.asSharedFlow()

    private val _messageEvents = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val messageEvents = _messageEvents.asSharedFlow()

    fun initialize(
        coroutineScope: CoroutineScope,
        callback: LyricsLoadCallback,
        stablePlayerState: StateFlow<StablePlayerState>
    ) {
        owners.push(coroutineScope to callback)
        scope = coroutineScope
        loadCallback = callback

        coroutineScope.launch {
            stablePlayerState
                .map { it.currentSong?.id }
                .distinctUntilChanged()
                .collect { songId ->
                    if (songId != null) {
                        updateSyncOffsetForSong(songId)
                    }
                }
        }

        coroutineScope.launch {
            combine(
                userPreferencesRepository.autoTranslateLyricsEnabledFlow,
                userPreferencesRepository.lyricsTranslationTargetLanguageFlow
            ) { autoTranslate, targetLang ->
                autoTranslate to targetLang
            }
                .distinctUntilChanged()
                .drop(1)
                .collect { (autoTranslate, targetLang) ->
                    val currentState = stablePlayerState.value
                    val currentSong = currentState.currentSong ?: return@collect
                    val currentLyrics = currentState.lyrics ?: return@collect
                    val refreshed = withContext(platformIoDispatcher) {
                        musicRepository.getLyrics(currentSong, forceRefresh = false)
                    } ?: currentLyrics
                    if (refreshed != currentLyrics) {
                        _songUpdates.emit(currentSong to refreshed)
                    }
                    if (autoTranslate) {
                        scheduleAutoTranslateIfNeeded(currentSong, refreshed, targetLang)
                    }
                }
        }
    }

    fun loadLyricsForSong(song: Song, sourcePreference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST) {
        loadingJob?.cancel()
        autoTranslateJob?.cancel()
        val targetSongId = song.id
        val request = song to sourcePreference
        pendingLoad = request
        loadingScope = scope

        loadingJob = scope?.launch {
            loadCallback?.onLoadingStarted(targetSongId)

            val fetchedLyrics = try {
                withContext(platformIoDispatcher) {
                    musicRepository.getLyricsWithUpdates(
                        song = song,
                        forceRefresh = false,
                        onIntermediateLyrics = { intermediate ->
                            loadCallback?.onLyricsLoaded(targetSongId, intermediate)
                        }
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            }

            if (pendingLoad === request) pendingLoad = null
            loadCallback?.onLyricsLoaded(targetSongId, fetchedLyrics)
            if (fetchedLyrics != null) {
                scheduleAutoTranslateIfNeeded(song, fetchedLyrics)
            }
        }
    }

    fun cancelLoading() {
        loadingJob?.cancel()
        prefetchJob?.cancel()
        autoTranslateJob?.cancel()
        pendingLoad = null
    }

    /**
     * Warm-fetches and caches lyrics for the upcoming queue track in the background without
     * mutating current-track UI state. Waits briefly so active playback lookup goes first.
     */
    fun prefetchLyricsForSong(song: Song, delayMs: Long = 1_500L) {
        prefetchJob?.cancel()
        prefetchJob = scope?.launch {
            if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
            runCatching {
                withContext(platformIoDispatcher) {
                    musicRepository.getLyrics(
                        song = song,
                        sourcePreference = LyricsSourcePreference.API_FIRST,
                        forceRefresh = false
                    )
                }
            }
        }
    }

    fun setSyncOffset(songId: String, offsetMs: Int) {
        scope?.launch {
            userPreferencesRepository.setLyricsSyncOffset(songId, offsetMs)
            _currentSongSyncOffset.value = offsetMs
        }
    }

    suspend fun updateSyncOffsetForSong(songId: String) {
        val offset = userPreferencesRepository.getLyricsSyncOffset(songId)
        _currentSongSyncOffset.value = offset
    }

    fun resetSearchState() {
        _searchUiState.value = LyricsSearchUiState.Idle
    }

    fun fetchLyricsForSong(
        song: Song,
        forcePickResults: Boolean,
        sourcePreference: LyricsSourcePreference = LyricsSourcePreference.API_FIRST,
        contextHelper: (Int) -> String
    ) {
        loadingJob?.cancel()
        pendingLoad = null
        loadingScope = scope
        loadingJob = scope?.launch {
            _searchUiState.value = LyricsSearchUiState.Loading

            if (!forcePickResults) {
                val storedLyrics = withContext(platformIoDispatcher) {
                    musicRepository.getStoredLyrics(song)
                }
                if (storedLyrics != null) {
                    val (lyrics, rawLyrics) = storedLyrics
                    _searchUiState.value = LyricsSearchUiState.Success(lyrics)
                    _songUpdates.emit(song.withPersistedLyrics(rawLyrics, refreshedAlbumArtUri = null) to lyrics)
                    val alreadyAvailableMessage = if (lyricsAlreadyAvailableResId != 0) {
                        contextHelper(lyricsAlreadyAvailableResId)
                    } else {
                        "Lyrics already available"
                    }
                    _messageEvents.emit(alreadyAvailableMessage)
                    return@launch
                }

                musicRepository.getLyricsFromRemote(song)
                    .onSuccess { (lyrics, rawLyrics) ->
                        _searchUiState.value = LyricsSearchUiState.Success(lyrics)
                        _songUpdates.emit(song.withPersistedLyrics(rawLyrics, refreshedAlbumArtUri = null) to lyrics)
                    }
                    .onFailure { error ->
                        if (error is NoLyricsFoundException) {
                            streamSearchIntoUi(
                                queryLabel = "${song.title} ${song.displayArtist}".trim(),
                                song = song,
                                titleOverride = null,
                                artistOverride = null
                            )
                        } else {
                            handleError(error)
                        }
                    }
            } else {
                streamSearchIntoUi(
                    queryLabel = "${song.title} ${song.displayArtist}".trim(),
                    song = song,
                    titleOverride = null,
                    artistOverride = null
                )
            }
        }
    }

    fun searchLyricsManually(title: String, artist: String?) {
        if (title.isBlank()) return
        loadingJob?.cancel()
        pendingLoad = null
        loadingScope = scope
        val queryLabel = listOfNotNull(
            title.trim().takeIf { it.isNotBlank() },
            artist?.trim()?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
        loadingJob = scope?.launch {
            _searchUiState.value = LyricsSearchUiState.Loading
            streamSearchIntoUi(
                queryLabel = queryLabel,
                song = null,
                titleOverride = title.trim(),
                artistOverride = artist?.trim()
            )
        }
    }

    private suspend fun streamSearchIntoUi(
        queryLabel: String,
        song: Song?,
        titleOverride: String?,
        artistOverride: String?
    ) {
        val started = mutableSetOf<String>()
        val completed = mutableSetOf<String>()
        val results = mutableListOf<LyricsSearchResult>()
        val seenKeys = mutableSetOf<String>()
        var anyFailed = false

        try {
            musicRepository.streamRemoteLyricsSearch(
                song = song,
                titleOverride = titleOverride,
                artistOverride = artistOverride
            ).collect { event ->
                when (event) {
                    is LyricsSearchStreamEvent.ProviderStarted -> started += event.providerId
                    is LyricsSearchStreamEvent.CandidateFound -> {
                        if (seenKeys.add(event.result.uniqueKey)) {
                            results += event.result
                        }
                    }
                    is LyricsSearchStreamEvent.ProviderCompleted -> {
                        completed += event.providerId
                        if (event.failed) anyFailed = true
                    }
                }

                if (results.isNotEmpty()) {
                    val sorted = results.sortedByDescending { it.timingTier }.toImmutableList()
                    _searchUiState.value = LyricsSearchUiState.PickResult(
                        query = queryLabel,
                        results = sorted,
                        isSearchingMore = completed.size < started.size,
                        completedProviders = completed.size,
                        totalProviders = started.size
                    )
                }
            }

            if (results.isEmpty()) {
                if (anyFailed) {
                    _searchUiState.value = LyricsSearchUiState.Error(
                        message = "Network error while checking lyrics providers. Please try again.",
                        query = queryLabel
                    )
                } else {
                    _searchUiState.value = LyricsSearchUiState.NotFound("Lyrics not found")
                }
            } else {
                val sorted = results.sortedByDescending { it.timingTier }.toImmutableList()
                _searchUiState.value = LyricsSearchUiState.PickResult(
                    query = queryLabel,
                    results = sorted,
                    isSearchingMore = false,
                    completedProviders = completed.size,
                    totalProviders = started.size
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            handleError(error)
        }
    }

    fun acceptLyricsSearchResult(result: LyricsSearchResult, currentSong: Song) {
        scope?.launch {
            val savedLyrics = result.lyrics.copy(
                areFromRemote = true,
                providerName = result.providerName,
                providerUrl = result.providerUrl,
                author = result.author,
                authorUrl = result.authorUrl,
                timingTier = result.timingTier
            )
            _searchUiState.value = LyricsSearchUiState.Success(savedLyrics)
            musicRepository.savePickedLyrics(currentSong, result)
            val updatedSong = currentSong.withPersistedLyrics(result.rawLyrics, refreshedAlbumArtUri = null)
            _songUpdates.emit(updatedSong to savedLyrics)
        }
    }

    fun importLyricsFromFile(songId: Long, validatedImport: ValidatedLyricsImport, currentSong: Song?) {
        scope?.launch {
            val sanitizedContent = validatedImport.sanitizedContent
            val parsedLyrics = validatedImport.parsedLyrics
            musicRepository.updateLyrics(songId, sanitizedContent)

            if (currentSong != null && currentSong.id.toLongOrNull() == songId) {
                val updatedSong = currentSong.withPersistedLyrics(sanitizedContent, refreshedAlbumArtUri = null)
                _songUpdates.emit(updatedSong to parsedLyrics.takeIf(::hasValidLyrics))
            }

            _messageEvents.emit("Lyrics imported successfully!")
        }
    }

    fun resetLyrics(songId: Long) {
        resetSearchState()
        scope?.launch {
            musicRepository.resetLyrics(songId)
            _songUpdates.emit(Song.emptySong().copy(id = songId.toString()) to null)
        }
    }

    fun resetAllLyrics() {
        resetSearchState()
        scope?.launch {
            musicRepository.resetAllLyrics()
        }
    }

    fun translateLyricsForSong(
        song: Song,
        lyrics: Lyrics,
        targetLanguageCode: String
    ) {
        if (_isTranslatingLyrics.value) return
        val targetName = LyricsTranslationLanguages.displayNameFor(targetLanguageCode)
        scope?.launch {
            _isTranslatingLyrics.value = true
            try {
                musicRepository.translateLyrics(song, lyrics, targetLanguageCode)
                    .onSuccess { translated ->
                        userPreferencesRepository.setShowLyricsTranslation(true)
                        userPreferencesRepository.setLyricsTranslationTargetLanguage(targetLanguageCode)
                        _songUpdates.emit(song to translated)
                        _messageEvents.emit("Lyrics translated to $targetName")
                    }
                    .onFailure {
                        _messageEvents.emit("Could not translate lyrics. Check connection and try again.")
                    }
            } finally {
                _isTranslatingLyrics.value = false
            }
        }
    }

    private fun scheduleAutoTranslateIfNeeded(
        song: Song,
        lyrics: Lyrics,
        targetLanguageCodeOverride: String? = null
    ) {
        autoTranslateJob?.cancel()
        autoTranslateJob = scope?.launch {
            val autoEnabled = userPreferencesRepository.autoTranslateLyricsEnabledFlow.first()
            if (!autoEnabled) return@launch
            val targetLang = targetLanguageCodeOverride
                ?: userPreferencesRepository.lyricsTranslationTargetLanguageFlow.first()
            val sourceLines = extractPrimarySourceLines(lyrics)
            if (!LyricsAutoTranslationHeuristics.shouldAutoTranslate(sourceLines, targetLang)) {
                return@launch
            }
            musicRepository.translateLyrics(song, lyrics, targetLang)
                .onSuccess { translated ->
                    if (translated != lyrics) {
                        _songUpdates.emit(song to translated)
                    }
                }
        }
    }

    private fun extractPrimarySourceLines(lyrics: Lyrics): List<String> {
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

    private fun handleError(error: Throwable) {
        _searchUiState.value = if (error is NoLyricsFoundException) {
            LyricsSearchUiState.NotFound("Lyrics not found")
        } else {
            LyricsSearchUiState.Error(error.message ?: "Unknown error")
        }
    }

    private fun hasValidLyrics(lyrics: Lyrics?): Boolean {
        if (lyrics == null) return false
        return !lyrics.synced.isNullOrEmpty() || !lyrics.plain.isNullOrEmpty()
    }

    fun onCleared(owner: CoroutineScope) {
        owners.remove(owner) { next ->
            if (next == null) loadingJob?.cancel()
            scope = next?.first
            loadCallback = next?.second
        }
        if (loadingScope === owner) {
            val interrupted = pendingLoad
            loadingJob = null
            loadingScope = null
            pendingLoad = null
            if (interrupted != null && scope != null) {
                loadLyricsForSong(interrupted.first, interrupted.second)
            }
        }
    }
}

fun Song.withPersistedLyrics(rawLyrics: String, refreshedAlbumArtUri: String?): Song {
    return copy(
        lyrics = rawLyrics,
        albumArtUriString = refreshedAlbumArtUri ?: albumArtUriString
    )
}
