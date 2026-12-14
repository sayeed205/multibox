@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.MusicFolder
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.PlaylistArtCollage
import com.hitarashi.multibox.shared.ui.components.animatedScrollbarInset
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.selection.dragToSelect
import com.hitarashi.multibox.shared.ui.selection.rememberDragToSelectState
import com.hitarashi.multibox.shared.ui.shapes.SegmentedItemShapeDefaults
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_d_cd_folder
import org.jetbrains.compose.resources.stringResource

private const val FOLDER_NAVIGATION_ROOT_KEY = "__folder_root__"
private const val FOLDER_NAVIGATION_FORWARD = 1
private const val FOLDER_NAVIGATION_BACKWARD = -1

internal fun resolveFolderNavigationDirection(initialPath: String?, targetPath: String?): Int =
    when {
        initialPath == targetPath -> FOLDER_NAVIGATION_FORWARD
        initialPath == null && targetPath != null -> FOLDER_NAVIGATION_FORWARD
        initialPath != null && targetPath == null -> FOLDER_NAVIGATION_BACKWARD
        initialPath != null && targetPath != null && isDescendantFolderPath(initialPath, targetPath) -> FOLDER_NAVIGATION_FORWARD
        initialPath != null && targetPath != null && isDescendantFolderPath(targetPath, initialPath) -> FOLDER_NAVIGATION_BACKWARD
        else -> FOLDER_NAVIGATION_FORWARD
    }

private fun isDescendantFolderPath(ancestorPath: String, candidatePath: String): Boolean {
    val normalizedAncestor = ancestorPath.trimEnd('/')
    val normalizedCandidate = candidatePath.trimEnd('/')
    if (normalizedAncestor == normalizedCandidate) return false
    return normalizedCandidate.startsWith("$normalizedAncestor/")
}

internal fun isSongParentInFolderScope(
    songParentPath: String?,
    currentFolderPath: String?,
    rootFolders: List<MusicFolder>
): Boolean {
    if (songParentPath == null) return false
    fun containsSongParent(folderPath: String): Boolean =
        folderPath.trimEnd('/') == songParentPath.trimEnd('/') ||
            isDescendantFolderPath(folderPath, songParentPath)

    return currentFolderPath?.let(::containsSongParent)
        ?: rootFolders.any { containsSongParent(it.path) }
}

internal fun resolveFolderDestination(
    destinationPath: String?,
    currentFolder: MusicFolder?,
    rememberedFolder: MusicFolder?
): MusicFolder? = when {
    destinationPath == null -> null
    currentFolder?.path == destinationPath -> currentFolder
    else -> rememberedFolder
}

internal fun isLocateTargetVisible(visibleItems: List<LazyListItemInfo>, index: Int): Boolean? =
    if (visibleItems.isEmpty()) null else visibleItems.any { it.index == index }

fun sortFolderSongs(songs: List<Song>, option: SortOption): List<Song> {
    if (songs.size < 2) return songs
    if (option == SortOption.FolderSongFilenameAZ || option == SortOption.FolderSongFilenameZA) {
        val order = if (option == SortOption.FolderSongFilenameAZ) {
            compareBy<Pair<Song, String>> { it.second }
        } else {
            compareByDescending<Pair<Song, String>> { it.second }
        }
        return songs.map { song ->
            val filename = song.path.substringAfterLast('/').substringAfterLast('\\')
            song to filename.ifBlank { song.title }.lowercase()
        }.sortedWith(order.then { a, b -> titleAscending.compare(a.first, b.first) })
            .map { it.first }
    }
    return songs.sortedWith(folderSongComparator(option))
}

