@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalTextApi::class
)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.LibraryTabId
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.SortOption
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.data.model.toLibraryTabIdOrNull
import com.hitarashi.multibox.data.preferences.LibraryNavigationMode
import com.hitarashi.multibox.data.worker.SyncProgress
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.encodePercentEncoded
import com.hitarashi.multibox.shared.ui.components.BatchPlaylistPickerSheet
import com.hitarashi.multibox.shared.ui.components.DeletePlaylistsConfirmationDialog
import com.hitarashi.multibox.shared.ui.components.DownloadsBadgeButton
import com.hitarashi.multibox.shared.ui.components.DownloadsManagerBottomSheet
import com.hitarashi.multibox.shared.ui.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.shared.ui.components.GenreMultiSelectionOptionSheet
import com.hitarashi.multibox.shared.ui.components.LibraryActionRow
import com.hitarashi.multibox.shared.ui.components.LibrarySortBottomSheet
import com.hitarashi.multibox.shared.ui.components.MultiSelectionBottomSheet
import com.hitarashi.multibox.shared.ui.components.OfflineModeTogglePill
import com.hitarashi.multibox.shared.ui.components.PlaylistMultiSelectionBottomSheet
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.ReorderTabsSheet
import com.hitarashi.multibox.shared.ui.components.SelectionActionRow
import com.hitarashi.multibox.shared.ui.components.ToggleSegmentButton
import com.hitarashi.multibox.shared.ui.components.rememberOpenFilePickerLauncher
import com.hitarashi.multibox.shared.ui.components.resolveMainScreenBottomGradientHeight
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.selection.appendDistinctSelection
import com.hitarashi.multibox.shared.ui.selection.selectionIndex
import com.hitarashi.multibox.shared.ui.selection.toggleOrderedSelection
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.withInterfaceFont
import com.hitarashi.multibox.shared.ui.util.symbol
import com.hitarashi.multibox.shared.ui.util.titleRes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_merge
import multibox.shared.generated.resources.audio_bookmarks_cd_open
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.library_background_sync_cache
import multibox.shared.generated.resources.library_background_sync_cloud
import multibox.shared.generated.resources.library_background_sync_lyrics
import multibox.shared.generated.resources.library_tab_folders
import multibox.shared.generated.resources.library_tab_songs
import multibox.shared.generated.resources.no_valid_songs
import multibox.shared.generated.resources.presentation_batch_d_edit_library_tabs_cd
import multibox.shared.generated.resources.presentation_batch_d_library_tabs_sheet_subtitle
import multibox.shared.generated.resources.presentation_batch_d_library_tabs_sheet_title
import multibox.shared.generated.resources.presentation_batch_d_library_title
import multibox.shared.generated.resources.presentation_batch_d_merge_playlists_body
import multibox.shared.generated.resources.presentation_batch_d_merge_playlists_placeholder
import multibox.shared.generated.resources.presentation_batch_d_merge_playlists_prompt
import multibox.shared.generated.resources.presentation_batch_d_merge_playlists_title
import multibox.shared.generated.resources.presentation_batch_d_open_settings_cd
import multibox.shared.generated.resources.presentation_batch_d_playlist_view
import multibox.shared.generated.resources.presentation_batch_d_reorder_tabs_cd
import multibox.shared.generated.resources.presentation_batch_d_reorder_tabs_label
import multibox.shared.generated.resources.presentation_batch_d_sort_by
import multibox.shared.generated.resources.presentation_batch_d_view_grid
import multibox.shared.generated.resources.presentation_batch_d_view_list
import multibox.shared.generated.resources.presentation_batch_d_view_section_view
import multibox.shared.generated.resources.sync_in_progress
import multibox.shared.generated.resources.sync_processing
import multibox.shared.generated.resources.sync_scanning
import multibox.shared.generated.resources.syncing_library
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs

private val LibrarySelectionLog = Logger.withTag("LibrarySelection")
private const val LibraryCompactTitleWidthMin = 1f
private const val LibraryCompactTitleWidthMax = 100f

