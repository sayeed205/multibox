package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.PlatformAudioCodecSupport
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.utils.MultiboxDirectories
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class CatalogCodecFilter(val label: String) {
    ALL("All"),
    DOWNLOADED("Offline"),
    ATMOS("Atmos"),
    ALAC("ALAC"),
    AAC("AAC"),
    UNRESOLVED("Pending")
}

data class TelegramCatalogUiState(
    val isTelegramConnected: Boolean = false,
    val botHandle: String? = null,
    val selectedChatId: Long? = null,
    val selectedChatTitle: String? = null,
    val assignedMusicChannels: List<TelegramChatSummary> = emptyList(),
    val isSyncingCatalog: Boolean = false,
    val dolbyEac3Supported: Boolean = false,
    val liveProfileMusicEnabled: Boolean = false,
    val preferredCodec: TelegramPreferredCodec = TelegramPreferredCodec.AUTO,
    val codecFilter: CatalogCodecFilter = CatalogCodecFilter.ALL,
    val searchQuery: String = "",
    val tracks: List<AppleMusicTrackWithVariants> = emptyList(),
    val filteredTracks: List<AppleMusicTrackWithVariants> = emptyList(),
    val downloadStates: Map<TelegramVariantKey, TelegramDownloadState> = emptyMap(),
    val cachedMetadataCount: Int = 0,
    val variantCount: Int = 0,
    val downloadedCount: Int = 0,
    val downloadedSizeBytes: Long = 0L,
    val lastSyncReport: CatalogSyncReport? = null,
    val errorMessage: String? = null,
    val storageRootLabel: String = MultiboxDirectories.RELATIVE_MUSIC_SEGMENT
)