private fun folderSongComparator(option: SortOption): Comparator<Song> = when (option) {
    SortOption.FolderSongTitleZA -> titleDescending
    SortOption.FolderSongArtist -> artistAscending
    SortOption.FolderSongArtistDesc -> artistDescending
    SortOption.FolderSongAlbum -> albumAscending
    SortOption.FolderSongAlbumDesc -> albumDescending
    SortOption.FolderSongAlbumArtist -> albumArtistAscending
    SortOption.FolderSongAlbumArtistDesc -> albumArtistDescending
    SortOption.FolderSongDateAdded -> newestFirst
    SortOption.FolderSongDateAddedAsc -> oldestFirst
    SortOption.FolderSongDateModified -> newestModifiedFirst
    SortOption.FolderSongDateModifiedAsc -> oldestModifiedFirst
    SortOption.FolderSongDuration -> longestFirst
    SortOption.FolderSongDurationAsc -> shortestFirst
    else -> titleAscending
}

private fun Song.albumArtistSortKey(): String =
    (albumArtist?.takeIf { it.isNotBlank() } ?: artist).lowercase()

private val titleAscending: Comparator<Song> = compareBy<Song> { it.title.lowercase() }
    .thenBy { it.artist.lowercase() }
    .thenBy { it.id }

private val titleDescending: Comparator<Song> = compareByDescending<Song> { it.title.lowercase() }
    .thenBy { it.artist.lowercase() }
    .thenBy { it.id }

private val albumTracks: Comparator<Song> = compareBy<Song> { it.album.lowercase() }
    .thenBy { it.albumId }
    .thenBy { it.discNumber ?: 1 }
    .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
    .then(titleAscending)

private val artistAscending: Comparator<Song> = compareBy<Song> { it.artist.lowercase() }
    .then(albumTracks)

private val artistDescending: Comparator<Song> = compareByDescending<Song> { it.artist.lowercase() }
    .then(albumTracks)

private val albumAscending: Comparator<Song> = albumTracks

private val albumDescending: Comparator<Song> = compareByDescending<Song> { it.album.lowercase() }
    .then(albumTracks)

private val albumArtistAscending: Comparator<Song> = compareBy<Song> { it.albumArtistSortKey() }
    .then(albumTracks)

private val albumArtistDescending: Comparator<Song> = compareByDescending<Song> { it.albumArtistSortKey() }
    .then(albumTracks)

private val newestFirst: Comparator<Song> = compareByDescending<Song> { it.dateAdded }
    .then(titleAscending)

private val oldestFirst: Comparator<Song> = compareBy<Song> { it.dateAdded }
    .then(titleAscending)

private val newestModifiedFirst: Comparator<Song> = compareByDescending<Song> { it.dateModified }
    .then(titleAscending)

private val oldestModifiedFirst: Comparator<Song> = compareBy<Song> { it.dateModified }
    .then(titleAscending)

private val longestFirst: Comparator<Song> = compareByDescending<Song> { it.duration }
    .then(titleAscending)

private val shortestFirst: Comparator<Song> = compareBy<Song> { it.duration }
    .then(titleAscending)

