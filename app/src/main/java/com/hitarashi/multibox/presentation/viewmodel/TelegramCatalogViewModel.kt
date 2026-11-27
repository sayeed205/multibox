package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.core.model.applemusic.AudioCodecVariantSelector
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.CatalogSyncReport
import com.hitarashi.multibox.data.applemusic.PlatformAudioCodecSupport
import com.hitarashi.multibox.utils.MultiboxDirectories
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CatalogCodecFilter(val label: String) {
    ALL("All"),
    ATMOS("Atmos"),
    ALAC("ALAC"),
    AAC("AAC"),
    UNRESOLVED("Pending")
}

data class TelegramCatalogUiState(
    val isTelegramConnected: Boolean = false,
    val selectedChatId: Long? = null,
    val selectedChatTitle: String? = null,
    val accessibleChats: List<TelegramChatSummary> = emptyList(),
    val isLoadingChats: Boolean = false,
    val isSyncingCatalog: Boolean = false,
    val dolbyEac3Supported: Boolean = false,
    val codecFilter: CatalogCodecFilter = CatalogCodecFilter.ALL,
    val tracks: List<AppleMusicTrackWithVariants> = emptyList(),
    val filteredTracks: List<AppleMusicTrackWithVariants> = emptyList(),
    val cachedMetadataCount: Int = 0,
    val variantCount: Int = 0,
    val lastSyncReport: CatalogSyncReport? = null,
    val errorMessage: String? = null,
    val storageRootLabel: String = MultiboxDirectories.RELATIVE_ROOT_SEGMENT
)

private data class CatalogControlState(
    val selectedChatId: Long? = null,
    val selectedChatTitle: String? = null,
    val accessibleChats: List<TelegramChatSummary> = emptyList(),
    val isLoadingChats: Boolean = false,
    val isSyncingCatalog: Boolean = false,
    val codecFilter: CatalogCodecFilter = CatalogCodecFilter.ALL,
    val lastSyncReport: CatalogSyncReport? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class TelegramCatalogViewModel @Inject constructor(
    private val telegramAuthGateway: TelegramAuthGateway,
    private val catalogRepository: AppleCatalogRepository,
    codecSupport: PlatformAudioCodecSupport
) : ViewModel() {

    private val dolbySupported = codecSupport.supportsDolbyEac3()
    private val controlState = MutableStateFlow(CatalogControlState())

    val uiState: StateFlow<TelegramCatalogUiState> = combine(
        telegramAuthGateway.authState,
        catalogRepository.observeCatalogTracks(),
        catalogRepository.observeCachedTrackCount(),
        catalogRepository.observeVariantCount(),
        controlState
    ) { authState, tracks, cachedCount, variantCount, ctrl ->
        val filtered = when (ctrl.codecFilter) {
            CatalogCodecFilter.ALL -> tracks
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

        TelegramCatalogUiState(
            isTelegramConnected = authState is TelegramAuthState.Ready,
            selectedChatId = ctrl.selectedChatId,
            selectedChatTitle = ctrl.selectedChatTitle,
            accessibleChats = ctrl.accessibleChats,
            isLoadingChats = ctrl.isLoadingChats,
            isSyncingCatalog = ctrl.isSyncingCatalog,
            dolbyEac3Supported = dolbySupported,
            codecFilter = ctrl.codecFilter,
            tracks = tracks,
            filteredTracks = filtered,
            cachedMetadataCount = cachedCount,
            variantCount = variantCount,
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

    fun loadAccessibleChats() {
        if (controlState.value.isLoadingChats) return
        viewModelScope.launch {
            controlState.update { it.copy(isLoadingChats = true, errorMessage = null) }
            catalogRepository.listAccessibleChats(limit = 60).fold(
                onSuccess = { chats ->
                    controlState.update { it.copy(isLoadingChats = false, accessibleChats = chats) }
                },
                onFailure = { err ->
                    controlState.update {
                        it.copy(
                            isLoadingChats = false,
                            errorMessage = err.localizedMessage ?: "Unable to load Telegram chats."
                        )
                    }
                }
            )
        }
    }

    fun selectAndSyncChat(chat: TelegramChatSummary) {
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
        val chatId = controlState.value.selectedChatId ?: return
        val title = controlState.value.selectedChatTitle ?: "Telegram Channel"
        selectAndSyncChat(TelegramChatSummary(chatId = chatId, title = title, isChannel = true))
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

    fun dismissError() {
        controlState.update { it.copy(errorMessage = null) }
    }
}
