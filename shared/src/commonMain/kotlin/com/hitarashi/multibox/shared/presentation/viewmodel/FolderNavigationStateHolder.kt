package com.hitarashi.multibox.shared.presentation.viewmodel

import com.hitarashi.multibox.data.model.MusicFolder
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.presentation.viewmodel.PlayerUiState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class FolderNavigationStateHolder {
    fun setFoldersPlaylistViewState(
        isPlaylistView: Boolean,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit)
    ) {
        updateUiState { currentState ->
            if (currentState.isFoldersPlaylistView == isPlaylistView) {
                return@updateUiState currentState
            }
            currentState.copy(
                isFoldersPlaylistView = isPlaylistView,
                currentFolderPath = null,
                currentFolder = null
            )
        }
    }

    fun navigateToFolder(
        path: String,
        getUiState: () -> PlayerUiState,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
        cachedSongsById: () -> Map<String, Song>,
        onFolderChanged: (String) -> Unit
    ) {
        val storageRootPath = getUiState().folderSourceRootPath.ifBlank { "/" }
        if (path == storageRootPath) {
            updateUiState {
                it.copy(
                    currentFolderPath = null,
                    currentFolder = null
                )
            }
            return
        }

        val folder = findFolder(path, getUiState().musicFolders)?.withCachedSongs(cachedSongsById())
        if (folder != null) {
            updateUiState {
                it.copy(
                    currentFolderPath = path,
                    currentFolder = folder
                )
            }
            onFolderChanged(path)
        }
    }

    fun navigateBackFolder(
        getUiState: () -> PlayerUiState,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
        cachedSongsById: () -> Map<String, Song>,
        onFolderChanged: (String) -> Unit
    ) {
        val state = getUiState()
        val currentFolder = state.currentFolder ?: return
        val normalized = currentFolder.path.replace('\\', '/').trimEnd('/')
        val slashIndex = normalized.lastIndexOf('/')
        val parentPath = if (slashIndex > 0) normalized.substring(0, slashIndex) else "/"
        val sourceRoot = state.folderSourceRootPath.ifBlank { "/" }.trimEnd('/').ifEmpty { "/" }
        if (parentPath == sourceRoot || parentPath == "/") {
            updateUiState {
                it.copy(
                    currentFolderPath = null,
                    currentFolder = null
                )
            }
            return
        }

        val parentFolder = findFolder(parentPath, state.musicFolders)?.withCachedSongs(cachedSongsById())
        updateUiState {
            it.copy(
                currentFolderPath = parentPath,
                currentFolder = parentFolder
            )
        }
        onFolderChanged(parentPath)
    }

    fun hydrateCurrentFolderSongsIfNeeded(
        scope: CoroutineScope,
        folderPath: String,
        getUiState: () -> PlayerUiState,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
        requiresHydration: (Song) -> Boolean,
        hydrateSongs: suspend (List<Song>) -> List<Song>
    ) {
        scope.launch {
            val currentFolder = getUiState().currentFolder ?: return@launch
            if (currentFolder.path != folderPath || currentFolder.songs.isEmpty()) return@launch
            val currentSongs = currentFolder.songs
            if (currentSongs.none(requiresHydration)) return@launch
            val hydratedSongs = hydrateSongs(currentSongs)
            if (hydratedSongs.isEmpty()) return@launch
            updateUiState { state ->
                val targetFolder = state.currentFolder
                if (targetFolder?.path != folderPath) return@updateUiState state
                state.copy(
                    currentFolder = targetFolder.copy(songs = hydratedSongs.toImmutableList())
                )
            }
        }
    }

    private fun MusicFolder.withCachedSongs(songsById: Map<String, Song>): MusicFolder {
        if (songs.isEmpty() || songsById.isEmpty()) return this
        return copy(songs = songs.map { stub -> songsById[stub.id] ?: stub }.toImmutableList())
    }

    private fun findFolder(path: String?, folders: List<MusicFolder>): MusicFolder? {
        if (path == null) return null
        val queue = ArrayDeque(folders)
        while (queue.isNotEmpty()) {
            val folder = queue.removeFirst()
            if (folder.path == path) return folder
            queue.addAll(folder.subFolders)
        }
        return null
    }
}
