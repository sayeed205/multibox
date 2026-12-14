package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.error_unknown
import multibox.shared.generated.resources.library_error_loading_songs
import multibox.shared.generated.resources.library_retry
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibrarySongsTab(
    songs: LazyPagingItems<Song>,
    isLoading: Boolean,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    onMoreOptionsClick: (Song) -> Unit,
    sortOption: SortOption,
    secondarySortOption: SortOption? = null,
    isSelectionMode: Boolean = false,
    selectedSongIds: Set<String> = emptySet(),
    onSongLongPress: (Song) -> Unit = {},
    onSongSelectionToggle: (Song) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null },
    currentSelectedSongIds: () -> Set<String> = { emptySet() },
    onSongDragSelectionChange: (select: List<Song>, deselect: List<Song>) -> Unit = { _, _ -> },
    onLocateCurrentSongVisibilityChanged: (Boolean) -> Unit = {},
    onRegisterLocateCurrentSongAction: ((() -> Unit)?) -> Unit = {},
    storageFilter: StorageFilter = StorageFilter.ALL,
    hasCurrentSong: Boolean = false
) {
    val listState = rememberRestoredLazyListState(songs)
    val dummyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val visibilityCallback by rememberUpdatedState(onLocateCurrentSongVisibilityChanged)
    val registerActionCallback by rememberUpdatedState(onRegisterLocateCurrentSongAction)
    val dragSelectState = rememberDragToSelectState<Song>()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val dragSelectSongAt: (Int) -> Song? = remember(songs) {
        { index -> if (index in 0 until songs.itemCount) songs.peek(index) else null }
    }
    val songFastScrollLabelProvider = remember(songs, sortOption) {
        { index: Int ->
            songFastScrollLabel(
                song = if (index in 0 until songs.itemCount) songs.peek(index) else null,
                sortOption = sortOption
            )
        }
    }
    val currentSongId by remember(playerViewModel) {
        playerViewModel.stablePlayerState
            .map { it.currentSong?.id }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)

    val currentSongListIndex = remember(songs.itemSnapshotList, currentSongId) {
        if (currentSongId == null) -1
        else {
            val snapshot = songs.itemSnapshotList
            val indexInSnapshot = snapshot.items.indexOfFirst { it.id == currentSongId }
            if (indexInSnapshot != -1) {
                indexInSnapshot + snapshot.placeholdersBefore
            } else {
                -1
            }
        }
    }

    LaunchedEffect(playerViewModel) {
        playerViewModel.scrollToIndexEvent.collect { request ->
            if (request.tab != LibraryTabId.SONGS) return@collect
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

    val locateCurrentSongAction: (() -> Unit)? = remember(currentSongId) {
        if (currentSongId == null) {
            null
        } else {
            { playerViewModel.requestLocateCurrentSong(LibraryTabId.SONGS) }
        }
    }

    LaunchedEffect(locateCurrentSongAction) {
        registerActionCallback(locateCurrentSongAction)
    }

    ResetScrollOnSortChange(
        sortKey = "${sortOption.storageKey}|${secondarySortOption?.storageKey.orEmpty()}",
        items = songs,
        scrollToTop = { listState.scrollToItem(0) }
    )

    LaunchedEffect(currentSongListIndex, songs.itemCount, isLoading, listState, currentSongId) {
        if (songs.itemCount == 0 || isLoading) {
            visibilityCallback(false)
            return@LaunchedEffect
        }

        if (currentSongListIndex == -1) {
            visibilityCallback(currentSongId != null)
            return@LaunchedEffect
        }

        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == currentSongListIndex }
            if (itemInfo != null) {
                isItemFullyVisibleInViewport(
                    itemOffset = itemInfo.offset,
                    itemSize = itemInfo.size,
                    viewportStartOffset = layoutInfo.viewportStartOffset,
                    viewportEndOffset = layoutInfo.viewportEndOffset,
                    beforeContentPadding = layoutInfo.beforeContentPadding,
                    afterContentPadding = layoutInfo.afterContentPadding
                )
            } else {
                false
            }
        }
            .distinctUntilChanged()
            .collect { isFullyVisible ->
                visibilityCallback(!isFullyVisible)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            visibilityCallback(false)
            registerActionCallback(null)
        }
    }

    val refreshState = songs.loadState.refresh
    val reachedEndOfPagination = songs.loadState.append.endOfPaginationReached
    val shouldShowInitialLoading = songs.itemCount == 0 && (isLoading || (refreshState is LoadState.Loading && !reachedEndOfPagination))

    when {
        refreshState is LoadState.Error && songs.itemCount == 0 -> {
            val error = refreshState.error
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(Res.string.library_error_loading_songs), style = MaterialTheme.typography.titleMedium)
                    Text(
                        error.message ?: stringResource(Res.string.error_unknown),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { songs.retry() }) {
                        Text(stringResource(Res.string.library_retry), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        shouldShowInitialLoading -> {
            LazyColumn(
                modifier = Modifier
                    .padding(start = 12.dp, end = 24.dp, bottom = 6.dp)
                    .clip(SegmentedItemShapeDefaults.LibraryContainerShape)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + 30.dp)
            ) {
                items(12, key = { "skeleton_song_$it" }) { index ->
                    EnhancedSongListItem(
                        song = Song.emptySong(),
                        isPlaying = false,
                        isLoading = true,
                        customShape = getSegmentedItemShape(index, 12),
                        isCurrentSong = false,
                        onMoreOptionsClick = {},
                        onClick = {}
                    )
                }
            }
        }

        songs.itemCount == 0 && refreshState is LoadState.NotLoading && reachedEndOfPagination -> {
            LibraryExpressiveEmptyState(
                tabId = LibraryTabId.SONGS,
                storageFilter = storageFilter,
                bottomBarHeight = bottomBarHeight
            )
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize()) {
                val activeListState = if (songs.itemCount > 0) listState else dummyListState
                ViewportListEnrichmentEffect(listState = activeListState) { range ->
                    playerViewModel.enrichSongsOnDemand(
                        collectWindowItems(range, songs.itemCount, songs::peek)
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .padding(
                            start = 12.dp,
                            end = animatedScrollbarInset(
                                LocalShowScrollbar.current && (activeListState.canScrollForward || activeListState.canScrollBackward),
                                22.dp,
                                12.dp
                            ),
                            bottom = 6.dp
                        )
                        .clip(SegmentedItemShapeDefaults.LibraryContainerShape)
                        .dragToSelect(
                            state = dragSelectState,
                            listState = activeListState,
                            itemAt = dragSelectSongAt,
                            itemKey = Song::id,
                            selectedKeys = currentSelectedSongIds,
                            onSelectionChange = onSongDragSelectionChange,
                            bottomInset = if (hasCurrentSong) bottomBarHeight + MiniPlayerHeight else bottomBarHeight
                        ),
                    state = activeListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + 30.dp)
                ) {
                    items(
                        count = songs.itemCount,
                        key = { index -> songs.peek(index)?.id ?: index },
                        contentType = { "song" }
                    ) { index ->
                        val song = songs[index]
                        val itemShape = getSegmentedItemShape(index, songs.itemCount)

                        if (song != null) {
                            val isSelected = selectedSongIds.contains(song.id)
                            LibraryPlaybackAwareSongItem(
                                song = song,
                                playerViewModel = playerViewModel,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                selectionIndex = if (isSelectionMode) getSelectionIndex(song.id) else null,
                                customShape = itemShape,
                                onLongPress = {
                                    onSongLongPress(song)
                                    dragSelectState.onItemLongPressed(song)
                                },
                                onSwipeToQueue = swipeToQueue?.let { handler -> { handler(song) } },
                                onMoreOptionsClick = onMoreOptionsClick,
                                onClick = {
                                    if (isSelectionMode) {
                                        onSongSelectionToggle(song)
                                    } else {
                                        playerViewModel.showAndPlaySongFromLibrary(song)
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
                    listState = activeListState,
                    dragLabelProvider = songFastScrollLabelProvider
                )
            }
        }
    }
}

internal fun isItemFullyVisibleInViewport(
    itemOffset: Int,
    itemSize: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    beforeContentPadding: Int = 0,
    afterContentPadding: Int = 0
): Boolean {
    val visibleStart = viewportStartOffset + beforeContentPadding
    val visibleEnd = viewportEndOffset - afterContentPadding
    if (visibleEnd <= visibleStart || itemSize <= 0) return false
    return itemOffset >= visibleStart && (itemOffset + itemSize) <= visibleEnd
}