private data class CatalogControlState(
    val selectedChatId: Long? = null,
    val selectedChatTitle: String? = null,
    val isSyncingCatalog: Boolean = false,
    val codecFilter: CatalogCodecFilter = CatalogCodecFilter.ALL,
    val searchQuery: String = "",
    val lastSyncReport: CatalogSyncReport? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class TelegramCatalogViewModel @Inject constructor(
    private val telegramAuthGateway: TelegramAuthGateway,
    private val catalogRepository: AppleCatalogRepository,
    codecSupport: PlatformAudioCodecSupport,
    private val downloadManager: TelegramDownloadManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    telegramChannelNotificationCoordinator: com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator
) : ViewModel() {

    private val dolbySupported = codecSupport.supportsDolbyEac3()
    private val controlState = MutableStateFlow(CatalogControlState())

    val uiState: StateFlow<TelegramCatalogUiState> = combine(
        combine(
            telegramAuthGateway.authState,
            catalogRepository.observeBotBinding(),
            catalogRepository.observeCatalogTracks()
        ) { authState, binding, tracks -> Triple(authState, binding, tracks) },
        combine(
            catalogRepository.observeCachedTrackCount(),
            catalogRepository.observeVariantCount(),
            userPreferencesRepository.telegramPreferredCodecFlow,
            userPreferencesRepository.telegramLiveProfileMusicEnabledFlow
        ) { cached, variantCount, prefCodec, liveProfileMusic ->
            listOf(cached, variantCount, prefCodec, liveProfileMusic)
        },
        downloadManager.downloadStates,
        combine(
            controlState,
            telegramChannelNotificationCoordinator.isForegroundSyncing
        ) { ctrl, fgSyncing -> ctrl to fgSyncing }
    ) { (authState, binding, tracks), prefsTuple, downloadStates, (ctrl, fgSyncing) ->
        val cachedCount = prefsTuple[0] as Int
        val variantCount = prefsTuple[1] as Int
        val prefCodec = prefsTuple[2] as TelegramPreferredCodec
        val liveProfileMusic = prefsTuple[3] as Boolean
        val assignedMusic = binding?.channels
            .orEmpty()
            .filter { it.purpose == TelegramChannelPurpose.MUSIC }
            .map { TelegramChatSummary(chatId = it.chatId, title = it.title, isChannel = true) }

        val resolvedChat = assignedMusic.firstOrNull { it.chatId == ctrl.selectedChatId }
            ?: assignedMusic.firstOrNull()
        val effectiveChatId = resolvedChat?.chatId ?: ctrl.selectedChatId
        val effectiveChatTitle = resolvedChat?.title ?: ctrl.selectedChatTitle

        val downloadedVariants = tracks
            .flatMap { it.variants }
            .filter { variant ->
                val path = variant.localPath?.takeIf { it.isNotBlank() } ?: return@filter false
                File(path).exists()
            }
        val downloadedSizeBytes = downloadedVariants.sumOf { variant ->
            variant.localPath?.let { path -> File(path).length().takeIf { len -> len > 0L } }
                ?: variant.fileSizeBytes
        }

        val byCodec = when (ctrl.codecFilter) {
            CatalogCodecFilter.ALL -> tracks
            CatalogCodecFilter.DOWNLOADED -> tracks.filter { track ->
                track.variants.any { !it.localPath.isNullOrBlank() && File(it.localPath!!).exists() }
            }
            CatalogCodecFilter.ATMOS -> tracks.filter { track ->
                track.variants.any { AudioCodecVariantSelector.isDolbyCodec(it.codec) }
            }
            CatalogCodecFilter.ALAC -> tracks.filter { track ->
                track.variants.any { it.codec.equals("alac", ignoreCase = true) }
            }
            CatalogCodecFilter.AAC -> tracks.filter { track ->
                track.variants.any { it.codec.equals("aac", ignoreCase = true) }
            }
            CatalogCodecFilter.UNRESOLVED -> tracks.filter { it.metadata == null }
        }

        val cleanQuery = ctrl.searchQuery.trim()
        val filtered = if (cleanQuery.isBlank()) {
            byCodec
        } else {
            val q = cleanQuery.lowercase()
            byCodec.filter { track ->
                val meta = track.metadata
                (meta?.title?.lowercase()?.contains(q) == true) ||
                    (meta?.artistName?.lowercase()?.contains(q) == true) ||
                    (meta?.albumName?.lowercase()?.contains(q) == true) ||
                    track.variants.any { it.fileName.lowercase().contains(q) }
            }
        }

        TelegramCatalogUiState(
            isTelegramConnected = authState is TelegramAuthState.Ready,
            botHandle = binding?.bot?.username?.let { "@$it" } ?: binding?.bot?.title,
            selectedChatId = effectiveChatId,
            selectedChatTitle = effectiveChatTitle,
            assignedMusicChannels = assignedMusic,
            isSyncingCatalog = ctrl.isSyncingCatalog || fgSyncing,
            dolbyEac3Supported = dolbySupported,
            liveProfileMusicEnabled = liveProfileMusic,
            preferredCodec = prefCodec,
            codecFilter = ctrl.codecFilter,
            searchQuery = ctrl.searchQuery,
            tracks = tracks,
            filteredTracks = filtered,
            downloadStates = downloadStates,
            cachedMetadataCount = cachedCount,
            variantCount = variantCount,
            downloadedCount = downloadedVariants.size,
            downloadedSizeBytes = downloadedSizeBytes,
            lastSyncReport = ctrl.lastSyncReport,
            errorMessage = ctrl.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TelegramCatalogUiState(dolbyEac3Supported = dolbySupported)
    )

    init {
        viewModelScope.launch {
            catalogRepository.getSelectedChat()?.let { (chatId, title) ->
                controlState.update { it.copy(selectedChatId = chatId, selectedChatTitle = title) }
            }
        }
    }

    fun selectAndSyncAssignedChannel(chat: TelegramChatSummary) {
        viewModelScope.launch {
            controlState.update {
                it.copy(
                    selectedChatId = chat.chatId,
                    selectedChatTitle = chat.title,
                    isSyncingCatalog = true,
                    errorMessage = null
                )
            }
            catalogRepository.syncTelegramChat(chat.chatId, chat.title).fold(
                onSuccess = { report ->
                    controlState.update {
                        it.copy(isSyncingCatalog = false, lastSyncReport = report)
                    }
                },
                onFailure = { err ->
                    controlState.update {
                        it.copy(
                            isSyncingCatalog = false,
                            errorMessage = err.localizedMessage ?: "Failed to sync catalog."
                        )
                    }
                }
            )
        }
    }

    fun resyncSelectedChat() {
        val current = uiState.value
        val chatId = current.selectedChatId ?: return
        val title = current.selectedChatTitle ?: "Music Channel"
        selectAndSyncAssignedChannel(TelegramChatSummary(chatId = chatId, title = title, isChannel = true))
    }

    fun retryMissingMetadata() {
        if (controlState.value.isSyncingCatalog) return
        viewModelScope.launch {
            controlState.update { it.copy(isSyncingCatalog = true, errorMessage = null) }
            runCatching { catalogRepository.fetchMissingMetadata() }.fold(
                onSuccess = { (fetched, unresolved, cachedHits) ->
                    controlState.update {
                        it.copy(
                            isSyncingCatalog = false,
                            lastSyncReport = CatalogSyncReport(
                                scannedMessages = it.lastSyncReport?.scannedMessages ?: 0,
                                parsedVariants = uiState.value.variantCount,
                                cachedHits = cachedHits,
                                fetchedFromApple = fetched,
                                unresolvedTrackIds = unresolved
                            )
                        )
                    }
                },
                onFailure = { err ->
                    controlState.update {
                        it.copy(
                            isSyncingCatalog = false,
                            errorMessage = err.localizedMessage ?: "Apple Music lookup failed."
                        )
                    }
                }
            )
        }
    }

    fun setCodecFilter(filter: CatalogCodecFilter) {
        controlState.update { it.copy(codecFilter = filter) }
    }

    fun setSearchQuery(query: String) {
        controlState.update { it.copy(searchQuery = query) }
    }

    fun setPreferredCodec(codec: TelegramPreferredCodec) {
        viewModelScope.launch {
            catalogRepository.setPreferredCodecAndRefresh(codec)
        }
    }

    fun setLiveProfileMusicEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTelegramLiveProfileMusicEnabled(enabled)
        }
    }

    fun downloadTrack(trackId: String, codec: String? = null) {
        viewModelScope.launch {
            downloadManager.enqueueDownload(trackId, codec)
        }
    }

    fun cancelDownload(trackId: String, codec: String) {
        downloadManager.cancelDownload(trackId, codec)
    }

    fun deleteTrackDownload(trackId: String, codec: String) {
        viewModelScope.launch {
            downloadManager.deleteDownload(trackId, codec)
        }
    }

    fun downloadAllFilteredTracks() {
        val ids = uiState.value.filteredTracks.map { it.appleTrackId }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            downloadManager.enqueueBatchDownload(ids)
        }
    }

    fun clearAllDownloads() {
        viewModelScope.launch {
            downloadManager.deleteAllDownloads()
        }
    }

    fun dismissError() {
        controlState.update { it.copy(errorMessage = null) }
    }
}
