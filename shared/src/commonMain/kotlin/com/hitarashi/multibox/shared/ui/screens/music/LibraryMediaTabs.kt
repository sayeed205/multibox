@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.presentation.viewmodel.PlaylistUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.PlaylistContainer
import com.hitarashi.multibox.shared.ui.components.ShimmerBox
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.albumFastScrollLabel
import com.hitarashi.multibox.shared.ui.components.albumTitleMarquee
import com.hitarashi.multibox.shared.ui.components.animatedScrollbarInset
import com.hitarashi.multibox.shared.ui.components.artistFastScrollLabel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.screens.search.components.GenreTypography
import com.hitarashi.multibox.shared.ui.shapes.SegmentedItemShapeDefaults
import com.hitarashi.multibox.shared.ui.shapes.clipCardCornersFallback
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedGridItemShape
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.shapes.seamlessSelectionScale
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.theme.withInterfaceFont
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_album_art_for_title
import multibox.shared.generated.resources.error_unknown
import multibox.shared.generated.resources.library_error_loading_albums
import multibox.shared.generated.resources.library_error_loading_artists
import multibox.shared.generated.resources.library_retry
import multibox.shared.generated.resources.presentation_batch_d_cd_artist
import org.jetbrains.compose.resources.stringResource

private val AlbumGridOuterCornerRadius = 24.dp
private val AlbumGridSpacing = 6.dp
private const val ListExtraBottomGapDp = 30