@Composable
private fun KeepUnscrolledListAtTop(listState: LazyListState, rows: List<Song>) {
    LaunchedEffect(rows.size) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 && rows.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LibraryFoldersTab(
    folders: ImmutableList<MusicFolder>,
    currentFolder: MusicFolder?,
    isLoading: Boolean,
    onNavigateBack: () -> Unit,
    onFolderClick: (String) -> Unit,
    onFolderAsPlaylistClick: (MusicFolder) -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    onMoreOptionsClick: (Song) -> Unit,
    isPlaylistView: Boolean = false,
    isPlaylistGridView: Boolean = false,
    currentSortOption: SortOption = SortOption.FolderNameAZ,
    songSortOption: SortOption = SortOption.FolderSongTitleAZ,
    isSelectionMode: Boolean = false,
    selectedSongIds: Set<String> = emptySet(),
    onSongLongPress: (Song) -> Unit = {},
    onSongSelectionToggle: (Song) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null },
    currentSelectedSongIds: () -> Set<String> = { emptySet() },
    onSongDragSelectionChange: (select: List<Song>, deselect: List<Song>) -> Unit = { _, _ -> },
    onLocateCurrentSongVisibilityChanged: (Boolean) -> Unit = {},
    onRegisterLocateCurrentSongAction: ((() -> Unit)?) -> Unit = {},
    pendingLocatePath: String? = null,
    onClearPendingLocate: () -> Unit = {},
    onRequestCrossFolderLocate: (String) -> Unit = {}
) {
    val visibilityCallback by rememberUpdatedState(onLocateCurrentSongVisibilityChanged)
    val registerActionCallback by rememberUpdatedState(onRegisterLocateCurrentSongAction)
    DisposableEffect(Unit) {
        onDispose {
            visibilityCallback(false)
            registerActionCallback(null)
        }
    }
    val initialCurrentSong = remember(playerViewModel) {
        playerViewModel.stablePlayerState.value.currentSong
    }
    val currentSong by remember(playerViewModel) {
        playerViewModel.stablePlayerState
            .map { it.currentSong }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialCurrentSong)
    val hasCurrentSong = currentSong != null && currentSong != Song.emptySong()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)

    AnimatedContent(
        targetState = Pair(isPlaylistView, currentFolder?.path ?: FOLDER_NAVIGATION_ROOT_KEY),
        label = "FolderNavigation",
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val direction = resolveFolderNavigationDirection(
                initialPath = initialState.second.takeUnless { it == FOLDER_NAVIGATION_ROOT_KEY },
                targetPath = targetState.second.takeUnless { it == FOLDER_NAVIGATION_ROOT_KEY }
            )
            val slideIn = slideInHorizontally { width ->
                if (direction == FOLDER_NAVIGATION_FORWARD) width else -width
            } + fadeIn()
            val slideOut = slideOutHorizontally { width ->
                if (direction == FOLDER_NAVIGATION_FORWARD) -width else width
            } + fadeOut()
            slideIn.togetherWith(slideOut)
        }
    ) { (playlistMode, targetPath) ->
        val listState = rememberLazyListState()
        val coroutineScope = rememberCoroutineScope()
        val isActiveDestination = targetPath == (currentFolder?.path ?: FOLDER_NAVIGATION_ROOT_KEY) &&
            playlistMode == isPlaylistView
        val requestCrossFolderLocate by rememberUpdatedState(onRequestCrossFolderLocate)
        val folderSortKey = "${currentSortOption.storageKey}|${songSortOption.storageKey}"
        var lastHandledFolderSortKey by remember { mutableStateOf(folderSortKey) }
        var pendingFolderSortScrollReset by remember { mutableStateOf(false) }

        val flattenedFolders = remember(folders, currentSortOption) {
            sortMusicFoldersByOption(flattenFolders(folders), currentSortOption)
        }

        val isRoot = targetPath == FOLDER_NAVIGATION_ROOT_KEY
        val destinationFolder = remember(targetPath) { currentFolder }
        val activeFolder = resolveFolderDestination(
            destinationPath = targetPath.takeUnless { isRoot },
            currentFolder = currentFolder,
            rememberedFolder = destinationFolder
        )
        val showPlaylistCards = playlistMode && activeFolder == null
        val itemsToShow = remember(showPlaylistCards, activeFolder, folders, flattenedFolders, currentSortOption) {
            when {
                showPlaylistCards -> flattenedFolders
                activeFolder != null -> sortMusicFoldersByOption(activeFolder.subFolders, currentSortOption)
                else -> sortMusicFoldersByOption(folders, currentSortOption)
            }
        }.toImmutableList()

        val songsToShow = remember(activeFolder, songSortOption) {
            sortFolderSongs(activeFolder?.songs ?: emptyList(), songSortOption).toImmutableList()
        }
        KeepUnscrolledListAtTop(listState = listState, rows = songsToShow)
        val dragSelectState = rememberDragToSelectState<Song>()
        val dragSelectSongAt: (Int) -> Song? = remember(itemsToShow.size, songsToShow) {
            { index -> songsToShow.getOrNull(index - itemsToShow.size) }
        }
        val currentSongId = currentSong?.id
        val currentSongIndexInSongs = remember(songsToShow, currentSongId) {
            currentSongId?.let { songId -> songsToShow.indexOfFirst { it.id == songId } } ?: -1
        }
        val currentSongListIndex = remember(itemsToShow.size, currentSongIndexInSongs) {
            if (currentSongIndexInSongs < 0) -1 else itemsToShow.size + currentSongIndexInSongs
        }
        val songInCurrentFolder = currentSongIndexInSongs >= 0
        val currentSongParentPath: String? = remember(currentSong?.path) {
            currentSong?.path
                ?.takeIf { it.contains("/") }
                ?.substringBeforeLast('/')
                ?.ifEmpty { "/" }
        }
        val canCrossFolderLocate = remember(
            playlistMode,
            songInCurrentFolder,
            currentSongParentPath,
            activeFolder?.path,
            folders
        ) {
            !playlistMode &&
                !songInCurrentFolder &&
                isSongParentInFolderScope(currentSongParentPath, activeFolder?.path, folders)
        }
        val locateCurrentSongAction: (() -> Unit)? = remember(
            songInCurrentFolder,
            canCrossFolderLocate,
            currentSongListIndex,
            listState,
            currentSongParentPath
        ) {
            when {
                songInCurrentFolder -> {
                    { coroutineScope.launch { listState.animateScrollToItem(currentSongListIndex) } }
                }
                canCrossFolderLocate && currentSongParentPath != null -> {
                    { requestCrossFolderLocate(currentSongParentPath) }
                }
                else -> null
            }
        }

        LaunchedEffect(isActiveDestination, locateCurrentSongAction) {
            if (!isActiveDestination) return@LaunchedEffect
            registerActionCallback(locateCurrentSongAction)
        }

        LaunchedEffect(folderSortKey) {
            if (folderSortKey == lastHandledFolderSortKey) return@LaunchedEffect
            lastHandledFolderSortKey = folderSortKey
            pendingFolderSortScrollReset = true
            listState.scrollToItem(0)
        }

        LaunchedEffect(itemsToShow, songsToShow, pendingFolderSortScrollReset) {
            if (!pendingFolderSortScrollReset) return@LaunchedEffect
            listState.scrollToItem(0)
            pendingFolderSortScrollReset = false
        }

        LaunchedEffect(
            isActiveDestination,
            targetPath,
            pendingLocatePath,
            currentSongListIndex,
            songsToShow
        ) {
            if (!isActiveDestination) return@LaunchedEffect
            val pending = pendingLocatePath ?: return@LaunchedEffect
            if (targetPath != pending) return@LaunchedEffect
            if (currentSongListIndex < 0) return@LaunchedEffect
            listState.animateScrollToItem(currentSongListIndex)
            onClearPendingLocate()
        }

        LaunchedEffect(isActiveDestination, currentSongListIndex, itemsToShow, songsToShow, listState, canCrossFolderLocate) {
            if (!isActiveDestination) return@LaunchedEffect
            if (canCrossFolderLocate) {
                visibilityCallback(true)
                return@LaunchedEffect
            }
            if (currentSongListIndex < 0 || songsToShow.isEmpty()) {
                visibilityCallback(false)
                return@LaunchedEffect
            }

            snapshotFlow { isLocateTargetVisible(listState.layoutInfo.visibleItemsInfo, currentSongListIndex) }
                .distinctUntilChanged()
                .collect { isVisible ->
                    visibilityCallback(isVisible == false)
                }
        }

        val shouldShowLoading = isLoading && itemsToShow.isEmpty() && songsToShow.isEmpty() && isRoot

        Column(modifier = Modifier.fillMaxSize()) {
            when {
                shouldShowLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }

                itemsToShow.isEmpty() && songsToShow.isEmpty() -> {
                    LibraryExpressiveEmptyState(
                        tabId = LibraryTabId.FOLDERS,
                        storageFilter = StorageFilter.OFFLINE,
                        bottomBarHeight = bottomBarHeight
                    )
                }

                showPlaylistCards && isPlaylistGridView -> {
                    FolderPlaylistGrid(
                        folders = itemsToShow,
                        hasCurrentSong = hasCurrentSong,
                        bottomBarHeight = bottomBarHeight,
                        onFolderClick = onFolderAsPlaylistClick
                    )
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier
                                .padding(
                                    start = 12.dp,
                                    end = animatedScrollbarInset(
                                        LocalShowScrollbar.current && (listState.canScrollForward || listState.canScrollBackward),
                                        22.dp,
                                        12.dp
                                    )
                                )
                                .fillMaxSize()
                                .clip(SegmentedItemShapeDefaults.LibraryContainerShape)
                                .dragToSelect(
                                    state = dragSelectState,
                                    listState = listState,
                                    itemAt = dragSelectSongAt,
                                    itemKey = Song::id,
                                    selectedKeys = currentSelectedSongIds,
                                    onSelectionChange = onSongDragSelectionChange,
                                    bottomInset = if (hasCurrentSong) bottomBarHeight + MiniPlayerHeight else bottomBarHeight
                                ),
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + 30.dp)
                        ) {
                            if (showPlaylistCards) {
                                itemsIndexed(itemsToShow, key = { _, folder -> folder.path }, contentType = { _, _ -> "folder_card" }) { index, folder ->
                                    FolderPlaylistItem(
                                        folder = folder,
                                        onClick = { onFolderAsPlaylistClick(folder) },
                                        customShape = getSegmentedItemShape(index, itemsToShow.size)
                                    )
                                }
                            } else {
                                itemsIndexed(itemsToShow, key = { _, folder -> folder.path }, contentType = { _, _ -> "folder_list" }) { index, folder ->
                                    FolderListItem(
                                        folder = folder,
                                        onClick = { onFolderClick(folder.path) },
                                        customShape = getSegmentedItemShape(index, itemsToShow.size)
                                    )
                                }
                            }

                            itemsIndexed(songsToShow, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
                                LibraryPlaybackAwareSongItem(
                                    song = song,
                                    playerViewModel = playerViewModel,
                                    customShape = getSegmentedItemShape(index, songsToShow.size),
                                    onMoreOptionsClick = onMoreOptionsClick,
                                    isSelected = selectedSongIds.contains(song.id),
                                    selectionIndex = if (isSelectionMode) getSelectionIndex(song.id) else null,
                                    isSelectionMode = isSelectionMode,
                                    onLongPress = {
                                        onSongLongPress(song)
                                        dragSelectState.onItemLongPressed(song)
                                    },
                                    onSwipeToQueue = swipeToQueue?.let { handler -> { handler(song) } },
                                    onClick = {
                                        if (isSelectionMode) {
                                            onSongSelectionToggle(song)
                                        } else {
                                            onPlaySong(song, songsToShow)
                                        }
                                    }
                                )
                            }
                        }

                        val bottomPadding = if (hasCurrentSong) {
                            bottomBarHeight + MiniPlayerHeight + 16.dp
                        } else {
                            bottomBarHeight + 16.dp
                        }

                        ExpressiveScrollBar(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp, top = 16.dp, bottom = bottomPadding),
                            listState = listState
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FolderPlaylistItem(
    folder: MusicFolder,
    onClick: () -> Unit,
    customShape: Shape? = null
) {
    val previewSongs = remember(folder) { folder.collectAllSongs().take(9).toImmutableList() }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = customShape ?: SegmentedItemShapeDefaults.CardSingleShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlaylistArtCollage(
                songs = previewSongs,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    folder.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    formatSongCount(folder.totalSongCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FolderPlaylistGrid(
    folders: ImmutableList<MusicFolder>,
    hasCurrentSong: Boolean,
    bottomBarHeight: Dp,
    onFolderClick: (MusicFolder) -> Unit
) {
    val gridState = rememberLazyGridState()
    val showScrollbar = LocalShowScrollbar.current &&
        (gridState.canScrollForward || gridState.canScrollBackward)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            state = gridState,
            modifier = Modifier
                .padding(
                    start = 12.dp,
                    end = animatedScrollbarInset(showScrollbar, 22.dp, 12.dp),
                    bottom = 6.dp
                )
                .fillMaxSize()
                .clip(SegmentedItemShapeDefaults.LibraryContainerShape),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + 30.dp)
        ) {
            gridItems(folders, key = { it.path }, contentType = { "folder_grid_card" }) { folder ->
                FolderPlaylistGridItem(folder = folder, onClick = { onFolderClick(folder) })
            }
        }

        val bottomPadding = if (hasCurrentSong) {
            bottomBarHeight + MiniPlayerHeight + 16.dp
        } else {
            bottomBarHeight + 16.dp
        }
        ExpressiveScrollBar(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp, top = 16.dp, bottom = bottomPadding),
            gridState = gridState
        )
    }
}

