package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.ViewportListEnrichmentEffect
import com.hitarashi.multibox.shared.ui.components.collectWindowItems
import com.hitarashi.multibox.shared.ui.components.animatedScrollbarInset
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.components.songFastScrollLabel
import com.hitarashi.multibox.shared.ui.selection.dragToSelect
import com.hitarashi.multibox.shared.ui.selection.rememberDragToSelectState
import com.hitarashi.multibox.shared.ui.shapes.SegmentedItemShapeDefaults
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs

@Composable
fun LibraryFavoritesTab(
    favoriteSongs: LazyPagingItems<Song>,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    onMoreOptionsClick: (Song) -> Unit,
    isSelectionMode: Boolean = false,
    selectedSongIds: Set<String> = emptySet(),
    onSongLongPress: (Song) -> Unit = {},
    onSongSelectionToggle: (Song) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null },
    currentSelectedSongIds: () -> Set<String> = { emptySet() },
    onSongDragSelectionChange: (select: List<Song>, deselect: List<Song>) -> Unit = { _, _ -> },
    sortOption: SortOption,
    onLocateCurrentSongVisibilityChanged: (Boolean) -> Unit = {},
    onRegisterLocateCurrentSongAction: ((() -> Unit)?) -> Unit = {},
    storageFilter: StorageFilter = StorageFilter.ALL,
    hasCurrentSong: Boolean = false
) {
    val listState = rememberRestoredLazyListState(favoriteSongs)
    val visibilityCallback by rememberUpdatedState(onLocateCurrentSongVisibilityChanged)
    val registerActionCallback by rememberUpdatedState(onRegisterLocateCurrentSongAction)
    val dragSelectState = rememberDragToSelectState<Song>()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val dragSelectSongAt: (Int) -> Song? = remember(favoriteSongs) {
        { index -> if (index in 0 until favoriteSongs.itemCount) favoriteSongs.peek(index) else null }
    }
    val favoriteFastScrollLabelProvider = remember(favoriteSongs, sortOption) {
        { index: Int ->
            songFastScrollLabel(
                song = if (index in 0 until favoriteSongs.itemCount) favoriteSongs.peek(index) else null,
                sortOption = sortOption
            )
        }
    }
    val currentSongId by remember(playerViewModel) {
        playerViewModel.stablePlayerState
            .map { it.currentSong?.id }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val isCurrentSongFavorite by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()

    val currentSongListIndex = remember(favoriteSongs.itemSnapshotList, currentSongId) {
        if (currentSongId == null) -1
        else {
            val snapshot = favoriteSongs.itemSnapshotList
            val indexInSnapshot = snapshot.items.indexOfFirst { it.id == currentSongId }
            if (indexInSnapshot != -1) indexInSnapshot + snapshot.placeholdersBefore else -1
        }
    }
    val locateCurrentSongAction: (() -> Unit)? = remember(currentSongId) {
        if (currentSongId == null) null else {
            { playerViewModel.requestLocateCurrentSong(LibraryTabId.LIKED) }
        }
    }

    LaunchedEffect(playerViewModel) {
        playerViewModel.scrollToIndexEvent.collect { request ->
            if (request.tab != LibraryTabId.LIKED) return@collect
            val index = request.index
            if (index >= 0) {
                val firstVisible = listState.firstVisibleItemIndex
                if (abs(index - firstVisible) > 20) {
                    listState.scrollToItem(index)
                } else {
                    listState.animateScrollToItem(index)
                }
            }
        }
    }

    LaunchedEffect(locateCurrentSongAction) {
        registerActionCallback(locateCurrentSongAction)
    }

    ResetScrollOnSortChange(
        sortKey = sortOption.storageKey,
        items = favoriteSongs,
        scrollToTop = { listState.scrollToItem(0) }
    )

    LaunchedEffect(
        currentSongListIndex,
        favoriteSongs.itemCount,
        listState,
        currentSongId,
        isCurrentSongFavorite
    ) {
        if (currentSongId == null || favoriteSongs.itemCount == 0 || !isCurrentSongFavorite) {
            visibilityCallback(false)
            return@LaunchedEffect
        }

        if (currentSongListIndex == -1) {
            visibilityCallback(true)
            return@LaunchedEffect
        }

        snapshotFlow {
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                false
            } else {
                currentSongListIndex in visibleItems.first().index..visibleItems.last().index
            }
        }
            .distinctUntilChanged()
            .collect { isVisible ->
                visibilityCallback(!isVisible)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            visibilityCallback(false)
            registerActionCallback(null)
        }
    }

    if (favoriteSongs.itemCount == 0 && favoriteSongs.loadState.refresh !is LoadState.Loading) {
        LibraryExpressiveEmptyState(
            tabId = LibraryTabId.LIKED,
            storageFilter = storageFilter,
            bottomBarHeight = bottomBarHeight
        )
    } else {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ViewportListEnrichmentEffect(listState = listState) { range ->
                playerViewModel.enrichSongsOnDemand(
                    collectWindowItems(range, favoriteSongs.itemCount, favoriteSongs::peek)
                )
            }
            LazyColumn(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        start = 12.dp,
                        end = animatedScrollbarInset(
                            LocalShowScrollbar.current && (listState.canScrollForward || listState.canScrollBackward),
                            22.dp,
                            12.dp
                        ),
                        bottom = 6.dp
                    )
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
                items(
                    count = favoriteSongs.itemCount,
                    key = { index -> favoriteSongs.peek(index)?.id ?: index },
                    contentType = { "song" }
                ) { index ->
                    val song = favoriteSongs[index]
                    val itemShape = getSegmentedItemShape(index, favoriteSongs.itemCount)
                    if (song != null) {
                        LibraryPlaybackAwareSongItem(
                            song = song,
                            playerViewModel = playerViewModel,
                            customShape = itemShape,
                            onMoreOptionsClick = { onMoreOptionsClick(song) },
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
                                    playerViewModel.showAndPlaySongFromFavorites(song)
                                }
                            }
                        )
                    } else {
                        EnhancedSongListItem(
                            song = Song.emptySong(),
                            isPlaying = false,
                            isLoading = true,
                            customShape = itemShape,
                            isCurrentSong = false,
                            onMoreOptionsClick = {},
                            onClick = {}
                        )
                    }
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
                listState = listState,
                dragLabelProvider = favoriteFastScrollLabelProvider
            )
        }
    }
}
