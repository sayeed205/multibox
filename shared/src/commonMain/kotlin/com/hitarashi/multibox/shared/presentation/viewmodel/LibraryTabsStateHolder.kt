package com.hitarashi.multibox.shared.presentation.viewmodel

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.toLibraryTabIdOrNull
import com.hitarashi.multibox.utils.traceSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryTabsStateHolder {
    fun showSortingSheet(isSortingSheetVisible: MutableStateFlow<Boolean>) {
        isSortingSheetVisible.value = true
    }

    fun hideSortingSheet(isSortingSheetVisible: MutableStateFlow<Boolean>) {
        isSortingSheetVisible.value = false
    }

    fun onLibraryTabSelected(
        tabIndex: Int,
        libraryTabs: List<String>,
        loadedTabs: MutableStateFlow<Set<String>>,
        currentLibraryTabId: MutableStateFlow<LibraryTabId>,
        saveLastTabIndex: suspend (Int) -> Unit,
        scope: CoroutineScope,
        loadSongs: () -> Unit,
        loadAlbums: () -> Unit,
        loadArtists: () -> Unit,
        loadFolders: () -> Unit
    ): Unit = traceSection("PlayerViewModel.onLibraryTabSelected") {
        scope.launch { saveLastTabIndex(tabIndex) }

        val tabIdentifier = libraryTabs.getOrNull(tabIndex) ?: return
        val tabId = tabIdentifier.toLibraryTabIdOrNull() ?: LibraryTabId.SONGS
        currentLibraryTabId.value = tabId

        if (loadedTabs.value.contains(tabIdentifier)) {
            Logger.d(tag = "PlayerViewModel") { "Tab '$tabIdentifier' already loaded. Skipping data load." }
            return
        }

        Logger.d(tag = "PlayerViewModel") { "Tab '$tabIdentifier' selected. Attempting to load data." }
        scope.launch {
            traceSection("PlayerViewModel.onLibraryTabSelected_coroutine_load") {
                when (tabId) {
                    LibraryTabId.SONGS -> loadSongs()
                    LibraryTabId.ALBUMS -> loadAlbums()
                    LibraryTabId.ARTISTS -> loadArtists()
                    LibraryTabId.FOLDERS -> loadFolders()
                    else -> Unit
                }
                loadedTabs.update { currentTabs -> currentTabs + tabIdentifier }
                Logger.d(tag = "PlayerViewModel") { "Tab '$tabIdentifier' marked as loaded. Current loaded tabs: ${loadedTabs.value}" }
            }
        }
    }
}