@Composable
private fun FolderPlaylistGridItem(folder: MusicFolder, onClick: () -> Unit) {
    val previewSongs = remember(folder) { folder.collectAllSongs().take(9).toImmutableList() }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = SegmentedItemShapeDefaults.LibraryContainerShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            PlaylistArtCollage(
                songs = previewSongs,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 10.dp))
            Text(
                folder.name,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Text(
                formatSongCount(folder.totalSongCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun FolderListItem(
    folder: MusicFolder,
    onClick: () -> Unit,
    customShape: Shape? = null
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = customShape ?: SegmentedItemShapeDefaults.CardSingleShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SymbolIcon(
                symbol = MaterialSymbols.Folder,
                contentDescription = stringResource(Res.string.presentation_batch_d_cd_folder),
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, ShapeCache.expressiveClover)
                    .padding(8.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(folder.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    formatSongCount(folder.totalSongCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun flattenFolders(folders: List<MusicFolder>): List<MusicFolder> {
    return folders.flatMap { folder ->
        val current = if (folder.songs.isNotEmpty()) listOf(folder) else emptyList()
        current + flattenFolders(folder.subFolders)
    }
}

private fun sortMusicFoldersByOption(folders: List<MusicFolder>, sortOption: SortOption): List<MusicFolder> {
    return when (sortOption) {
        SortOption.FolderNameAZ -> folders.sortedWith(
            compareBy<MusicFolder> { it.name.lowercase() }.thenBy { it.path }
        )
        SortOption.FolderNameZA -> folders.sortedWith(
            compareByDescending<MusicFolder> { it.name.lowercase() }.thenBy { it.path }
        )
        SortOption.FolderSongCountAsc -> folders.sortedWith(
            compareBy<MusicFolder> { it.totalSongCount }.thenBy { it.name.lowercase() }.thenBy { it.path }
        )
        SortOption.FolderSongCountDesc -> folders.sortedWith(
            compareByDescending<MusicFolder> { it.totalSongCount }.thenBy { it.name.lowercase() }.thenBy { it.path }
        )
        SortOption.FolderSubdirCountAsc -> folders.sortedWith(
            compareBy<MusicFolder> { it.totalSubFolderCount }.thenBy { it.name.lowercase() }.thenBy { it.path }
        )
        SortOption.FolderSubdirCountDesc -> folders.sortedWith(
            compareByDescending<MusicFolder> { it.totalSubFolderCount }.thenBy { it.name.lowercase() }.thenBy { it.path }
        )
        else -> folders.sortedWith(
            compareBy<MusicFolder> { it.name.lowercase() }.thenBy { it.path }
        )
    }
}

private fun MusicFolder.collectAllSongs(): List<Song> {
    return songs + subFolders.flatMap { it.collectAllSongs() }
}