@Composable
fun LibraryAlbumsTab(
    albums: LazyPagingItems<Album>,
    isActivePage: Boolean,
    isLoading: Boolean,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    isListView: Boolean,
    currentAlbumSortOption: SortOption,
    onAlbumClick: (Long) -> Unit,
    isSelectionMode: Boolean = false,
    selectedAlbumIds: Set<Long> = emptySet(),
    onAlbumLongPress: (Album) -> Unit = {},
    onAlbumSelectionToggle: (Album) -> Unit = {},
    getSelectionIndex: (Long) -> Int? = { null },
    storageFilter: StorageFilter = StorageFilter.ALL
) {
    val gridState = rememberRestoredLazyGridState(albums)
    val listState = rememberRestoredLazyListState(albums)
    val dummyListState = rememberLazyListState()
    val dummyGridState = rememberLazyGridState()

    val albumFastScrollLabelProvider = remember(albums, currentAlbumSortOption) {
        { index: Int ->
            albumFastScrollLabel(
                album = if (index in 0 until albums.itemCount) albums.peek(index) else null,
                sortOption = currentAlbumSortOption
            )
        }
    }

    ResetScrollOnSortChange(
        sortKey = currentAlbumSortOption.storageKey,
        items = albums,
        scrollToTop = {
            if (isListView) {
                listState.scrollToItem(0)
            } else {
                gridState.scrollToItem(0)
            }
        }
    )

    val refreshState = albums.loadState.refresh
    val reachedEndOfPagination = albums.loadState.append.endOfPaginationReached
    val shouldShowInitialLoading = albums.itemCount == 0 && isLoading

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val albumGridColumns = remember(maxWidth) {
            when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
        }

        when {
            refreshState is LoadState.Error && albums.itemCount == 0 -> {
                val error = refreshState.error
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(Res.string.library_error_loading_albums), style = MaterialTheme.typography.titleMedium)
                        Text(
                            error.message ?: stringResource(Res.string.error_unknown),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { albums.retry() }) {
                            Text(stringResource(Res.string.library_retry), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            shouldShowInitialLoading -> {
                if (isListView) {
                    LazyColumn(
                        modifier = Modifier
                            .padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
                            .clip(SegmentedItemShapeDefaults.LibraryContainerShape)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp + 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(8, key = { "skeleton_album_list_$it" }) { index ->
                            AlbumListItem(
                                album = Album.empty(),
                                albumColorSchemeFlow = emptyFlow(),
                                onClick = {},
                                isLoading = true,
                                customShape = getSegmentedItemShape(index, 8)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        modifier = Modifier
                            .padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
                            .clip(SegmentedItemShapeDefaults.LibraryContainerShape)
                            .fillMaxSize(),
                        columns = GridCells.Fixed(albumGridColumns),
                        contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp + 4.dp),
                        verticalArrangement = Arrangement.spacedBy(AlbumGridSpacing),
                        horizontalArrangement = Arrangement.spacedBy(AlbumGridSpacing)
                    ) {
                        items(8, key = { "skeleton_album_grid_$it" }) { index ->
                            val itemShape = remember(index, albumGridColumns) {
                                getSegmentedGridItemShape(
                                    index = index,
                                    count = 8,
                                    columns = albumGridColumns,
                                    outerRadius = AlbumGridOuterCornerRadius
                                )
                            }
                            AlbumGridItemRedesigned(
                                album = Album.empty(),
                                albumColorSchemeFlow = emptyFlow(),
                                onClick = {},
                                isLoading = true,
                                customShape = itemShape
                            )
                        }
                    }
                }
            }

            albums.itemCount == 0 && refreshState is LoadState.NotLoading && reachedEndOfPagination -> {
                LibraryExpressiveEmptyState(
                    tabId = LibraryTabId.ALBUMS,
                    storageFilter = storageFilter,
                    bottomBarHeight = bottomBarHeight
                )
            }

            else -> {
                if (isListView) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val activeListState = if (albums.itemCount > 0) listState else dummyListState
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
                                .clip(SegmentedItemShapeDefaults.LibraryContainerShape),
                            state = activeListState,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp)
                        ) {
                            items(
                                count = albums.itemCount,
                                key = { index -> albums.peek(index)?.id ?: "album_list_placeholder_$index" },
                                contentType = { "album_list_item" }
                            ) { index ->
                                val album = albums[index]
                                val itemShape = getSegmentedItemShape(index, albums.itemCount)
                                if (album != null) {
                                    val schemeFlow = remember(album.albumArtUriString, playerViewModel) {
                                        playerViewModel.observeAlbumColorScheme(album.albumArtUriString)
                                    }
                                    AlbumListItem(
                                        album = album,
                                        albumColorSchemeFlow = schemeFlow,
                                        onClick = { onAlbumClick(album.id) },
                                        isSelectionMode = isSelectionMode,
                                        isSelected = selectedAlbumIds.contains(album.id),
                                        selectionIndex = getSelectionIndex(album.id),
                                        onLongPress = { onAlbumLongPress(album) },
                                        onSelectionToggle = { onAlbumSelectionToggle(album) },
                                        customShape = itemShape,
                                        animateTitle = isActivePage
                                    )
                                } else {
                                    AlbumListItem(
                                        album = Album.empty(),
                                        albumColorSchemeFlow = emptyFlow(),
                                        onClick = {},
                                        isLoading = true,
                                        customShape = itemShape
                                    )
                                }
                            }
                        }

                        val hasActiveSong by remember(playerViewModel) {
                            playerViewModel.stablePlayerState
                                .map { it.currentSong != null && it.currentSong != Song.emptySong() }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = false)
                        val bottomPadding = if (hasActiveSong) {
                            bottomBarHeight + MiniPlayerHeight + 16.dp
                        } else {
                            bottomBarHeight + 16.dp
                        }

                        ExpressiveScrollBar(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp, top = 16.dp, bottom = bottomPadding),
                            listState = activeListState,
                            dragLabelProvider = albumFastScrollLabelProvider
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val activeGridState = if (albums.itemCount > 0) gridState else dummyGridState
                        LazyVerticalGrid(
                            modifier = Modifier
                                .padding(
                                    start = 12.dp,
                                    end = animatedScrollbarInset(
                                        LocalShowScrollbar.current && (activeGridState.canScrollForward || activeGridState.canScrollBackward),
                                        22.dp,
                                        12.dp
                                    ),
                                    bottom = 6.dp
                                )
                                .clip(SegmentedItemShapeDefaults.LibraryContainerShape),
                            state = activeGridState,
                            columns = GridCells.Fixed(albumGridColumns),
                            contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp),
                            verticalArrangement = Arrangement.spacedBy(AlbumGridSpacing),
                            horizontalArrangement = Arrangement.spacedBy(AlbumGridSpacing)
                        ) {
                            items(
                                count = albums.itemCount,
                                key = { index -> albums.peek(index)?.id ?: "album_grid_placeholder_$index" },
                                contentType = { "album_grid_item" }
                            ) { index ->
                                val album = albums[index]
                                val albumCount = albums.itemCount
                                val itemShape = remember(index, albumCount, albumGridColumns) {
                                    getSegmentedGridItemShape(
                                        index = index,
                                        count = albumCount,
                                        columns = albumGridColumns,
                                        outerRadius = AlbumGridOuterCornerRadius
                                    )
                                }
                                if (album != null) {
                                    val schemeFlow = remember(album.albumArtUriString, playerViewModel) {
                                        playerViewModel.observeAlbumColorScheme(album.albumArtUriString)
                                    }
                                    AlbumGridItemRedesigned(
                                        album = album,
                                        albumColorSchemeFlow = schemeFlow,
                                        onClick = { onAlbumClick(album.id) },
                                        isLoading = false,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = selectedAlbumIds.contains(album.id),
                                        selectionIndex = getSelectionIndex(album.id),
                                        onLongPress = { onAlbumLongPress(album) },
                                        onSelectionToggle = { onAlbumSelectionToggle(album) },
                                        customShape = itemShape,
                                        animateTitle = isActivePage
                                    )
                                } else {
                                    AlbumGridItemRedesigned(
                                        album = Album.empty(),
                                        albumColorSchemeFlow = emptyFlow(),
                                        onClick = {},
                                        isLoading = true,
                                        customShape = itemShape
                                    )
                                }
                            }
                        }

                        val hasActiveSong by remember(playerViewModel) {
                            playerViewModel.stablePlayerState
                                .map { it.currentSong != null && it.currentSong != Song.emptySong() }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = false)
                        val bottomPadding = if (hasActiveSong) {
                            bottomBarHeight + MiniPlayerHeight + 16.dp
                        } else {
                            bottomBarHeight + 16.dp
                        }

                        ExpressiveScrollBar(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp, top = 16.dp, bottom = bottomPadding),
                            gridState = activeGridState,
                            dragLabelProvider = albumFastScrollLabelProvider
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryArtistsTab(
    artists: LazyPagingItems<Artist>,
    isLoading: Boolean,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    currentArtistSortOption: SortOption,
    onArtistClick: (Long) -> Unit,
    isSelectionMode: Boolean = false,
    selectedArtistIds: Set<Long> = emptySet(),
    onArtistLongPress: (Artist) -> Unit = {},
    onArtistSelectionToggle: (Artist) -> Unit = {},
    getSelectionIndex: (Long) -> Int? = { null },
    storageFilter: StorageFilter = StorageFilter.ALL
) {
    val listState = rememberRestoredLazyListState(artists)
    val dummyListState = rememberLazyListState()
    val artistFastScrollLabelProvider = remember(artists, currentArtistSortOption) {
        { index: Int ->
            artistFastScrollLabel(
                artist = if (index in 0 until artists.itemCount) artists.peek(index) else null,
                sortOption = currentArtistSortOption
            )
        }
    }

    ResetScrollOnSortChange(
        sortKey = currentArtistSortOption.storageKey,
        items = artists,
        scrollToTop = { listState.scrollToItem(0) }
    )

    val refreshState = artists.loadState.refresh
    val reachedEndOfPagination = artists.loadState.append.endOfPaginationReached
    val shouldShowInitialLoading = artists.itemCount == 0 && isLoading

    when {
        refreshState is LoadState.Error && artists.itemCount == 0 -> {
            val error = refreshState.error
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(Res.string.library_error_loading_artists), style = MaterialTheme.typography.titleMedium)
                    Text(
                        error.message ?: stringResource(Res.string.error_unknown),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { artists.retry() }) {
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
                contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp)
            ) {
                items(8, key = { "skeleton_artist_$it" }) { index ->
                    ArtistListItem(
                        artist = Artist.empty(),
                        onClick = {},
                        isLoading = true,
                        customShape = getSegmentedItemShape(index, 8)
                    )
                }
            }
        }

        artists.itemCount == 0 && refreshState is LoadState.NotLoading && reachedEndOfPagination -> {
            LibraryExpressiveEmptyState(
                tabId = LibraryTabId.ARTISTS,
                storageFilter = storageFilter,
                bottomBarHeight = bottomBarHeight
            )
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize()) {
                val activeListState = if (artists.itemCount > 0) listState else dummyListState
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
                        .clip(SegmentedItemShapeDefaults.LibraryContainerShape),
                    state = activeListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGapDp.dp)
                ) {
                    items(
                        count = artists.itemCount,
                        key = { index -> artists.peek(index)?.id ?: "artist_placeholder_$index" },
                        contentType = { "artist" }
                    ) { index ->
                        val artist = artists[index]
                        val itemShape = getSegmentedItemShape(index, artists.itemCount)
                        if (artist != null) {
                            ArtistListItem(
                                artist = artist,
                                onClick = { onArtistClick(artist.id) },
                                isSelectionMode = isSelectionMode,
                                isSelected = selectedArtistIds.contains(artist.id),
                                selectionIndex = getSelectionIndex(artist.id),
                                onLongPress = { onArtistLongPress(artist) },
                                onSelectionToggle = { onArtistSelectionToggle(artist) },
                                customShape = itemShape
                            )
                        } else {
                            ArtistListItem(
                                artist = Artist.empty(),
                                onClick = {},
                                isLoading = true,
                                customShape = itemShape
                            )
                        }
                    }
                }

                val hasActiveSong by remember(playerViewModel) {
                    playerViewModel.stablePlayerState
                        .map { it.currentSong != null && it.currentSong != Song.emptySong() }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(initialValue = false)
                val bottomPadding = if (hasActiveSong) {
                    bottomBarHeight + MiniPlayerHeight + 16.dp
                } else {
                    bottomBarHeight + 16.dp
                }

                ExpressiveScrollBar(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp, top = 16.dp, bottom = bottomPadding),
                    listState = activeListState,
                    dragLabelProvider = artistFastScrollLabelProvider
                )
            }
        }
    }
}

