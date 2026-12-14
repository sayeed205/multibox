@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.presentation.viewmodel.StablePlayerState
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumData
import com.hitarashi.multibox.shared.presentation.viewmodel.GenreDetailListItem
import com.hitarashi.multibox.shared.presentation.viewmodel.GenreDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SortOption
import com.hitarashi.multibox.shared.presentation.viewmodel.UNKNOWN_GENRE_ID
import com.hitarashi.multibox.shared.presentation.viewmodel.decodePercentEncoded
import com.hitarashi.multibox.shared.ui.components.AutoScrollingTextOnDemand
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.ExpressiveTopBarContent
import com.hitarashi.multibox.shared.ui.components.GenreSortBottomSheet
import com.hitarashi.multibox.shared.ui.components.MultiSelectionBottomSheet
import com.hitarashi.multibox.shared.ui.components.PlaylistBottomSheet
import com.hitarashi.multibox.shared.ui.components.QuickFillDialog
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.SelectionActionRow
import com.hitarashi.multibox.shared.ui.components.SelectionCountPill
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.SmartImageCompactListTargetSize
import com.hitarashi.multibox.shared.ui.components.extractFastScrollGlyph
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.selection.dragToSelect
import com.hitarashi.multibox.shared.ui.selection.rememberDragToSelectState
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.GenreThemeColor
import com.hitarashi.multibox.shared.ui.theme.GenreThemeUtils
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import com.hitarashi.multibox.utils.GenreParser
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cd_generic_artist
import multibox.shared.generated.resources.cd_options
import multibox.shared.generated.resources.cd_play_album
import multibox.shared.generated.resources.genre_quick_fill
import multibox.shared.generated.resources.presentation_batch_b_genre_shuffle_label
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun GenreDetailScreen(
    genreId: String,
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
    viewModel: GenreDetailViewModel = koinViewModel(key = genreId) { parametersOf(genreId) },
    playlistViewModel: PlaylistViewModel = koinViewModel()
) {
    val decodedGenreId = remember(genreId) { decodePercentEncoded(genreId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by multiSelectionState.selectedSongIds.collectAsStateWithLifecycle()
    var showMultiSelectionSheet by remember { mutableStateOf(false) }

    DisposableEffect(multiSelectionState) {
        multiSelectionState.clearSelection()
        onDispose { multiSelectionState.clearSelection() }
    }

    PlatformBackHandler(enabled = isSelectionMode) {
        multiSelectionState.clearSelection()
    }

    LaunchedEffect(isSelectionMode) {
        if (!isSelectionMode) {
            showMultiSelectionSheet = false
        }
    }

    val onSongLongPress: (Song) -> Unit = remember(multiSelectionState, haptic) {
        { song ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            multiSelectionState.toggleSelection(song)
        }
    }
    val dragSelectState = rememberDragToSelectState<Song>()
    val currentSelectedSongIds: () -> Set<String> = remember(multiSelectionState) {
        { multiSelectionState.selectedSongIds.value }
    }
    val onSongDragSelectionChange: (List<Song>, List<Song>) -> Unit = remember(multiSelectionState) {
        { select, deselect -> multiSelectionState.applyDragSelection(select, deselect) }
    }
    var selectionActionsOverlayHeight by remember { mutableStateOf(0.dp) }

    var isTransitionFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        isTransitionFinished = true
    }

    val density = LocalDensity.current
    val darkMode = LocalMultiboxDarkTheme.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val minTopBarHeight = 58.dp + statusBarHeight
    val maxTopBarHeight = 200.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    LaunchedEffect(minTopBarHeightPx, maxTopBarHeightPx) {
        val clamped = topBarHeight.value.coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
        if (clamped != topBarHeight.value) topBarHeight.snapTo(clamped)
    }
    val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        derivedStateOf {
            1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
        }
    }
    val isScrollbarEnabled = LocalShowScrollbar.current
    val showScrollBar by remember(isScrollbarEnabled) {
        derivedStateOf {
            isScrollbarEnabled &&
                collapseFraction > 0.95f &&
                (lazyListState.canScrollForward || lazyListState.canScrollBackward)
        }
    }

    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val currentHeight = topBarHeight.value
                if (currentHeight > minTopBarHeightPx && currentHeight < maxTopBarHeightPx) {
                    val targetHeight = when {
                        available.y > 500f -> maxTopBarHeightPx
                        available.y < -500f -> minTopBarHeightPx
                        currentHeight > (minTopBarHeightPx + maxTopBarHeightPx) / 2 -> maxTopBarHeightPx
                        else -> minTopBarHeightPx
                    }
                    coroutineScope.launch {
                        topBarHeight.animateTo(
                            targetValue = targetHeight,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                }
                return super.onPostFling(consumed, available)
            }
        }
    }

    val defaultContainer = MaterialTheme.colorScheme.surfaceVariant
    val defaultOnContainer = MaterialTheme.colorScheme.onSurfaceVariant
    val themeGenre = uiState.genre
    val themeColor = remember(themeGenre, decodedGenreId, darkMode, defaultContainer, defaultOnContainer) {
        if (themeGenre != null) {
            GenreThemeUtils.getGenreThemeColor(
                genre = themeGenre,
                isDark = darkMode,
                fallbackGenreId = decodedGenreId
            )
        } else {
            GenreThemeColor(defaultContainer, defaultOnContainer)
        }
    }
    val startColor = themeColor.container
    val contentColor = themeColor.onContainer

    val initialDisplayName = remember(decodedGenreId) {
        (GenreParser.split(decodedGenreId).firstOrNull() ?: UNKNOWN_GENRE_ID)
            .replace("_", " ")
            .split(" ")
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
    val genreDisplayName = themeGenre?.name ?: uiState.genre?.name ?: initialDisplayName
    val genreShuffleLabel = stringResource(Res.string.presentation_batch_b_genre_shuffle_label, genreDisplayName)
    val genreFastScrollLabelProvider = remember(uiState.flattenedItems, uiState.sortOption) {
        { index: Int ->
            genreFastScrollLabel(
                items = uiState.flattenedItems,
                index = index,
                sortOption = uiState.sortOption
            )
        }
    }

    var showSortSheet by remember { mutableStateOf(false) }
    var showSongOptionsSheet by remember { mutableStateOf<Song?>(null) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<ImmutableList<Song>>(persistentListOf()) }
    var showQuickFillDialog by remember { mutableStateOf(false) }

    val isUnknownGenre = remember(decodedGenreId) {
        GenreParser.split(decodedGenreId).isEmpty()
    }

    val customGenres by playerViewModel.customGenres.collectAsStateWithLifecycle()
    val isMiniPlayerVisible = stablePlayerState.currentSong != null
    val fabBottomPadding by animateDpAsState(
        targetValue = if (isMiniPlayerVisible) MiniPlayerHeight + systemNavBarInset + 16.dp else systemNavBarInset + 16.dp,
        label = "fabPadding"
    )

    val baseColorScheme = MaterialTheme.colorScheme
    val genreColorScheme = remember(themeGenre, decodedGenreId, darkMode, baseColorScheme) {
        GenreThemeUtils.getGenreDetailColorScheme(
            genre = themeGenre,
            fallbackGenreId = decodedGenreId,
            isDark = darkMode,
            baseScheme = baseColorScheme
        )
    }

    MaterialTheme(colorScheme = genreColorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
            val displayItems = if (isTransitionFinished || uiState.flattenedItems.size < 20) {
                uiState.flattenedItems
            } else {
                uiState.flattenedItems.take(20)
            }
            val dragSelectSongAt: (Int) -> Song? = remember(displayItems) {
                { index -> (displayItems.getOrNull(index) as? GenreDetailListItem.SongItem)?.song }
            }

            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(
                    top = minTopBarHeight + 8.dp,
                    start = 8.dp,
                    end = if (showScrollBar) 24.dp else 8.dp,
                    bottom = fabBottomPadding + 148.dp
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .offset {
                        val extraHeight = (topBarHeight.value - minTopBarHeightPx).roundToInt()
                        IntOffset(0, extraHeight)
                    }
                    .dragToSelect(
                        state = dragSelectState,
                        listState = lazyListState,
                        itemAt = dragSelectSongAt,
                        itemKey = Song::id,
                        selectedKeys = currentSelectedSongIds,
                        onSelectionChange = onSongDragSelectionChange,
                        topInset = minTopBarHeight,
                        bottomInset = when {
                            isSelectionMode -> selectionActionsOverlayHeight
                            isMiniPlayerVisible -> systemNavBarInset + MiniPlayerHeight
                            else -> systemNavBarInset
                        }
                    )
            ) {
                items(
                    items = displayItems,
                    key = { it.key },
                    contentType = { it::class }
                ) { item ->
                    when (item) {
                        is GenreDetailListItem.ArtistHeader -> {
                            GenreArtistHeader(item.artistName, item.artistImageUrl)
                        }
                        is GenreDetailListItem.AlbumHeader -> {
                            GenreAlbumHeader(
                                album = item.album,
                                useArtistStyle = item.useArtistStyle,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(song, uiState.sortedSongs, genreDisplayName)
                                }
                            )
                        }
                        is GenreDetailListItem.SongItem -> {
                            GenreSongItemWrapper(
                                item = item,
                                stablePlayerState = stablePlayerState,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(song, uiState.sortedSongs, genreDisplayName)
                                },
                                onMoreOptionsClick = { song -> showSongOptionsSheet = song },
                                onSwipeToQueue = swipeToQueue,
                                isSelectionMode = isSelectionMode,
                                isSelected = item.song.id in selectedSongIds,
                                selectionIndex = multiSelectionState.getSelectionIndex(item.song.id),
                                onLongPress = {
                                    onSongLongPress(item.song)
                                    dragSelectState.onItemLongPressed(item.song)
                                }
                            )
                        }
                        is GenreDetailListItem.Spacer -> {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(item.heightDp.dp)
                                    .run {
                                        if (item.useSurfaceBackground) background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                        else this
                                    }
                            )
                        }
                        is GenreDetailListItem.Divider -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                HorizontalDivider(modifier = Modifier.alpha(0.3f))
                            }
                        }
                    }
                }
            }

            if (showScrollBar) {
                ExpressiveScrollBar(
                    listState = lazyListState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            top = minTopBarHeight + 12.dp,
                            bottom = fabBottomPadding + 112.dp
                        ),
                    dragLabelProvider = genreFastScrollLabelProvider
                )
            }

            GenreCollapsibleTopBar(
                title = genreDisplayName,
                collapseFraction = collapseFraction,
                headerHeight = currentTopBarHeightDp,
                onBackPressed = onBack,
                startColor = startColor,
                contentColor = contentColor,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                collapsedContentColor = MaterialTheme.colorScheme.onSurface
            )

            SelectionCountPill(
                selectedCount = selectedSongs.size,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(6f)
                    .padding(top = minTopBarHeight + 24.dp)
            )

            if (isSelectionMode) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            selectionActionsOverlayHeight = with(density) { size.height.toDp() }
                        }
                        .padding(start = 16.dp, end = 16.dp, bottom = fabBottomPadding + 16.dp)
                        .zIndex(10f)
                ) {
                    SelectionActionRow(
                        selectedCount = selectedSongs.size,
                        onSelectAll = { multiSelectionState.selectAll(uiState.sortedSongs) },
                        onDeselect = { multiSelectionState.clearSelection() },
                        onOptionsClick = { showMultiSelectionSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = fabBottomPadding + 26.dp, end = 16.dp)
                        .zIndex(10f)
                ) {
                    MediumFloatingActionButton(
                        onClick = { showSortSheet = true },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = AbsoluteSmoothCornerShape(24.dp, 60)
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.MoreVert,
                            contentDescription = stringResource(Res.string.cd_options),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            if (showSortSheet) {
                GenreSortBottomSheet(
                    onDismiss = { showSortSheet = false },
                    currentSort = uiState.sortOption,
                    onSortSelected = {
                        viewModel.updateSortOption(it)
                        showSortSheet = false
                    },
                    onShuffle = {
                        if (uiState.sortedSongs.isNotEmpty()) {
                            playerViewModel.playSongsShuffled(
                                songsToPlay = uiState.sortedSongs,
                                queueName = genreShuffleLabel,
                                startAtZero = true
                            )
                            showSortSheet = false
                        }
                    },
                    headerContent = if (isUnknownGenre) {
                        {
                            Button(
                                onClick = {
                                    showSortSheet = false
                                    showQuickFillDialog = true
                                },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                shape = AbsoluteSmoothCornerShape(16.dp, 60)
                            ) {
                                SymbolIcon(MaterialSymbols.AutoFixHigh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(Res.string.genre_quick_fill),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else null
                )
            }

            MaterialTheme(colorScheme = baseColorScheme) {
                QuickFillDialog(
                    visible = showQuickFillDialog,
                    songs = remember(uiState.songs) { uiState.songs.toImmutableList() },
                    customGenres = customGenres,
                    onDismiss = { showQuickFillDialog = false },
                    onApply = { selectedList, targetGenre ->
                        playerViewModel.addCustomGenre(targetGenre)
                        playerViewModel.sendToast("Tagged ${selectedList.size} track(s) as $targetGenre")
                        showQuickFillDialog = false
                    },
                    onAddCustomGenre = { genreName ->
                        playerViewModel.addCustomGenre(genreName)
                    }
                )
            }

            showSongOptionsSheet?.let { song ->
                RecentlyPlayedSongOptionsSheet(
                    song = song,
                    queueSongs = uiState.sortedSongs.toImmutableList(),
                    queueName = genreDisplayName,
                    playerViewModel = playerViewModel,
                    playlistViewModel = playlistViewModel,
                    onDismiss = { showSongOptionsSheet = null },
                    onNavigateToAlbum = { targetSong ->
                        if (targetSong.albumId > 0L) onOpenAlbum(targetSong.albumId.toString())
                    },
                    onNavigateToArtist = { artistId -> onOpenArtist(artistId) },
                    onNavigateToGenre = { targetSong ->
                        targetSong.genre?.takeIf { it.isNotBlank() }?.let(onOpenGenre)
                    }
                )
            }

            if (showPlaylistBottomSheet && playlistSheetSongs.isNotEmpty()) {
                PlaylistBottomSheet(
                    playlistUiState = playlistUiState,
                    songs = playlistSheetSongs,
                    onDismiss = { showPlaylistBottomSheet = false },
                    bottomBarHeight = fabBottomPadding,
                    playerViewModel = playerViewModel,
                    playlistViewModel = playlistViewModel
                )
            }

            if (showMultiSelectionSheet && selectedSongs.isNotEmpty()) {
                val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
                MultiSelectionBottomSheet(
                    selectedSongs = selectedSongs.toImmutableList(),
                    favoriteSongIds = favoriteIds,
                    onDismiss = { showMultiSelectionSheet = false },
                    onPlayAll = {
                        playerViewModel.playSelectedSongs(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onAddToQueue = {
                        playerViewModel.addSelectedToQueue(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onPlayNext = {
                        playerViewModel.addSelectedAsNext(selectedSongs)
                        showMultiSelectionSheet = false
                    },
                    onAddToPlaylist = {
                        playlistSheetSongs = selectedSongs.toImmutableList()
                        showMultiSelectionSheet = false
                        showPlaylistBottomSheet = true
                    },
                    onToggleLikeAll = {
                        playerViewModel.toggleLikeSelectedSongs(selectedSongs)
                        multiSelectionState.clearSelection()
                        showMultiSelectionSheet = false
                    }
                )
            }

            if (uiState.isLoadingSongs) {
                ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

private fun genreFastScrollLabel(
    items: List<GenreDetailListItem>,
    index: Int,
    sortOption: SortOption
): String? {
    if (items.isEmpty()) return null
    val clampedIndex = index.coerceIn(0, items.lastIndex)
    for (candidateIndex in clampedIndex downTo 0) {
        val label = items[candidateIndex].fastScrollLabel(sortOption)
        if (!label.isNullOrBlank()) return label
    }
    return null
}

private fun GenreDetailListItem.fastScrollLabel(sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.ARTIST -> when (this) {
            is GenreDetailListItem.ArtistHeader -> extractFastScrollGlyph(artistName)
            is GenreDetailListItem.AlbumHeader -> extractFastScrollGlyph(album.songs.firstOrNull()?.artist)
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.artist)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }

        SortOption.ALBUM -> when (this) {
            is GenreDetailListItem.ArtistHeader -> null
            is GenreDetailListItem.AlbumHeader -> extractFastScrollGlyph(album.name)
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.album)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }

        SortOption.TITLE -> when (this) {
            is GenreDetailListItem.ArtistHeader -> null
            is GenreDetailListItem.AlbumHeader -> null
            is GenreDetailListItem.SongItem -> extractFastScrollGlyph(song.title)
            is GenreDetailListItem.Spacer,
            is GenreDetailListItem.Divider -> null
        }
    }

@Composable
private fun GenreCollapsibleTopBar(
    title: String,
    collapseFraction: Float,
    headerHeight: Dp,
    onBackPressed: () -> Unit,
    startColor: Color,
    containerColor: Color,
    contentColor: Color,
    collapsedContentColor: Color
) {
    val solidAlpha = (collapseFraction * 2f).coerceIn(0f, 1f)
    val animatedContentColor = lerp(
        start = contentColor,
        stop = collapsedContentColor,
        fraction = solidAlpha
    )
    val gradientAlpha = 0.8f * (1f - solidAlpha)
    val verticalGradient = remember(startColor, gradientAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                startColor.copy(alpha = gradientAlpha),
                startColor.copy(alpha = 0f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
            .zIndex(5f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(containerColor.copy(alpha = solidAlpha))
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(verticalGradient)
        )

        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            FilledIconButton(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 4.dp)
                    .zIndex(10f),
                onClick = onBackPressed,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = animatedContentColor.copy(alpha = 0.1f),
                    contentColor = animatedContentColor
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowBack,
                    contentDescription = stringResource(Res.string.auth_cd_back),
                    tint = animatedContentColor
                )
            }

            ExpressiveTopBarContent(
                title = title,
                collapseFraction = collapseFraction,
                modifier = Modifier.fillMaxSize(),
                collapsedTitleStartPadding = 68.dp,
                expandedTitleStartPadding = 20.dp,
                maxLines = 1,
                contentColor = animatedContentColor
            )
        }
    }
}

@Composable
private fun GenreArtistHeader(
    artistName: String,
    artistImageUrl: String?
) {
    val headerShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTR = 24.dp, smoothnessAsPercentTR = 60,
            cornerRadiusTL = 24.dp, smoothnessAsPercentTL = 60,
            cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0,
            cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f),
        shape = headerShape,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (!artistImageUrl.isNullOrBlank()) {
                        SmartImage(
                            model = artistImageUrl,
                            contentDescription = artistName,
                            modifier = Modifier.fillMaxSize(),
                            shape = CircleShape
                        )
                    } else {
                        SymbolIcon(
                            symbol = MaterialSymbols.Person,
                            contentDescription = stringResource(Res.string.cd_generic_artist),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp).fillMaxSize()
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))
                Text(
                    text = artistName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun GenreAlbumHeader(
    album: AlbumData,
    useArtistStyle: Boolean,
    onSongClick: (Song) -> Unit
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
    val shape = remember(useArtistStyle) {
        if (useArtistStyle) {
            RectangleShape
        } else {
            AbsoluteSmoothCornerShape(
                cornerRadiusTR = 24.dp, smoothnessAsPercentTR = 60,
                cornerRadiusTL = 24.dp, smoothnessAsPercentTL = 60,
                cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0,
                cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(containerColor, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmartImage(
                model = album.artUri,
                contentDescription = null,
                targetSize = SmartImageCompactListTargetSize,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                val shouldScroll = album.name.length > 20
                if (shouldScroll) {
                    AutoScrollingTextOnDemand(
                        text = album.name,
                        style = MaterialTheme.typography.titleMedium,
                        gradientEdgeColor = MaterialTheme.colorScheme.surface,
                        expansionFractionProvider = { 1f },
                    )
                } else {
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = formatSongCount(album.songs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    if (album.songs.isNotEmpty()) onSongClick(album.songs.first())
                },
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                SymbolIcon(MaterialSymbols.PlayArrow, contentDescription = stringResource(Res.string.cd_play_album))
            }
        }
    }
}

@Composable
private fun GenreSongItemWrapper(
    item: GenreDetailListItem.SongItem,
    stablePlayerState: StablePlayerState,
    onSongClick: (Song) -> Unit,
    onMoreOptionsClick: (Song) -> Unit,
    onSwipeToQueue: ((Song) -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    onLongPress: () -> Unit = {}
) {
    val song = item.song
    val isFirstInAlbum = item.isFirstInAlbum
    val isLastInAlbum = item.isLastInAlbum
    val isLastAlbumInSection = item.isLastAlbumInSection
    val useArtistStyle = item.useArtistStyle

    val songItemShape = remember(isFirstInAlbum, isLastInAlbum) {
        when {
            isFirstInAlbum && isLastInAlbum -> RoundedCornerShape(16.dp)
            isFirstInAlbum -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
            isLastInAlbum -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
            else -> RoundedCornerShape(4.dp)
        }
    }

    val containerShape = remember(isLastInAlbum, isLastAlbumInSection) {
        if (isLastInAlbum && isLastAlbumInSection) {
            AbsoluteSmoothCornerShape(
                cornerRadiusTR = 0.dp, smoothnessAsPercentTR = 0,
                cornerRadiusTL = 0.dp, smoothnessAsPercentTL = 0,
                cornerRadiusBR = 24.dp, smoothnessAsPercentBR = 60,
                cornerRadiusBL = 24.dp, smoothnessAsPercentBL = 60
            )
        } else {
            RectangleShape
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f), containerShape)
            .padding(horizontal = 8.dp)
            .padding(bottom = if (isLastInAlbum && !isLastAlbumInSection && useArtistStyle) 8.dp else 0.dp)
    ) {
        Column {
            if (!isFirstInAlbum) Spacer(Modifier.height(2.dp))

            val isCurrent = stablePlayerState.currentSong?.id == song.id
            val isPlaying = stablePlayerState.isPlaying

            EnhancedSongListItem(
                song = song,
                isPlaying = isPlaying,
                isCurrentSong = isCurrent,
                showAlbumArt = false,
                customShape = songItemShape,
                onClick = { onSongClick(song) },
                onMoreOptionsClick = onMoreOptionsClick,
                onSwipeToQueue = onSwipeToQueue?.let { { it(song) } },
                isSelected = isSelected,
                selectionIndex = selectionIndex,
                isSelectionMode = isSelectionMode,
                onLongPress = onLongPress
            )

            if (isLastInAlbum) Spacer(Modifier.height(8.dp))
        }
    }
}