@Composable
fun LibraryScreen(
    playerViewModel: SharedPlayerViewModel,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenGenre: (String) -> Unit = {},
    onOpenAudioBookmarks: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    libraryViewModel: LibraryViewModel = koinViewModel(),
    playlistViewModel: PlaylistViewModel = koinViewModel()
) {
    val playerUiState by playerViewModel.playerUiState.collectAsStateWithLifecycle()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val libraryNavigationMode by playerViewModel.libraryNavigationMode.collectAsStateWithLifecycle()
    val offlineModeEnabled by playerViewModel.offlineModeEnabled.collectAsStateWithLifecycle()
    val downloadsUiState by playerViewModel.downloadsUiState.collectAsStateWithLifecycle()
    val isSortingSheetVisible by playerViewModel.isSortingSheetVisible.collectAsStateWithLifecycle()
    val availableSortOptions by playerViewModel.availableSortOptions.collectAsStateWithLifecycle()
    val genresState by playerViewModel.libraryGenres.collectAsStateWithLifecycle()
    val currentGenreSortOption by playerViewModel.currentGenreSortOption.collectAsStateWithLifecycle()
    val isGenreGridView by playerViewModel.isGenreGridView.collectAsStateWithLifecycle()
    val isSyncing by playerViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by playerViewModel.syncProgress.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    val tabTitles by playerViewModel.libraryTabsFlow.collectAsStateWithLifecycle()
    val savedTabIndex by playerViewModel.lastLibraryTabIndexFlow.collectAsStateWithLifecycle()
    val isCompactNavigation = libraryNavigationMode == LibraryNavigationMode.COMPACT_PILL

    val visiblePlaylists = remember(playlistUiState.playlists, offlineModeEnabled) {
        if (offlineModeEnabled) {
            playlistUiState.playlists.filter { !it.source.equals("TELEGRAM", ignoreCase = true) }.toImmutableList()
        } else {
            playlistUiState.playlists
        }
    }

    val initialPage = remember(tabTitles, isCompactNavigation) {
        if (isCompactNavigation) {
            infinitePagerInitialPage(tabTitles.size, savedTabIndex)
        } else {
            savedTabIndex.coerceIn(0, (tabTitles.size - 1).coerceAtLeast(0))
        }
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = {
            if (isCompactNavigation && tabTitles.size > 1) Int.MAX_VALUE else tabTitles.size.coerceAtLeast(1)
        }
    )
    val currentTabIndex = resolveTabIndex(pagerState.currentPage, tabTitles.size, isCompactNavigation)
    val visibleCurrentTabId = resolveVisibleLibraryTabId(tabTitles, currentTabIndex, LibraryTabId.SONGS)
    val currentTabTitle = stringResource(visibleCurrentTabId.titleRes)

    LaunchedEffect(tabTitles.size, isCompactNavigation) {
        val target = targetPageForTabIndex(
            currentPage = pagerState.currentPage,
            targetTabIndex = currentTabIndex.coerceIn(0, (tabTitles.size - 1).coerceAtLeast(0)),
            tabCount = tabTitles.size,
            compactMode = isCompactNavigation
        )
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState, tabTitles, isCompactNavigation) {
        snapshotFlow { resolveTabIndex(pagerState.currentPage, tabTitles.size, isCompactNavigation) }
            .distinctUntilChanged()
            .collect { tabIndex ->
                playerViewModel.onLibraryTabSelected(tabIndex)
            }
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Multi-selection holders
    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSongSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds = remember(selectedSongs) { selectedSongs.mapTo(linkedSetOf()) { it.id } }

    var selectedAlbums by remember { mutableStateOf<ImmutableList<Album>>(persistentListOf()) }
    var selectedArtists by remember { mutableStateOf<ImmutableList<Artist>>(persistentListOf()) }
    var selectedGenres by remember { mutableStateOf<ImmutableList<Genre>>(persistentListOf()) }
    val selectedAlbumIds = remember(selectedAlbums) { selectedAlbums.mapTo(linkedSetOf()) { it.id } }
    val selectedArtistIds = remember(selectedArtists) { selectedArtists.mapTo(linkedSetOf()) { it.id } }
    val selectedGenreIds = remember(selectedGenres) { selectedGenres.mapTo(linkedSetOf()) { it.id } }
    val isAlbumSelectionMode = selectedAlbums.isNotEmpty()
    val isArtistSelectionMode = selectedArtists.isNotEmpty()
    val isGenreSelectionMode = selectedGenres.isNotEmpty()

    val playlistSelectionHolder = playerViewModel.playlistSelectionStateHolder
    val selectedPlaylists by playlistSelectionHolder.selectedPlaylists.collectAsStateWithLifecycle()
    val isPlaylistSelectionMode by playlistSelectionHolder.isSelectionMode.collectAsStateWithLifecycle()
    val selectedPlaylistIds = remember(selectedPlaylists) { selectedPlaylists.mapTo(linkedSetOf()) { it.id } }

    val latestSelectedAlbums by rememberUpdatedState(selectedAlbums)
    val latestSelectedArtists by rememberUpdatedState(selectedArtists)
    val latestSelectedSongIds by rememberUpdatedState(selectedSongIds)

    var showMultiSelectionSheet by remember { mutableStateOf(false) }
    var showGenreMultiSelectionSheet by remember { mutableStateOf(false) }
    var showPlaylistMultiSelectionSheet by remember { mutableStateOf(false) }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var pendingPlaylistSongs by remember { mutableStateOf<ImmutableList<Song>>(persistentListOf()) }
    var showDeletePlaylistConfirmation by remember { mutableStateOf(false) }
    var pendingDeletePlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var showMergePlaylistDialog by remember { mutableStateOf(false) }
    var pendingMergePlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showTabSwitcherSheet by remember { mutableStateOf(false) }
    var showReorderTabsSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var songForOptionsSheet by remember { mutableStateOf<Song?>(null) }

    var showLocateButton by remember { mutableStateOf(false) }
    var locateCurrentSongAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var shuffleRotation by remember { mutableFloatStateOf(0f) }

    val noValidSongsMsg = stringResource(Res.string.no_valid_songs)
    val importM3uLauncher = rememberOpenFilePickerLauncher(
        mimeTypes = listOf("audio/x-mpegurl", "audio/mpegurl", "*/*")
    ) { uri ->
        if (!uri.isNullOrBlank()) {
            playlistViewModel.importM3u(uri)
        }
    }

    val clearResolvedCategorySelection: () -> Unit = remember(multiSelectionState) {
        {
            selectedAlbums = persistentListOf()
            selectedArtists = persistentListOf()
            selectedGenres = persistentListOf()
            multiSelectionState.clearSelection()
            showMultiSelectionSheet = false
            showGenreMultiSelectionSheet = false
        }
    }

    val toggleAlbumSelection: (Album) -> Unit = remember(multiSelectionState) {
        { album ->
            multiSelectionState.clearSelection()
            showMultiSelectionSheet = false
            selectedAlbums = toggleOrderedSelection(selectedAlbums, album, Album::id).toImmutableList()
        }
    }
    val toggleArtistSelection: (Artist) -> Unit = remember(multiSelectionState) {
        { artist ->
            multiSelectionState.clearSelection()
            showMultiSelectionSheet = false
            selectedArtists = toggleOrderedSelection(selectedArtists, artist, Artist::id).toImmutableList()
        }
    }
    val toggleGenreSelection: (Genre) -> Unit = remember {
        { genre ->
            selectedGenres = toggleOrderedSelection(selectedGenres, genre, Genre::id).toImmutableList()
        }
    }

    val openSelectedAlbumActions: () -> Unit = remember(playerViewModel, scope) {
        {
            val selectionSnapshot = latestSelectedAlbums.toList()
            val snapshotIds = selectionSnapshot.map(Album::id)
            scope.launch {
                runCatching {
                    playerViewModel.resolveAlbumSongsForBatchActions(selectionSnapshot)
                }.onSuccess { songs ->
                    if (latestSelectedAlbums.map(Album::id) == snapshotIds) {
                        if (songs.isEmpty()) {
                            playerViewModel.sendToast(noValidSongsMsg)
                        } else {
                            multiSelectionState.replaceSelection(songs)
                            showMultiSelectionSheet = true
                        }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    LibrarySelectionLog.e(err) { "Unable to resolve selected albums" }
                    playerViewModel.sendToast(noValidSongsMsg)
                }
            }
        }
    }

    val openSelectedArtistActions: () -> Unit = remember(playerViewModel, scope) {
        {
            val selectionSnapshot = latestSelectedArtists.toList()
            val snapshotIds = selectionSnapshot.map(Artist::id)
            scope.launch {
                runCatching {
                    playerViewModel.resolveArtistSongsForBatchActions(selectionSnapshot)
                }.onSuccess { songs ->
                    if (latestSelectedArtists.map(Artist::id) == snapshotIds) {
                        if (songs.isEmpty()) {
                            playerViewModel.sendToast(noValidSongsMsg)
                        } else {
                            multiSelectionState.replaceSelection(songs)
                            showMultiSelectionSheet = true
                        }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    LibrarySelectionLog.e(err) { "Unable to resolve selected artists" }
                    playerViewModel.sendToast(noValidSongsMsg)
                }
            }
        }
    }

    val hasSelectionInCurrentTab = when (visibleCurrentTabId) {
        LibraryTabId.SONGS, LibraryTabId.LIKED, LibraryTabId.FOLDERS -> isSongSelectionMode
        LibraryTabId.ALBUMS -> isAlbumSelectionMode
        LibraryTabId.ARTISTS -> isArtistSelectionMode
        LibraryTabId.GENRES -> isGenreSelectionMode
        LibraryTabId.PLAYLISTS -> isPlaylistSelectionMode
    }

    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    val headerContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val hasCurrentSong = stablePlayerState.currentSong != null && stablePlayerState.currentSong != Song.emptySong()
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode, useNavigationRail)

    val gradientColors = listOf(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        MaterialTheme.colorScheme.surfaceContainerLowest
    )
    val gradientBrush = Brush.verticalGradient(gradientColors)

    var manualRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(isSyncing) {
        if (!isSyncing && manualRefreshing) {
            manualRefreshing = false
        }
    }

    ExpressivePullToRefreshBox(
        isRefreshing = manualRefreshing && isSyncing,
        onRefresh = {
            manualRefreshing = true
            playerViewModel.triggerSync()
            scope.launch {
                delay(1500)
                if (!isSyncing) manualRefreshing = false
            }
        },
        enabled = !hasSelectionInCurrentTab,
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            modifier = Modifier.background(brush = gradientBrush),
            topBar = {
                Column(
                    modifier = Modifier.background(headerContainerColor)
                ) {
                    TopAppBar(
                        title = {
                            if (isCompactNavigation) {
                                LibraryNavigationCompactTitle(
                                    modifier = Modifier.padding(start = 2.dp),
                                    title = currentTabTitle,
                                    pageIndex = pagerState.currentPage,
                                    onClick = { showTabSwitcherSheet = true },
                                    onSwipeLeft = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                    onSwipeRight = {
                                        scope.launch {
                                            if (pagerState.currentPage > 0) {
                                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                            }
                                        }
                                    }
                                )
                            } else {
                                Text(
                                    modifier = Modifier.padding(start = 8.dp),
                                    text = stringResource(Res.string.presentation_batch_d_library_title),
                                    fontFamily = RoundedSans,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 30.sp,
                                    letterSpacing = 0.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            OfflineModeTogglePill(
                                enabled = offlineModeEnabled,
                                onClick = { playerViewModel.toggleOfflineMode() },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            DownloadsBadgeButton(
                                activeCount = downloadsUiState.activeCount,
                                downloadedCount = downloadsUiState.downloadedCount,
                                onClick = { showDownloadsSheet = true },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            FilledIconButton(
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                onClick = onOpenAudioBookmarks
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Bookmark,
                                    contentDescription = stringResource(Res.string.audio_bookmarks_cd_open)
                                )
                            }
                            FilledIconButton(
                                modifier = Modifier.padding(end = 14.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                onClick = onOpenSettings
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Settings,
                                    contentDescription = stringResource(Res.string.presentation_batch_d_open_settings_cd)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )

                    if (!isCompactNavigation) {
                        PrimaryScrollableTabRow(
                            selectedTabIndex = currentTabIndex,
                            containerColor = Color.Transparent,
                            edgePadding = 12.dp,
                            indicator = {},
                            divider = {}
                        ) {
                            tabTitles.forEachIndexed { index, rawId ->
                                val tabId = rawId.toLibraryTabIdOrNull() ?: LibraryTabId.SONGS
                                TabAnimation(
                                    index = index,
                                    selectedIndex = currentTabIndex,
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(
                                                targetPageForTabIndex(
                                                    currentPage = pagerState.currentPage,
                                                    targetTabIndex = index,
                                                    tabCount = tabTitles.size,
                                                    compactMode = isCompactNavigation
                                                )
                                            )
                                        }
                                    }
                                ) {
                                    Text(
                                        text = stringResource(tabId.titleRes).uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (currentTabIndex == index) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                            TabAnimation(
                                index = -1,
                                selectedIndex = currentTabIndex,
                                onClick = { showReorderTabsSheet = true }
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Edit,
                                    contentDescription = stringResource(Res.string.presentation_batch_d_reorder_tabs_cd),
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                                )
                            }
                        }
                    } else {
                        CompactLibraryPagerIndicator(
                            currentIndex = currentTabIndex,
                            pageCount = tabTitles.size,
                            modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ) { innerScaffoldPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerScaffoldPadding)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = hasSelectionInCurrentTab,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically { -it / 4 }) togetherWith
                                (fadeOut(tween(140)) + slideOutVertically { -it / 4 })
                        },
                        label = "LibraryToolbarSelectionSwitch",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) { selecting ->
                        if (selecting) {
                            when {
                                visibleCurrentTabId == LibraryTabId.PLAYLISTS && isPlaylistSelectionMode -> {
                                    SelectionActionRow(
                                        selectedCount = selectedPlaylists.size,
                                        onSelectAll = { playlistSelectionHolder.selectAll(visiblePlaylists) },
                                        onDeselect = {
                                            playlistSelectionHolder.clearSelection()
                                            showPlaylistMultiSelectionSheet = false
                                        },
                                        onOptionsClick = { showPlaylistMultiSelectionSheet = true }
                                    )
                                }

                                visibleCurrentTabId == LibraryTabId.ALBUMS && isAlbumSelectionMode -> {
                                    SelectionActionRow(
                                        selectedCount = selectedAlbums.size,
                                        onSelectAll = {
                                            selectedAlbums = playerViewModel.albums.value
                                        },
                                        onDeselect = {
                                            selectedAlbums = persistentListOf()
                                            multiSelectionState.clearSelection()
                                            showMultiSelectionSheet = false
                                        },
                                        onOptionsClick = openSelectedAlbumActions
                                    )
                                }

                                visibleCurrentTabId == LibraryTabId.ARTISTS && isArtistSelectionMode -> {
                                    SelectionActionRow(
                                        selectedCount = selectedArtists.size,
                                        onSelectAll = {
                                            scope.launch {
                                                runCatching {
                                                    playerViewModel.getArtistsForCurrentLibrarySelection()
                                                }.onSuccess { allArtists ->
                                                    selectedArtists = appendDistinctSelection(
                                                        current = latestSelectedArtists,
                                                        candidates = allArtists,
                                                        keyOf = Artist::id
                                                    ).toImmutableList()
                                                }
                                            }
                                        },
                                        onDeselect = {
                                            selectedArtists = persistentListOf()
                                            multiSelectionState.clearSelection()
                                            showMultiSelectionSheet = false
                                        },
                                        onOptionsClick = openSelectedArtistActions
                                    )
                                }

                                visibleCurrentTabId == LibraryTabId.GENRES && isGenreSelectionMode -> {
                                    SelectionActionRow(
                                        selectedCount = selectedGenres.size,
                                        onSelectAll = {
                                            selectedGenres = appendDistinctSelection(
                                                current = selectedGenres,
                                                candidates = genresState?.genres.orEmpty(),
                                                keyOf = Genre::id
                                            ).toImmutableList()
                                        },
                                        onDeselect = {
                                            selectedGenres = persistentListOf()
                                            showGenreMultiSelectionSheet = false
                                        },
                                        onOptionsClick = { showGenreMultiSelectionSheet = true }
                                    )
                                }

                                else -> {
                                    SelectionActionRow(
                                        selectedCount = selectedSongs.size,
                                        onSelectAll = {
                                            when (visibleCurrentTabId) {
                                                LibraryTabId.LIKED -> scope.launch {
                                                    multiSelectionState.selectAll(
                                                        playerViewModel.getSongsForCurrentFavoriteSelection()
                                                    )
                                                }

                                                LibraryTabId.FOLDERS -> {
                                                    val songsToSelect = sortFolderSongs(
                                                        playerUiState.currentFolder?.songs ?: emptyList(),
                                                        playerUiState.currentFolderSongSortOption
                                                    )
                                                    multiSelectionState.selectAll(songsToSelect)
                                                }

                                                LibraryTabId.SONGS -> scope.launch {
                                                    multiSelectionState.selectAll(
                                                        playerViewModel.getSongsForCurrentLibrarySelection()
                                                    )
                                                }

                                                else -> Unit
                                            }
                                        },
                                        onDeselect = {
                                            multiSelectionState.clearSelection()
                                            showMultiSelectionSheet = false
                                        },
                                        onOptionsClick = { showMultiSelectionSheet = true }
                                    )
                                }
                            }
                        } else {
                            LibraryActionRow(
                                onMainActionClick = {
                                    shuffleRotation += 180f
                                    when (visibleCurrentTabId) {
                                        LibraryTabId.PLAYLISTS -> showCreatePlaylistDialog = true
                                        LibraryTabId.LIKED -> playerViewModel.shuffleFavoriteSongs()
                                        LibraryTabId.ALBUMS -> playerViewModel.playRandomAlbum()
                                        LibraryTabId.ARTISTS -> playerViewModel.shuffleRandomArtist()
                                        LibraryTabId.GENRES -> playerViewModel.shuffleRandomGenre()
                                        else -> playerViewModel.shuffleAllSongs()
                                    }
                                },
                                iconRotation = shuffleRotation,
                                onSortClick = { playerViewModel.showSortingSheet() },
                                onLocateClick = { locateCurrentSongAction?.invoke() },
                                showSortButton = true,
                                showLocateButton = showLocateButton && (visibleCurrentTabId == LibraryTabId.SONGS || visibleCurrentTabId == LibraryTabId.LIKED || visibleCurrentTabId == LibraryTabId.FOLDERS),
                                showImportButton = visibleCurrentTabId == LibraryTabId.PLAYLISTS && !offlineModeEnabled,
                                isPlaylistTab = visibleCurrentTabId == LibraryTabId.PLAYLISTS,
                                onImportM3uClick = { importM3uLauncher() },
                                isFoldersTab = visibleCurrentTabId == LibraryTabId.FOLDERS,
                                currentFolder = playerUiState.currentFolder,
                                folderRootPath = playerUiState.folderSourceRootPath.ifBlank { "/" },
                                folderRootLabel = stringResource(Res.string.library_tab_folders),
                                onFolderClick = { path -> playerViewModel.navigateToFolder(path) },
                                onNavigateBack = { playerViewModel.navigateBackFolder() },
                                showStorageFilterButton = !offlineModeEnabled && visibleCurrentTabId != LibraryTabId.PLAYLISTS && visibleCurrentTabId != LibraryTabId.GENRES && visibleCurrentTabId != LibraryTabId.FOLDERS,
                                currentStorageFilter = playerUiState.currentStorageFilter,
                                onStorageFilterClick = { playerViewModel.toggleStorageFilter() }
                            )
                        }
                    }

                    LibraryInlineSyncIndicator(
                        visible = isSyncing && !manualRefreshing && playerUiState.filteredSongs.isEmpty(),
                        syncProgress = syncProgress
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        beyondViewportPageCount = 0
                    ) { page ->
                        val tabIdx = resolveTabIndex(page, tabTitles.size, isCompactNavigation)
                        val pageTabId = resolveVisibleLibraryTabId(tabTitles, tabIdx, LibraryTabId.SONGS)
                        val isActivePage = tabIdx == currentTabIndex

                        when (pageTabId) {
                            LibraryTabId.SONGS -> {
                                val songsPaging = libraryViewModel.songsPagingFlow.collectAsLazyPagingItems()
                                LibrarySongsTab(
                                    songs = songsPaging,
                                    isLoading = playerUiState.isLoadingLibrary,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    onMoreOptionsClick = { song -> songForOptionsSheet = song },
                                    sortOption = playerUiState.currentSongSortOption,
                                    isSelectionMode = isSongSelectionMode,
                                    selectedSongIds = selectedSongIds,
                                    onSongLongPress = { song ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        multiSelectionState.toggleSelection(song)
                                    },
                                    onSongSelectionToggle = { song -> multiSelectionState.toggleSelection(song) },
                                    getSelectionIndex = multiSelectionState::getSelectionIndex,
                                    currentSelectedSongIds = { latestSelectedSongIds },
                                    onSongDragSelectionChange = { toSelect, toDeselect ->
                                        toSelect.forEach { if (!selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                        toDeselect.forEach { if (selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                    },
                                    onLocateCurrentSongVisibilityChanged = { visible ->
                                        if (isActivePage) showLocateButton = visible
                                    },
                                    onRegisterLocateCurrentSongAction = { action ->
                                        if (isActivePage) locateCurrentSongAction = action
                                    },
                                    storageFilter = playerUiState.currentStorageFilter,
                                    hasCurrentSong = hasCurrentSong
                                )
                            }

                            LibraryTabId.ALBUMS -> {
                                val albumsPaging = libraryViewModel.albumsPagingFlow.collectAsLazyPagingItems()
                                LibraryAlbumsTab(
                                    albums = albumsPaging,
                                    isActivePage = isActivePage,
                                    isLoading = playerUiState.isLoadingLibraryCategories,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    isListView = playerUiState.isAlbumsListView,
                                    currentAlbumSortOption = playerUiState.currentAlbumSortOption,
                                    onAlbumClick = { albumId -> onOpenAlbum(albumId.toString()) },
                                    isSelectionMode = isAlbumSelectionMode,
                                    selectedAlbumIds = selectedAlbumIds,
                                    onAlbumLongPress = { album ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleAlbumSelection(album)
                                    },
                                    onAlbumSelectionToggle = toggleAlbumSelection,
                                    getSelectionIndex = { albumId -> selectionIndex(selectedAlbums, albumId, Album::id) },
                                    storageFilter = playerUiState.currentStorageFilter
                                )
                            }

                            LibraryTabId.ARTISTS -> {
                                val artistsPaging = libraryViewModel.artistsPagingFlow.collectAsLazyPagingItems()
                                LibraryArtistsTab(
                                    artists = artistsPaging,
                                    isLoading = playerUiState.isLoadingLibraryCategories,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    currentArtistSortOption = playerUiState.currentArtistSortOption,
                                    onArtistClick = { artistId -> onOpenArtist(artistId.toString()) },
                                    isSelectionMode = isArtistSelectionMode,
                                    selectedArtistIds = selectedArtistIds,
                                    onArtistLongPress = { artist ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleArtistSelection(artist)
                                    },
                                    onArtistSelectionToggle = toggleArtistSelection,
                                    getSelectionIndex = { artistId -> selectionIndex(selectedArtists, artistId, Artist::id) },
                                    storageFilter = playerUiState.currentStorageFilter
                                )
                            }

                            LibraryTabId.PLAYLISTS -> {
                                LibraryPlaylistsTab(
                                    playlistUiState = playlistUiState,
                                    filteredPlaylists = visiblePlaylists,
                                    onOpenPlaylist = onOpenPlaylist,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    isSelectionMode = isPlaylistSelectionMode,
                                    selectedPlaylistIds = selectedPlaylistIds,
                                    onPlaylistLongPress = { playlist ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        playlistSelectionHolder.toggleSelection(playlist)
                                    },
                                    onPlaylistSelectionToggle = { playlist ->
                                        playlistSelectionHolder.toggleSelection(playlist)
                                    },
                                    isGridView = playerUiState.isPlaylistsGridView
                                )
                            }

                            LibraryTabId.LIKED -> {
                                val favoritePaging = libraryViewModel.favoritesPagingFlow.collectAsLazyPagingItems()
                                LibraryFavoritesTab(
                                    favoriteSongs = favoritePaging,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    onMoreOptionsClick = { song -> songForOptionsSheet = song },
                                    isSelectionMode = isSongSelectionMode,
                                    selectedSongIds = selectedSongIds,
                                    onSongLongPress = { song ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        multiSelectionState.toggleSelection(song)
                                    },
                                    onSongSelectionToggle = { song -> multiSelectionState.toggleSelection(song) },
                                    getSelectionIndex = multiSelectionState::getSelectionIndex,
                                    currentSelectedSongIds = { latestSelectedSongIds },
                                    onSongDragSelectionChange = { toSelect, toDeselect ->
                                        toSelect.forEach { if (!selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                        toDeselect.forEach { if (selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                    },
                                    sortOption = playerUiState.currentFavoriteSortOption,
                                    onLocateCurrentSongVisibilityChanged = { visible ->
                                        if (isActivePage) showLocateButton = visible
                                    },
                                    onRegisterLocateCurrentSongAction = { action ->
                                        if (isActivePage) locateCurrentSongAction = action
                                    },
                                    storageFilter = playerUiState.currentStorageFilter,
                                    hasCurrentSong = hasCurrentSong
                                )
                            }

                            LibraryTabId.FOLDERS -> {
                                LibraryFoldersTab(
                                    folders = playerUiState.musicFolders,
                                    currentFolder = playerUiState.currentFolder,
                                    isLoading = playerUiState.isLoadingLibrary,
                                    onNavigateBack = { playerViewModel.navigateBackFolder() },
                                    onFolderClick = { path -> playerViewModel.navigateToFolder(path) },
                                    onFolderAsPlaylistClick = { folder ->
                                        val encodedPath = encodePercentEncoded(folder.path)
                                        onOpenPlaylist("folder_playlist:$encodedPath")
                                    },
                                    onPlaySong = { song, folderSongs ->
                                        playerViewModel.showAndPlaySong(song, queue = folderSongs, sourceName = "Folder")
                                    },
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    onMoreOptionsClick = { song -> songForOptionsSheet = song },
                                    isPlaylistView = playerUiState.isFoldersPlaylistView,
                                    isPlaylistGridView = playerUiState.isPlaylistsGridView,
                                    currentSortOption = playerUiState.currentFolderSortOption,
                                    songSortOption = playerUiState.currentFolderSongSortOption,
                                    isSelectionMode = isSongSelectionMode,
                                    selectedSongIds = selectedSongIds,
                                    onSongLongPress = { song ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        multiSelectionState.toggleSelection(song)
                                    },
                                    onSongSelectionToggle = { song -> multiSelectionState.toggleSelection(song) },
                                    getSelectionIndex = multiSelectionState::getSelectionIndex,
                                    currentSelectedSongIds = { latestSelectedSongIds },
                                    onSongDragSelectionChange = { toSelect, toDeselect ->
                                        toSelect.forEach { if (!selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                        toDeselect.forEach { if (selectedSongIds.contains(it.id)) multiSelectionState.toggleSelection(it) }
                                    },
                                    onLocateCurrentSongVisibilityChanged = { visible ->
                                        if (isActivePage) showLocateButton = visible
                                    },
                                    onRegisterLocateCurrentSongAction = { action ->
                                        if (isActivePage) locateCurrentSongAction = action
                                    },
                                    onRequestCrossFolderLocate = { targetPath ->
                                        playerViewModel.navigateToFolder(targetPath)
                                    }
                                )
                            }

                            LibraryTabId.GENRES -> {
                                LibraryGenresTab(
                                    state = genresState,
                                    playerViewModel = playerViewModel,
                                    bottomBarHeight = bottomBarHeightDp,
                                    onGenreClick = { genre -> onOpenGenre(genre.name) },
                                    isSelectionMode = isGenreSelectionMode,
                                    selectedGenreIds = selectedGenreIds,
                                    onGenreLongPress = { genre ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleGenreSelection(genre)
                                    },
                                    onGenreSelectionToggle = toggleGenreSelection,
                                    getSelectionIndex = { genreId -> selectionIndex(selectedGenres, genreId, Genre::id) }
                                )
                            }
                        }
                    }
                }

                if (isSyncing && playerUiState.isLoadingInitialSongs) {
                    LibrarySyncOverlay(syncProgress = syncProgress)
                }

                if (bottomGradientHeight > 0.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .height(bottomGradientHeight)
                            .background(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.2f to Color.Transparent,
                                        0.8f to MaterialTheme.colorScheme.surfaceContainerLowest,
                                        1.0f to MaterialTheme.colorScheme.surfaceContainerLowest
                                    )
                                )
                            )
                    )
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialogRedesigned(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name ->
                playlistViewModel.createPlaylist(name = name)
                showCreatePlaylistDialog = false
            }
        )
    }

    if (showDownloadsSheet) {
        DownloadsManagerBottomSheet(
            uiState = downloadsUiState,
            offlineModeEnabled = offlineModeEnabled,
            onToggleOfflineMode = { playerViewModel.setOfflineModeEnabled(it) },
            onRetryDownload = { trackId, codec -> playerViewModel.retryDownload(trackId, codec) },
            onCancelDownload = { trackId, codec -> playerViewModel.cancelDownload(trackId, codec) },
            onDeleteDownload = { trackId, codec -> playerViewModel.deleteDownload(trackId, codec) },
            onClearAllDownloads = { playerViewModel.clearAllDownloads() },
            onDismissRequest = { showDownloadsSheet = false }
        )
    }

    songForOptionsSheet?.let { sheetSong ->
        RecentlyPlayedSongOptionsSheet(
            song = sheetSong,
            queueSongs = persistentListOf(sheetSong),
            queueName = currentTabTitle,
            playFromLibrary = true,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel,
            onDismiss = { songForOptionsSheet = null },
            onNavigateToAlbum = { onOpenAlbum(sheetSong.albumId.toString()) },
            onNavigateToArtist = { artistId -> onOpenArtist(artistId) },
            onNavigateToGenre = { song -> song.genre?.let(onOpenGenre) }
        )
    }

    if (showMultiSelectionSheet && selectedSongs.isNotEmpty()) {
        val favIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
        MultiSelectionBottomSheet(
            selectedSongs = selectedSongs,
            favoriteSongIds = favIds,
            onDismiss = { showMultiSelectionSheet = false },
            onPlayAll = {
                playerViewModel.playSelectedSongs(selectedSongs) { clearResolvedCategorySelection() }
            },
            onAddToQueue = {
                playerViewModel.addSelectedToQueue(selectedSongs) { clearResolvedCategorySelection() }
            },
            onPlayNext = {
                playerViewModel.addSelectedAsNext(selectedSongs) { clearResolvedCategorySelection() }
            },
            onAddToPlaylist = {
                pendingPlaylistSongs = selectedSongs
                clearResolvedCategorySelection()
                showBatchPlaylistPicker = true
            },
            onToggleLikeAll = {
                playerViewModel.toggleLikeSelectedSongs(selectedSongs)
                clearResolvedCategorySelection()
            }
        )
    }

    if (showGenreMultiSelectionSheet && selectedGenres.isNotEmpty()) {
        GenreMultiSelectionOptionSheet(
            selectedGenres = selectedGenres,
            onDismiss = { showGenreMultiSelectionSheet = false },
            onPlay = {
                playerViewModel.playSelectedGenres(selectedGenres)
                selectedGenres = persistentListOf()
                showGenreMultiSelectionSheet = false
            },
            onPlayNext = {
                playerViewModel.addSelectedGenresAsNext(selectedGenres)
                selectedGenres = persistentListOf()
                showGenreMultiSelectionSheet = false
            },
            onAddToQueue = {
                playerViewModel.addSelectedGenresToQueue(selectedGenres)
                selectedGenres = persistentListOf()
                showGenreMultiSelectionSheet = false
            },
            onAddToPlaylist = {
                scope.launch {
                    val resolved = playerViewModel.getSongsForGenres(selectedGenres)
                    if (resolved.isNotEmpty()) {
                        pendingPlaylistSongs = resolved.toImmutableList()
                        showBatchPlaylistPicker = true
                    } else {
                        playerViewModel.sendToast(noValidSongsMsg)
                    }
                    selectedGenres = persistentListOf()
                    showGenreMultiSelectionSheet = false
                }
            }
        )
    }

    if (showBatchPlaylistPicker && pendingPlaylistSongs.isNotEmpty()) {
        BatchPlaylistPickerSheet(
            playlists = visiblePlaylists,
            onDismiss = {
                showBatchPlaylistPicker = false
                pendingPlaylistSongs = persistentListOf()
            },
            onConfirm = { targetPlaylistIds ->
                playlistViewModel.addSongsToPlaylists(
                    songIds = pendingPlaylistSongs.map { it.id },
                    playlistIds = targetPlaylistIds
                )
                showBatchPlaylistPicker = false
                pendingPlaylistSongs = persistentListOf()
            }
        )
    }

    if (showPlaylistMultiSelectionSheet && selectedPlaylists.isNotEmpty()) {
        PlaylistMultiSelectionBottomSheet(
            selectedPlaylists = selectedPlaylists,
            onDismiss = { showPlaylistMultiSelectionSheet = false },
            onDeleteAll = {
                pendingDeletePlaylistIds = selectedPlaylistIds.toList()
                showPlaylistMultiSelectionSheet = false
                showDeletePlaylistConfirmation = true
            },
            onExportAll = {
                playlistViewModel.exportPlaylistsAsM3u(selectedPlaylistIds.toList())
                showPlaylistMultiSelectionSheet = false
                playlistSelectionHolder.clearSelection()
            },
            onMergeAll = {
                pendingMergePlaylistIds = selectedPlaylistIds.toList()
                showMergePlaylistDialog = true
                showPlaylistMultiSelectionSheet = false
            }
        )
    }

    if (showTabSwitcherSheet) {
        LibraryTabSwitcherSheet(
            tabs = tabTitles,
            currentIndex = currentTabIndex,
            onTabSelected = { index ->
                scope.launch {
                    pagerState.animateScrollToPage(
                        targetPageForTabIndex(
                            currentPage = pagerState.currentPage,
                            targetTabIndex = index,
                            tabCount = tabTitles.size,
                            compactMode = isCompactNavigation
                        )
                    )
                }
                showTabSwitcherSheet = false
            },
            onEditClick = {
                showTabSwitcherSheet = false
                showReorderTabsSheet = true
            },
            onDismiss = { showTabSwitcherSheet = false }
        )
    }

    if (showReorderTabsSheet) {
        ReorderTabsSheet(
            tabs = tabTitles,
            onReorder = { newOrder -> playerViewModel.saveLibraryTabsOrder(newOrder) },
            onReset = { playerViewModel.resetLibraryTabsOrder() },
            onDismiss = { showReorderTabsSheet = false }
        )
    }

    if (showDeletePlaylistConfirmation && pendingDeletePlaylistIds.isNotEmpty()) {
        DeletePlaylistsConfirmationDialog(
            count = pendingDeletePlaylistIds.size,
            onConfirm = {
                playlistViewModel.deletePlaylistsInBatch(pendingDeletePlaylistIds)
                playlistSelectionHolder.clearSelection()
                showDeletePlaylistConfirmation = false
                pendingDeletePlaylistIds = emptyList()
            },
            onDismiss = {
                showDeletePlaylistConfirmation = false
                pendingDeletePlaylistIds = emptyList()
            }
        )
    }

    if (showMergePlaylistDialog && pendingMergePlaylistIds.isNotEmpty()) {
        var mergePlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showMergePlaylistDialog = false
                pendingMergePlaylistIds = emptyList()
            },
            title = { Text(stringResource(Res.string.presentation_batch_d_merge_playlists_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.presentation_batch_d_merge_playlists_prompt))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = mergePlaylistName,
                        onValueChange = { mergePlaylistName = it },
                        placeholder = { Text(stringResource(Res.string.presentation_batch_d_merge_playlists_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            Res.string.presentation_batch_d_merge_playlists_body,
                            pendingMergePlaylistIds.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (mergePlaylistName.isNotBlank()) {
                            playlistViewModel.mergePlaylistsIntoOne(pendingMergePlaylistIds, mergePlaylistName.trim())
                            playlistSelectionHolder.clearSelection()
                            showMergePlaylistDialog = false
                            pendingMergePlaylistIds = emptyList()
                        }
                    }
                ) {
                    Text(stringResource(Res.string.action_merge))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMergePlaylistDialog = false
                        pendingMergePlaylistIds = emptyList()
                    }
                ) {
                    Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    if (isSortingSheetVisible) {
        val currentSortOption = when (visibleCurrentTabId) {
            LibraryTabId.SONGS -> playerUiState.currentSongSortOption
            LibraryTabId.ALBUMS -> playerUiState.currentAlbumSortOption
            LibraryTabId.ARTISTS -> playerUiState.currentArtistSortOption
            LibraryTabId.PLAYLISTS -> playlistUiState.currentPlaylistSortOption
            LibraryTabId.FOLDERS -> playerUiState.currentFolderSortOption
            LibraryTabId.LIKED -> playerUiState.currentFavoriteSortOption
            LibraryTabId.GENRES -> currentGenreSortOption
        }
        val onSortChanged: (SortOption) -> Unit = { option ->
            when (visibleCurrentTabId) {
                LibraryTabId.SONGS -> playerViewModel.sortSongs(option)
                LibraryTabId.ALBUMS -> playerViewModel.sortAlbums(option)
                LibraryTabId.ARTISTS -> playerViewModel.sortArtists(option)
                LibraryTabId.PLAYLISTS -> playlistViewModel.sortPlaylists(option)
                LibraryTabId.FOLDERS -> playerViewModel.sortFolders(option)
                LibraryTabId.LIKED -> playerViewModel.sortFavoriteSongs(option)
                LibraryTabId.GENRES -> playerViewModel.sortGenres(option)
            }
        }
        val isFoldersTab = visibleCurrentTabId == LibraryTabId.FOLDERS
        val isAlbumsTab = visibleCurrentTabId == LibraryTabId.ALBUMS
        val isGenresTab = visibleCurrentTabId == LibraryTabId.GENRES
        val isPlaylistsTab = visibleCurrentTabId == LibraryTabId.PLAYLISTS
        val showsFolderSongs = isFoldersTab &&
            (!playerUiState.isFoldersPlaylistView || playerUiState.currentFolder != null)

        LibrarySortBottomSheet(
            title = stringResource(Res.string.presentation_batch_d_sort_by),
            options = availableSortOptions.toImmutableList(),
            selectedOption = currentSortOption,
            onDismiss = { playerViewModel.hideSortingSheet() },
            onOptionSelected = { option ->
                onSortChanged(option)
                playerViewModel.hideSortingSheet()
            },
            onDirectionToggle = onSortChanged,
            secondaryOptions = if (showsFolderSongs) SortOption.FOLDER_SONGS.toImmutableList() else persistentListOf(),
            secondarySelectedOption = playerUiState.currentFolderSongSortOption,
            onSecondaryOptionSelected = { option ->
                playerViewModel.sortFolderSongs(option)
                playerViewModel.hideSortingSheet()
            },
            onSecondaryDirectionToggle = { option ->
                playerViewModel.sortFolderSongs(option)
            },
            primaryTargetLabel = stringResource(Res.string.library_tab_folders),
            secondaryTargetLabel = stringResource(Res.string.library_tab_songs),
            initiallyShowSecondary = showsFolderSongs && playerUiState.currentFolder?.songs?.isNotEmpty() == true,
            showViewToggle = isFoldersTab || isPlaylistsTab,
            viewSectionTitle = stringResource(Res.string.presentation_batch_d_view_section_view),
            viewToggleLabel = stringResource(
                if (isPlaylistsTab) Res.string.presentation_batch_d_view_grid
                else Res.string.presentation_batch_d_playlist_view
            ),
            viewToggleChecked = if (isPlaylistsTab) playerUiState.isPlaylistsGridView else playerUiState.isFoldersPlaylistView,
            onViewToggleChange = { checked ->
                if (isPlaylistsTab) playerViewModel.setPlaylistsGridView(checked)
                else playerViewModel.setFoldersPlaylistView(checked)
            },
            viewToggleContent = when {
                isAlbumsTab -> {
                    {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isList = playerUiState.isAlbumsListView
                            ToggleSegmentButton(
                                modifier = Modifier.weight(1f),
                                active = !isList,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 32.dp,
                                onClick = { playerViewModel.setAlbumsListView(false) },
                                text = stringResource(Res.string.presentation_batch_d_view_grid),
                                symbol = MaterialSymbols.ViewModule
                            )
                            ToggleSegmentButton(
                                modifier = Modifier.weight(1f),
                                active = isList,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 32.dp,
                                onClick = { playerViewModel.setAlbumsListView(true) },
                                text = stringResource(Res.string.presentation_batch_d_view_list),
                                symbol = MaterialSymbols.ViewList
                            )
                        }
                    }
                }

                isGenresTab -> {
                    {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ToggleSegmentButton(
                                modifier = Modifier.weight(1f),
                                active = isGenreGridView,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 32.dp,
                                onClick = { playerViewModel.setGenreGridView(true) },
                                text = stringResource(Res.string.presentation_batch_d_view_grid),
                                symbol = MaterialSymbols.ViewModule
                            )
                            ToggleSegmentButton(
                                modifier = Modifier.weight(1f),
                                active = !isGenreGridView,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 32.dp,
                                onClick = { playerViewModel.setGenreGridView(false) },
                                text = stringResource(Res.string.presentation_batch_d_view_list),
                                symbol = MaterialSymbols.ViewList
                            )
                        }
                    }
                }

                else -> null
            }
        )
    }
}

@Composable
private fun CompactLibraryPagerIndicator(
    currentIndex: Int,
    pageCount: Int,
    modifier: Modifier = Modifier
) {
    if (pageCount <= 1) return

    val safeIndex = positiveMod(currentIndex, pageCount)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val selected = index == safeIndex
            val width by animateDpAsState(
                targetValue = if (selected) 22.dp else 10.dp,
                label = "LibraryCompactPagerIndicatorWidth"
            )
            val alpha by animateFloatAsState(
                targetValue = if (selected) 1f else 0.35f,
                label = "LibraryCompactPagerIndicatorAlpha"
            )

            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(4.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha))
            )
        }
    }
}

@Composable
private fun LibraryInlineSyncIndicator(
    visible: Boolean,
    syncProgress: SyncProgress
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(180)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(160))
    ) {
        val phaseLabel = when (syncProgress.phase) {
            SyncProgress.SyncPhase.FETCHING_MEDIASTORE ->
                stringResource(Res.string.sync_scanning)
            SyncProgress.SyncPhase.PROCESSING_FILES,
            SyncProgress.SyncPhase.SAVING_TO_DATABASE ->
                stringResource(Res.string.sync_processing)
            SyncProgress.SyncPhase.SCANNING_LRC ->
                stringResource(Res.string.library_background_sync_lyrics)
            SyncProgress.SyncPhase.CLEANING_CACHE ->
                stringResource(Res.string.library_background_sync_cache)
            SyncProgress.SyncPhase.SYNCING_CLOUD ->
                stringResource(Res.string.library_background_sync_cloud)
            else ->
                stringResource(Res.string.sync_in_progress)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            LinearWavyProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

@Composable
private fun LibrarySyncOverlay(syncProgress: SyncProgress) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp)
            ) {
                LoadingIndicator(modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (syncProgress.hasProgress && syncProgress.isRunning) {
                        "${syncProgress.currentCount} / ${syncProgress.totalCount}"
                    } else {
                        stringResource(Res.string.syncing_library)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LibraryNavigationCompactTitle(
    modifier: Modifier = Modifier,
    title: String,
    pageIndex: Int,
    onClick: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var availableWidthPx by remember { mutableStateOf(0) }
    val rondValue = 46f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .onSizeChanged { availableWidthPx = it.width }
            .pointerInput(onClick) {
                detectTapGestures(onTap = { onClick() })
            }
            .pointerInput(Unit) {
                var totalDrag = 0f
                val swipeThresholdPx = 50.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        totalDrag += dragAmount
                        change.consume()
                    },
                    onDragEnd = {
                        if (totalDrag > swipeThresholdPx) onSwipeRight()
                        else if (totalDrag < -swipeThresholdPx) onSwipeLeft()
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val availableWidth = if (availableWidthPx > 0) with(density) { availableWidthPx.toDp() } else 400.dp
        val displayedTitle = remember(title) {
            title.replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar().toString() else it.toString() }
        }

        val maxWidthFont = Font(
            resource = Res.font.gflex_variable,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(800),
                FontVariation.width(LibraryCompactTitleWidthMax),
                FontVariation.slant(-10f),
                FontVariation.Setting("ROND", rondValue),
                FontVariation.Setting("XTRA", 520f),
                FontVariation.Setting("YOPQ", 90f),
                FontVariation.Setting("YTLC", 505f)
            )
        )
        val baseTextStyle = remember(maxWidthFont) {
            TextStyle(
                fontFamily = FontFamily(maxWidthFont),
                fontSize = 40.sp,
                lineHeight = 40.sp,
                letterSpacing = (-0.2).sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            )
        }.withInterfaceFont()

        val idealTextWidth = remember(displayedTitle, baseTextStyle) {
            with(density) {
                textMeasurer.measure(
                    text = AnnotatedString(displayedTitle),
                    style = baseTextStyle,
                    maxLines = 1,
                    softWrap = false
                ).size.width.toDp()
            }
        }

        val maxAllowedWidth = (availableWidth - 24.dp).coerceAtLeast(0.dp)
        val widthCompressionRatio = if (idealTextWidth.value > 0f) {
            (maxAllowedWidth.value / idealTextWidth.value).coerceIn(0f, 1f)
        } else 1f
        val conservativeRatio = (widthCompressionRatio * 0.9f).coerceIn(0f, 1f)

        val targetWidthAxis = if (conservativeRatio >= 0.3f) {
            LibraryCompactTitleWidthMin +
                (LibraryCompactTitleWidthMax - LibraryCompactTitleWidthMin) *
                ((conservativeRatio - 0.3f) / 0.7f)
        } else {
            LibraryCompactTitleWidthMin
        }
        val animatedWidthAxis by animateFloatAsState(
            targetValue = targetWidthAxis,
            label = "LibraryHeaderTitleWidthAxis"
        )

        val targetWeight = remember(conservativeRatio) {
            if (conservativeRatio < 0.3f) {
                200 + (600 * (conservativeRatio / 0.3f).coerceIn(0f, 1f)).toInt()
            } else 800
        }
        val targetFontSize = remember(conservativeRatio) {
            if (conservativeRatio < 0.4f) {
                (14f + (26f * (conservativeRatio / 0.4f).coerceIn(0f, 1f))).sp
            } else 40.sp
        }
        val targetScaleX = remember(conservativeRatio) {
            if (conservativeRatio < 0.3f) 0.5f + 0.5f * (conservativeRatio / 0.3f) else 1f
        }
        val animatedScaleX by animateFloatAsState(
            targetValue = targetScaleX,
            label = "LibraryHeaderTitleScaleX"
        )
        val targetLetterSpacing = remember(conservativeRatio) {
            if (conservativeRatio < 1f) (-0.2 - (1.3 * (1f - conservativeRatio))).sp else (-0.2).sp
        }

        val snappedWidthAxis = (kotlin.math.round(animatedWidthAxis.coerceAtLeast(1f) / 4f) * 4f)
            .coerceAtLeast(1f)
        val dynamicFont = Font(
            resource = Res.font.gflex_variable,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(targetWeight),
                FontVariation.width(snappedWidthAxis),
                FontVariation.slant(-10f),
                FontVariation.Setting("ROND", rondValue),
                FontVariation.Setting("XTRA", 520f),
                FontVariation.Setting("YOPQ", 90f),
                FontVariation.Setting("YTLC", 505f)
            )
        )
        val titleColor = MaterialTheme.colorScheme.onPrimaryContainer
        val dynamicFontFamily = remember(dynamicFont) { FontFamily(dynamicFont) }
        val finalTextStyle = remember(
            dynamicFontFamily,
            targetFontSize,
            targetLetterSpacing,
            titleColor
        ) {
            TextStyle(
                fontFamily = dynamicFontFamily,
                fontSize = targetFontSize,
                lineHeight = targetFontSize,
                letterSpacing = targetLetterSpacing,
                color = titleColor,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            )
        }.withInterfaceFont()

        Box(
            modifier = Modifier
                .padding(end = 12.dp)
                .offset(y = 2.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            AnimatedContent(
                targetState = pageIndex to displayedTitle,
                transitionSpec = {
                    val direction = if (targetState.first >= initialState.first) 1 else -1
                    (slideInVertically(animationSpec = tween(260)) { height -> direction * height } + fadeIn(tween(260))) togetherWith
                        (slideOutVertically(animationSpec = tween(220)) { height -> -direction * height } + fadeOut(tween(220)))
                },
                contentAlignment = Alignment.CenterStart,
                label = "LibraryHeaderTitleAnimation"
            ) { (_, animatedTitle) ->
                Text(
                    text = animatedTitle,
                    modifier = Modifier
                        .graphicsLayer {
                            this.scaleX = animatedScaleX
                            this.transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .padding(horizontal = 6.dp),
                    style = finalTextStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LibraryTabSwitcherSheet(
    tabs: ImmutableList<String>,
    currentIndex: Int,
    onTabSelected: (Int) -> Unit,
    onEditClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(Res.string.presentation_batch_d_library_tabs_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = RoundedSans
            )
            Text(
                text = stringResource(Res.string.presentation_batch_d_library_tabs_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp, top = 8.dp)
            ) {
                itemsIndexed(
                    items = tabs,
                    key = { index, tab -> "$tab-$index" },
                    contentType = { _, _ -> "library_tab_item" }
                ) { index, rawId ->
                    val tabId = rawId.toLibraryTabIdOrNull() ?: return@itemsIndexed
                    LibraryTabGridItem(
                        tabId = tabId,
                        isSelected = index == currentIndex,
                        onClick = { onTabSelected(index) }
                    )
                }

                item(
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "reorder_tabs_action"
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp, max = 60.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onEditClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxHeight()
                                .align(Alignment.CenterEnd)
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Edit,
                                contentDescription = stringResource(Res.string.presentation_batch_d_edit_library_tabs_cd)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(stringResource(Res.string.presentation_batch_d_reorder_tabs_label))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTabGridItem(
    tabId: LibraryTabId,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val iconContainer = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val textColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = containerColor,
        tonalElevation = if (isSelected) 6.dp else 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(iconContainer.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = tabId.symbol(),
                    contentDescription = stringResource(tabId.titleRes),
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Text(
                text = stringResource(tabId.titleRes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }
    }
}

private fun positiveMod(value: Int, mod: Int): Int {
    if (mod <= 0) return 0
    return ((value % mod) + mod) % mod
}

private fun infinitePagerInitialPage(tabCount: Int, selectedTabIndex: Int): Int {
    if (tabCount <= 0) return 0
    val midpoint = Int.MAX_VALUE / 2
    val aligned = midpoint - positiveMod(midpoint, tabCount)
    return aligned + positiveMod(selectedTabIndex, tabCount)
}

private fun resolveTabIndex(page: Int, tabCount: Int, compactMode: Boolean): Int {
    if (tabCount <= 0) return 0
    return if (compactMode) positiveMod(page, tabCount) else page.coerceIn(0, tabCount - 1)
}

internal fun resolveVisibleLibraryTabId(
    tabs: List<String>,
    index: Int,
    fallback: LibraryTabId
): LibraryTabId = tabs.getOrNull(index)?.toLibraryTabIdOrNull() ?: fallback

private fun targetPageForTabIndex(
    currentPage: Int,
    targetTabIndex: Int,
    tabCount: Int,
    compactMode: Boolean
): Int {
    if (tabCount <= 0) return 0
    val safeTarget = positiveMod(targetTabIndex, tabCount)
    if (!compactMode) return safeTarget

    val currentBase = currentPage - positiveMod(currentPage, tabCount)
    val candidate = currentBase + safeTarget
    val prevCandidate = candidate - tabCount
    val nextCandidate = candidate + tabCount

    return listOf(prevCandidate, candidate, nextCandidate)
        .minByOrNull { abs(it - currentPage) }
        ?: candidate
}