@Composable
fun LibraryPlaylistsTab(
    playlistUiState: PlaylistUiState,
    filteredPlaylists: ImmutableList<Playlist> = playlistUiState.playlists,
    onOpenPlaylist: (String) -> Unit,
    playerViewModel: SharedPlayerViewModel,
    bottomBarHeight: Dp,
    isSelectionMode: Boolean = false,
    selectedPlaylistIds: Set<String> = emptySet(),
    onPlaylistLongPress: (Playlist) -> Unit = {},
    onPlaylistSelectionToggle: (Playlist) -> Unit = {},
    isGridView: Boolean = false
) {
    PlaylistContainer(
        playlistUiState = playlistUiState,
        filteredPlaylists = filteredPlaylists,
        currentSortOption = playlistUiState.currentPlaylistSortOption,
        bottomBarHeight = bottomBarHeight,
        onOpenPlaylist = onOpenPlaylist,
        playerViewModel = playerViewModel,
        isSelectionMode = isSelectionMode,
        selectedPlaylistIds = selectedPlaylistIds,
        onPlaylistLongPress = onPlaylistLongPress,
        onPlaylistSelectionToggle = onPlaylistSelectionToggle,
        isGridView = isGridView
    )
}

@Composable
fun AlbumGridItemRedesigned(
    album: Album,
    albumColorSchemeFlow: Flow<ColorSchemePair?>,
    onClick: () -> Unit,
    isLoading: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    customShape: Shape? = null,
    animateTitle: Boolean = false
) {
    val albumColorSchemePair by albumColorSchemeFlow.collectAsStateWithLifecycle(initialValue = null)
    val systemIsDark = LocalMultiboxDarkTheme.current
    val currentMaterialColorScheme = MaterialTheme.colorScheme

    val itemDesignColorScheme = remember(albumColorSchemePair, systemIsDark, currentMaterialColorScheme) {
        albumColorSchemePair?.let { pair ->
            if (systemIsDark) pair.dark else pair.light
        } ?: currentMaterialColorScheme
    }

    val gradientBaseColor = itemDesignColorScheme.primaryContainer
    val onGradientColor = itemDesignColorScheme.onPrimaryContainer
    val cardShape = remember(customShape) { customShape ?: RoundedCornerShape(20.dp) }
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.985f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "albumGridSelectionScale"
    )
    val selectionBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "albumGridSelectionBorder"
    )

    if (isLoading) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = cardShape
                )
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .aspectRatio(3f / 2f)
                        .fillMaxSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    } else {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .seamlessSelectionScale(selectionScale)
                .then(
                    if (isSelected) {
                        Modifier.border(
                            width = selectionBorderWidth,
                            color = MaterialTheme.colorScheme.primary,
                            shape = cardShape
                        )
                    } else {
                        Modifier
                    }
                )
                .clipCardCornersFallback(cardShape)
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) onSelectionToggle() else onClick()
                    },
                    onLongClick = onLongPress
                ),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = itemDesignColorScheme.surfaceVariant.copy(alpha = 0.3f))
        ) {
            Box {
                Column(
                    modifier = Modifier.background(
                        color = gradientBaseColor,
                        shape = cardShape
                    )
                ) {
                    Box(contentAlignment = Alignment.BottomStart) {
                        var isLoadingImage by remember { mutableStateOf(true) }
                        SmartImage(
                            model = album.albumArtUriString,
                            contentDescription = stringResource(Res.string.cd_album_art_for_title, album.title),
                            contentScale = ContentScale.Crop,
                            targetSize = Size(512, 512),
                            modifier = Modifier
                                .aspectRatio(3f / 2f)
                                .fillMaxSize(),
                            onState = { state ->
                                isLoadingImage = state is AsyncImagePainter.State.Loading
                            }
                        )
                        if (isLoadingImage) {
                            ShimmerBox(
                                modifier = Modifier
                                    .aspectRatio(3f / 2f)
                                    .fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .aspectRatio(3f / 2f)
                                .background(
                                    remember(gradientBaseColor) {
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, gradientBaseColor)
                                        )
                                    }
                                )
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            album.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = onGradientColor,
                            modifier = Modifier.albumTitleMarquee(animateTitle),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            album.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = onGradientColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            formatSongCount(album.songCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = onGradientColor.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isSelectionMode && isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(28.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectionIndex?.toString() ?: "✓",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistListItem(
    artist: Artist,
    onClick: () -> Unit,
    isLoading: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    customShape: Shape? = null
) {
    val cardShape = remember(customShape) { customShape ?: RoundedCornerShape(18.dp) }
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.99f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "artistSelectionScale"
    )
    val selectionBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "artistSelectionBorder"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .seamlessSelectionScale(selectionScale)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = selectionBorderWidth,
                        color = MaterialTheme.colorScheme.primary,
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .clipCardCornersFallback(cardShape)
            .combinedClickable(
                enabled = !isLoading,
                onClick = {
                    if (isSelectionMode) onSelectionToggle() else onClick()
                },
                onLongClick = onLongPress
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 12.dp,
                        top = 12.dp,
                        end = if (isSelected) 54.dp else 12.dp,
                        bottom = 12.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    ShimmerBox(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.3f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(ShapeCache.expressiveAvatar)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!artist.effectiveImageUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalPlatformContext.current)
                                    .data(artist.effectiveImageUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            SymbolIcon(
                                symbol = MaterialSymbols.Artist,
                                contentDescription = stringResource(Res.string.presentation_batch_d_cd_artist),
                                modifier = Modifier.padding(8.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            formatSongCount(artist.songCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isSelectionMode && isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 14.dp)
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectionIndex?.toString() ?: "✓",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumListItem(
    album: Album,
    albumColorSchemeFlow: Flow<ColorSchemePair?>,
    onClick: () -> Unit,
    isLoading: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {},
    customShape: Shape? = null,
    animateTitle: Boolean = false
) {
    val albumColorSchemePair by albumColorSchemeFlow.collectAsStateWithLifecycle(initialValue = null)
    val systemIsDark = LocalMultiboxDarkTheme.current
    val currentMaterialColorScheme = MaterialTheme.colorScheme

    val itemDesignColorScheme = remember(albumColorSchemePair, systemIsDark, currentMaterialColorScheme) {
        albumColorSchemePair?.let { pair ->
            if (systemIsDark) pair.dark else pair.light
        } ?: currentMaterialColorScheme
    }

    val gradientBaseColor = itemDesignColorScheme.primaryContainer
    val onGradientColor = itemDesignColorScheme.onPrimaryContainer
    val cardShape = remember(customShape) { customShape ?: RoundedCornerShape(16.dp) }
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.99f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "albumListSelectionScale"
    )
    val selectionBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "albumListSelectionBorder"
    )

    if (isLoading) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clipCardCornersFallback(cardShape),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                ShimmerBox(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .fillMaxHeight()
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    } else {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .seamlessSelectionScale(selectionScale)
                .then(
                    if (isSelected) {
                        Modifier.border(
                            width = selectionBorderWidth,
                            color = MaterialTheme.colorScheme.primary,
                            shape = cardShape
                        )
                    } else {
                        Modifier
                    }
                )
                .clipCardCornersFallback(cardShape)
                .combinedClickable(
                    onClick = {
                        if (isSelectionMode) onSelectionToggle() else onClick()
                    },
                    onLongClick = onLongPress
                ),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = itemDesignColorScheme.surfaceVariant.copy(alpha = 0.3f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .fillMaxHeight()
                    ) {
                        var isLoadingImage by remember { mutableStateOf(true) }
                        SmartImage(
                            model = album.albumArtUriString,
                            contentDescription = stringResource(Res.string.cd_album_art_for_title, album.title),
                            contentScale = ContentScale.Crop,
                            targetSize = Size(512, 512),
                            modifier = Modifier.fillMaxSize(),
                            onState = { state ->
                                isLoadingImage = state is AsyncImagePainter.State.Loading
                            }
                        )
                        if (isLoadingImage) {
                            ShimmerBox(modifier = Modifier.fillMaxSize())
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, gradientBaseColor)
                                    )
                                )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(gradientBaseColor)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            val variableTextStyle = GenreTypography.getGenreStyle(album.id.toString(), album.title)

                            Text(
                                album.title,
                                style = variableTextStyle.copy(fontSize = 22.sp).withInterfaceFont(),
                                color = onGradientColor,
                                modifier = Modifier.albumTitleMarquee(animateTitle),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                album.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = onGradientColor.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                formatSongCount(album.songCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = onGradientColor.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isSelectionMode && isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(24.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectionIndex?.toString() ?: "✓",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
