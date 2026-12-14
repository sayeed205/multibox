@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)

package com.hitarashi.multibox.shared.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.SearchFilterType
import com.hitarashi.multibox.data.model.SearchHistoryItem
import com.hitarashi.multibox.data.model.SearchResultItem
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.isSmartPlaylist
import com.hitarashi.multibox.shared.presentation.viewmodel.AppleMusicOnlineSearchUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.ViewportListEnrichmentEffect
import com.hitarashi.multibox.shared.ui.components.collectWindowItems
import com.hitarashi.multibox.shared.presentation.viewmodel.encodePercentEncoded
import com.hitarashi.multibox.shared.ui.components.AlbumMultiSelectionOptionSheet
import com.hitarashi.multibox.shared.ui.components.BatchPlaylistPickerSheet
import com.hitarashi.multibox.shared.ui.components.DeletePlaylistsConfirmationDialog
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.GenreMultiSelectionOptionSheet
import com.hitarashi.multibox.shared.ui.components.MultiSelectionBottomSheet
import com.hitarashi.multibox.shared.ui.components.PlaylistCover
import com.hitarashi.multibox.shared.ui.components.PlaylistMultiSelectionBottomSheet
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.SelectionActionRow
import com.hitarashi.multibox.shared.ui.components.SelectionCountPill
import com.hitarashi.multibox.shared.ui.components.resolveMainScreenBottomGradientHeight
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.SmartImageListTargetSize
import com.hitarashi.multibox.shared.ui.components.albumTitleMarquee
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.screens.search.components.GenreCategoriesGrid
import com.hitarashi.multibox.shared.ui.selection.dragToSelect
import com.hitarashi.multibox.shared.ui.selection.rememberDragToSelectState
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import androidx.compose.runtime.snapshotFlow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_album_art_of
import multibox.shared.generated.resources.cd_artist_format
import multibox.shared.generated.resources.cd_artist_icon
import multibox.shared.generated.resources.cd_clear_search_query
import multibox.shared.generated.resources.cd_delete_search_history_item
import multibox.shared.generated.resources.cd_no_search_results
import multibox.shared.generated.resources.cd_play_album
import multibox.shared.generated.resources.cd_play_artist
import multibox.shared.generated.resources.cd_play_playlist
import multibox.shared.generated.resources.cd_search_history_icon
import multibox.shared.generated.resources.cd_search_icon
import multibox.shared.generated.resources.clear_all
import multibox.shared.generated.resources.library_tab_albums
import multibox.shared.generated.resources.library_tab_artists
import multibox.shared.generated.resources.library_tab_playlists
import multibox.shared.generated.resources.library_tab_songs
import multibox.shared.generated.resources.lyrics
import multibox.shared.generated.resources.presentation_batch_d_open_settings_cd
import multibox.shared.generated.resources.presentation_batch_g_cd_selected
import multibox.shared.generated.resources.recent_searches
import multibox.shared.generated.resources.search_filter_all
import multibox.shared.generated.resources.search_no_results_for_query
import multibox.shared.generated.resources.search_no_results_found
import multibox.shared.generated.resources.search_nothing_found
import multibox.shared.generated.resources.search_placeholder
import multibox.shared.generated.resources.search_try_different_or_filters
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private data class SearchUiSlice(
    val selectedSearchFilter: SearchFilterType = SearchFilterType.ALL,
    val searchResults: ImmutableList<SearchResultItem> = persistentListOf()
)

private const val MAX_ALBUM_MULTI_SELECTION = 6

@Composable
fun SearchScreen(
    paddingValuesParent: PaddingValues = PaddingValues(),
    playerViewModel: SharedPlayerViewModel,
    onOpenAlbum: (albumId: String, highlightTrackId: String?) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenAppleFallback: (url: String, reason: String) -> Unit,
    onOpenSettings: () -> Unit,
    playlistViewModel: PlaylistViewModel = koinViewModel()
) {
    var searchQuery by rememberSaveable { mutableStateOf(playerViewModel.searchQuery) }
    val searchBarState = rememberSearchBarState()
    val textFieldState = rememberTextFieldState(initialText = searchQuery)
    val statusBarTopInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode, useNavigationRail)
    var showPlaylistPickerSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<ImmutableList<Song>>(persistentListOf()) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val parsedAppleLink = remember(searchQuery) { AppleMusicLinkParser.parse(searchQuery) }
    var isResolvingAppleLink by remember { mutableStateOf(false) }

    fun openParsedAppleLink(rawQuery: String) {
        if (isResolvingAppleLink) return
        scope.launch {
            isResolvingAppleLink = true
            val target = playerViewModel.resolveAppleLinkTarget(rawQuery)
            when (target) {
                is AppleMusicLinkTarget.Song -> {
                    val albumId = target.albumId ?: playerViewModel.resolveAlbumIdForAppleTrack(target.trackId)
                    if (!albumId.isNullOrBlank()) {
                        onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + albumId, target.trackId)
                    }
                }
                is AppleMusicLinkTarget.Album -> {
                    onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + target.albumId, target.highlightTrackId)
                }
                is AppleMusicLinkTarget.Artist -> {
                    onOpenArtist(AppleCatalogRepository.APPLE_ROUTE_PREFIX + target.artistId)
                }
                is AppleMusicLinkTarget.Playlist,
                is AppleMusicLinkTarget.Curator,
                is AppleMusicLinkTarget.Station,
                is AppleMusicLinkTarget.Charts -> {
                    onOpenAppleFallback(
                        target.rawUrl,
                        "Open this Apple Music link in your browser or search for an album, artist, or song."
                    )
                }
                is AppleMusicLinkTarget.Unsupported -> {
                    onOpenAppleFallback(target.rawUrl, target.reason)
                }
                is AppleMusicLinkTarget.Search -> {
                    if (target.query.isNotBlank()) {
                        searchQuery = target.query
                        textFieldState.setTextAndPlaceCursorAtEnd(target.query)
                        playerViewModel.updateSearchQuery(target.query)
                        playerViewModel.performSearch(target.query)
                    }
                }
                else -> Unit
            }
            isResolvingAppleLink = false
        }
    }

    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSongSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by multiSelectionState.selectedSongIds.collectAsStateWithLifecycle()
    var showMultiSelectionSheet by remember { mutableStateOf(false) }

    var selectedAlbums by remember { mutableStateOf<ImmutableList<Album>>(persistentListOf()) }
    val selectedAlbumIds = remember(selectedAlbums) { selectedAlbums.mapTo(HashSet()) { it.id } }
    val isAlbumSelectionMode = selectedAlbums.isNotEmpty()
    var showAlbumMultiSelectionSheet by remember { mutableStateOf(false) }

    val playlistSelectionState = playerViewModel.playlistSelectionStateHolder
    val selectedPlaylists by playlistSelectionState.selectedPlaylists.collectAsStateWithLifecycle()
    val isPlaylistSelectionMode by playlistSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedPlaylistIds by playlistSelectionState.selectedPlaylistIds.collectAsStateWithLifecycle()
    var showPlaylistMultiSelectionSheet by remember { mutableStateOf(false) }
    var showDeletePlaylistConfirmation by remember { mutableStateOf(false) }
    var pendingDeletePlaylistIds by remember { mutableStateOf(emptyList<String>()) }

    var selectedGenres by remember { mutableStateOf<ImmutableList<Genre>>(persistentListOf()) }
    val selectedGenreIds = remember(selectedGenres) { selectedGenres.mapTo(HashSet()) { it.id } }
    val isGenreSelectionMode = selectedGenres.isNotEmpty()
    var showGenreMultiSelectionSheet by remember { mutableStateOf(false) }

    val toggleAlbumSelection: (Album) -> Unit = { album ->
        selectedAlbums = if (album.id in selectedAlbumIds) {
            selectedAlbums.filterNot { it.id == album.id }.toImmutableList()
        } else if (selectedAlbums.size < MAX_ALBUM_MULTI_SELECTION) {
            (selectedAlbums + album).toImmutableList()
        } else {
            selectedAlbums
        }
    }

    val toggleGenreSelection: (Genre) -> Unit = { genre ->
        selectedGenres = if (genre.id in selectedGenreIds) {
            selectedGenres.filterNot { it.id == genre.id }.toImmutableList()
        } else {
            (selectedGenres + genre).toImmutableList()
        }
    }

    val searchUiState by remember(playerViewModel.playerUiState) {
        playerViewModel.playerUiState
            .map { state -> SearchUiSlice(state.selectedSearchFilter, state.searchResults) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = SearchUiSlice())

    val currentFilter = searchUiState.selectedSearchFilter
    val searchHistory by remember(playerViewModel.playerUiState) {
        playerViewModel.playerUiState.map { it.searchHistory }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = persistentListOf())
    val onlineSearchUiState by playerViewModel.onlineSearchState.collectAsStateWithLifecycle()
    val genres by playerViewModel.genres.collectAsStateWithLifecycle()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()

    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    var songForOptions by remember { mutableStateOf<Song?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchInputFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchQuery) {
        playerViewModel.performSearch(searchQuery)
    }
    LaunchedEffect(Unit) {
        if (playerViewModel.consumePendingSearchFocus()) {
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
        playerViewModel.searchNavDoubleTapEvents.collect {
            playerViewModel.consumePendingSearchFocus()
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val searchResults = searchUiState.searchResults
    val searchbarCornerRadius = 28.dp
    val isDark = isSystemInDarkTheme()
    val colorScheme = MaterialTheme.colorScheme
    val gradientColors = remember(isDark, colorScheme.primaryContainer, colorScheme.onPrimaryContainer) {
        if (isDark) {
            listOf(colorScheme.primaryContainer.copy(alpha = 0.5f), Color.Transparent)
        } else {
            listOf(colorScheme.onPrimaryContainer.copy(alpha = 0.2f), Color.Transparent)
        }
    }
    val gradientBrush = remember(gradientColors) { Brush.verticalGradient(colors = gradientColors) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = statusBarTopInset + 12.dp, end = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val searchBarInputFieldColors = SearchBarDefaults.inputFieldColors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary
                )
                LaunchedEffect(textFieldState) {
                    snapshotFlow { textFieldState.text.toString() }.collectLatest { currentText ->
                        if (searchQuery != currentText) {
                            searchQuery = currentText
                            playerViewModel.updateSearchQuery(currentText)
                        }
                    }
                }

                Box(Modifier.weight(1f)) {
                    SearchBar(
                        state = searchBarState,
                        inputField = {
                            SearchBarDefaults.InputField(
                                textFieldState = textFieldState,
                                searchBarState = searchBarState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchInputFocusRequester),
                                onSearch = { query ->
                                    if (AppleMusicLinkParser.parse(query) != null) {
                                        openParsedAppleLink(query)
                                    } else if (query.isNotBlank()) {
                                        playerViewModel.onSearchQuerySubmitted(query)
                                    }
                                    keyboardController?.hide()
                                },
                                placeholder = {
                                    Text(
                                        stringResource(Res.string.search_placeholder),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                leadingIcon = {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.Search,
                                        contentDescription = stringResource(Res.string.cd_search_icon),
                                        tint = MaterialTheme.colorScheme.primary,
                                        size = 24.dp
                                    )
                                },
                                trailingIcon = {
                                    if (textFieldState.text.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                textFieldState.clearText()
                                                searchQuery = ""
                                                playerViewModel.updateSearchQuery("")
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
                                        ) {
                                            SymbolIcon(
                                                symbol = MaterialSymbols.Close,
                                                contentDescription = stringResource(Res.string.cd_clear_search_query),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                colors = searchBarInputFieldColors
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(searchbarCornerRadius)),
                        shape = RoundedCornerShape(searchbarCornerRadius),
                        colors = SearchBarDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            dividerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            inputFieldColors = searchBarInputFieldColors
                        )
                    )
                }

                FilledIconButton(
                    modifier = Modifier.padding(bottom = 2.dp),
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
            }

            if (parsedAppleLink != null) {
                OpenAppleLinkBannerCard(
                    target = parsedAppleLink,
                    isResolving = isResolvingAppleLink,
                    onOpenClick = {
                        keyboardController?.hide()
                        openParsedAppleLink(searchQuery)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }

            val showGenreBrowse by remember(searchQuery) { derivedStateOf { searchQuery.isBlank() } }
            AnimatedContent(
                targetState = showGenreBrowse,
                transitionSpec = {
                    val switchingToGenre = targetState
                    val enter = fadeIn(tween(320, delayMillis = 70)) +
                        slideInVertically(tween(320)) { if (switchingToGenre) -it / 10 else it / 10 }
                    val exit = fadeOut(tween(220)) +
                        slideOutVertically(tween(220)) { if (switchingToGenre) it / 12 else -it / 12 }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "search_mode_transition"
            ) { isGenreMode ->
                if (isGenreMode) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (isGenreSelectionMode) {
                            SelectionActionRow(
                                selectedCount = selectedGenres.size,
                                onSelectAll = { selectedGenres = genres },
                                onDeselect = { selectedGenres = persistentListOf() },
                                onOptionsClick = { showGenreMultiSelectionSheet = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            GenreCategoriesGrid(
                                genres = genres,
                                onGenreClick = { genre -> onOpenGenre(encodePercentEncoded(genre.id)) },
                                playerViewModel = playerViewModel,
                                modifier = Modifier.padding(top = 12.dp),
                                isSelectionMode = isGenreSelectionMode,
                                selectedGenreIds = selectedGenreIds,
                                onGenreLongPress = { genre ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    toggleGenreSelection(genre)
                                },
                                onGenreSelectionToggle = toggleGenreSelection,
                                getSelectionIndex = { genreId ->
                                    val idx = selectedGenres.indexOfFirst { it.id == genreId }
                                    if (idx >= 0) idx + 1 else null
                                }
                            )

                            SelectionCountPill(
                                selectedCount = selectedGenres.size,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .zIndex(2f)
                                    .padding(top = 16.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        val resultSelectionCount = when {
                            isSongSelectionMode -> selectedSongs.size
                            isPlaylistSelectionMode -> selectedPlaylists.size
                            isAlbumSelectionMode -> selectedAlbums.size
                            else -> 0
                        }
                        SearchResultsHeader(
                            showSelectionActions = resultSelectionCount > 0,
                            modifier = Modifier.fillMaxWidth(),
                            filterChips = {
                                val filters = SearchFilterType.entries
                                val filterLabels = filters.map { stringResource(searchFilterLabelRes(it)) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp, horizontal = 8.dp)
                                ) {
                                    ButtonGroup(
                                        overflowIndicator = { menuState ->
                                            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                                        },
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        filters.forEachIndexed { index, filterType ->
                                            val selected = currentFilter == filterType
                                            val labelText = filterLabels[index]
                                            customItem(
                                                buttonGroupContent = {
                                                    val interactionSource = remember { MutableInteractionSource() }
                                                    ToggleButton(
                                                        checked = selected,
                                                        onCheckedChange = { playerViewModel.updateSearchFilter(filterType) },
                                                        interactionSource = interactionSource,
                                                        modifier = Modifier
                                                            .animateWidth(interactionSource)
                                                            .height(40.dp),
                                                        shapes = when (index) {
                                                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                                            filters.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                                        },
                                                        colors = ToggleButtonDefaults.colors(
                                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                                                            checkedContentColor = MaterialTheme.colorScheme.onPrimary
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                        elevation = null
                                                    ) {
                                                        if (selected) {
                                                            SymbolIcon(
                                                                symbol = MaterialSymbols.CheckCircle,
                                                                contentDescription = stringResource(Res.string.presentation_batch_g_cd_selected),
                                                                size = 16.dp,
                                                                filled = true
                                                            )
                                                            Spacer(Modifier.width(6.dp))
                                                        }
                                                        Text(
                                                            text = labelText,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                },
                                                menuContent = { menuState ->
                                                    DropdownMenuItem(
                                                        text = { Text(labelText) },
                                                        leadingIcon = if (selected) {
                                                            {
                                                                SymbolIcon(
                                                                    symbol = MaterialSymbols.CheckCircle,
                                                                    contentDescription = null,
                                                                    filled = true
                                                                )
                                                            }
                                                        } else null,
                                                        onClick = {
                                                            playerViewModel.updateSearchFilter(filterType)
                                                            menuState.dismiss()
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            selectionActions = {
                                SelectionActionRow(
                                    selectedCount = resultSelectionCount,
                                    onSelectAll = {
                                        when {
                                            isSongSelectionMode -> multiSelectionState.selectAll(
                                                searchResults.filterIsInstance<SearchResultItem.SongItem>().map { it.song }
                                            )
                                            isPlaylistSelectionMode -> playlistSelectionState.selectAll(
                                                searchResults.filterIsInstance<SearchResultItem.PlaylistItem>().map { it.playlist }
                                            )
                                            isAlbumSelectionMode -> {
                                                val remaining = MAX_ALBUM_MULTI_SELECTION - selectedAlbums.size
                                                if (remaining > 0) {
                                                    val toAdd = searchResults
                                                        .filterIsInstance<SearchResultItem.AlbumItem>()
                                                        .map { it.album }
                                                        .filterNot { it.id in selectedAlbumIds }
                                                        .take(remaining)
                                                    selectedAlbums = (selectedAlbums + toAdd).toImmutableList()
                                                }
                                            }
                                        }
                                    },
                                    onDeselect = {
                                        multiSelectionState.clearSelection()
                                        playlistSelectionState.clearSelection()
                                        selectedAlbums = persistentListOf()
                                    },
                                    onOptionsClick = {
                                        when {
                                            isSongSelectionMode -> showMultiSelectionSheet = true
                                            isPlaylistSelectionMode -> showPlaylistMultiSelectionSheet = true
                                            isAlbumSelectionMode -> showAlbumMultiSelectionSheet = true
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp, horizontal = 8.dp)
                                )
                            }
                        )

                        val hasAnySearchOutput =
                            searchResults.isNotEmpty() || onlineSearchUiState.hasAnyResults || onlineSearchUiState.isLoading
                        Box(modifier = Modifier.fillMaxSize()) {
                            Crossfade(
                                targetState = !hasAnySearchOutput,
                                animationSpec = tween(durationMillis = 190),
                                label = "search_results_fade"
                            ) { isEmpty ->
                                if (isEmpty) {
                                    EmptySearchResults(searchQuery = searchQuery, colorScheme = colorScheme)
                                } else {
                                    SearchResultsList(
                                        results = searchResults,
                                        onlineSearchUiState = onlineSearchUiState,
                                        searchQuery = searchQuery,
                                        selectedFilter = currentFilter,
                                        playerViewModel = playerViewModel,
                                        onItemSelected = {
                                            if (searchQuery.isNotBlank()) {
                                                playerViewModel.onSearchQuerySubmitted(searchQuery)
                                            }
                                        },
                                        onOpenAlbum = { albumId -> onOpenAlbum(albumId, null) },
                                        onOpenArtist = onOpenArtist,
                                        onOpenPlaylist = onOpenPlaylist,
                                        onOpenOnlineArtist = { artist ->
                                            if (searchQuery.isNotBlank()) playerViewModel.onSearchQuerySubmitted(searchQuery)
                                            onOpenArtist(AppleCatalogRepository.APPLE_ROUTE_PREFIX + artist.artistId)
                                        },
                                        onOpenOnlineAlbum = { album ->
                                            if (searchQuery.isNotBlank()) playerViewModel.onSearchQuerySubmitted(searchQuery)
                                            onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + album.albumId, null)
                                        },
                                        onOpenOnlineSong = { song ->
                                            if (searchQuery.isNotBlank()) playerViewModel.onSearchQuerySubmitted(searchQuery)
                                            scope.launch {
                                                val albumId = playerViewModel.resolveAlbumIdForOnlineSong(song)
                                                if (!albumId.isNullOrBlank()) {
                                                    onOpenAlbum(AppleCatalogRepository.APPLE_ROUTE_PREFIX + albumId, song.trackId)
                                                }
                                            }
                                        },
                                        currentPlayingSongId = stablePlayerState.currentSong?.id,
                                        isPlaying = stablePlayerState.isPlaying,
                                        onSongMoreOptionsClick = { song -> songForOptions = song },
                                        isSongSelectionMode = isSongSelectionMode,
                                        selectedSongIds = selectedSongIds,
                                        getSongSelectionIndex = multiSelectionState::getSelectionIndex,
                                        onSongLongPress = { song ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            multiSelectionState.toggleSelection(song)
                                        },
                                        currentSelectedSongIds = multiSelectionState.selectedSongIds::value,
                                        onSongDragSelectionChange = multiSelectionState::applyDragSelection,
                                        isAlbumSelectionMode = isAlbumSelectionMode,
                                        selectedAlbumIds = selectedAlbumIds,
                                        getAlbumSelectionIndex = { albumId ->
                                            val idx = selectedAlbums.indexOfFirst { it.id == albumId }
                                            if (idx >= 0) idx + 1 else null
                                        },
                                        onAlbumLongPress = { album ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            toggleAlbumSelection(album)
                                        },
                                        onAlbumSelectionToggle = toggleAlbumSelection,
                                        isPlaylistSelectionMode = isPlaylistSelectionMode,
                                        selectedPlaylistIds = selectedPlaylistIds,
                                        getPlaylistSelectionIndex = playlistSelectionState::getSelectionIndex,
                                        onPlaylistLongPress = { playlist ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            playlistSelectionState.toggleSelection(playlist)
                                        },
                                        onPlaylistSelectionToggle = playlistSelectionState::toggleSelection,
                                        bottomPadding = maxOf(bottomBarHeightDp, paddingValuesParent.calculateBottomPadding()) + 32.dp
                                    )
                                }
                            }

                            SelectionCountPill(
                                selectedCount = resultSelectionCount,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .zIndex(2f)
                                    .padding(top = 8.dp)
                            )
                        }
                    }
                }
            }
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

    songForOptions?.let { song ->
        RecentlyPlayedSongOptionsSheet(
            song = song,
            queueSongs = persistentListOf(song),
            queueName = "Search",
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null },
            onNavigateToAlbum = { onOpenAlbum(it.albumId.toString(), null) },
            onNavigateToArtist = onOpenArtist,
            onNavigateToGenre = { it.genre?.let { genre -> onOpenGenre(encodePercentEncoded(genre)) } }
        )
    }

    if (showMultiSelectionSheet && selectedSongs.isNotEmpty()) {
        MultiSelectionBottomSheet(
            selectedSongs = selectedSongs,
            favoriteSongIds = favoriteSongIds,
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
                playlistSheetSongs = selectedSongs
                showPlaylistPickerSheet = true
                showMultiSelectionSheet = false
            },
            onToggleLikeAll = {
                playerViewModel.toggleLikeSelectedSongs(selectedSongs)
            }
        )
    }

    if (showAlbumMultiSelectionSheet && selectedAlbums.isNotEmpty()) {
        AlbumMultiSelectionOptionSheet(
            selectedAlbums = selectedAlbums,
            onDismiss = { showAlbumMultiSelectionSheet = false },
            onPlay = {
                playerViewModel.playSelectedAlbums(selectedAlbums)
                selectedAlbums = persistentListOf()
                showAlbumMultiSelectionSheet = false
            },
            onPlayNext = {
                playerViewModel.addSelectedAlbumsAsNext(selectedAlbums)
                selectedAlbums = persistentListOf()
                showAlbumMultiSelectionSheet = false
            },
            onAddToQueue = {
                playerViewModel.addSelectedAlbumsToQueue(selectedAlbums)
                selectedAlbums = persistentListOf()
                showAlbumMultiSelectionSheet = false
            },
            onAddToPlaylist = {
                val albums = selectedAlbums
                selectedAlbums = persistentListOf()
                showAlbumMultiSelectionSheet = false
                scope.launch {
                    val songs = playerViewModel.getSongsForAlbums(albums)
                    if (songs.isNotEmpty()) {
                        playlistSheetSongs = songs.toImmutableList()
                        showPlaylistPickerSheet = true
                    }
                }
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
            onMergeAll = {
                playlistViewModel.mergeSelectedPlaylists(
                    playlistIds = selectedPlaylistIds.toList(),
                    newPlaylistName = "Merged Mix"
                )
                showPlaylistMultiSelectionSheet = false
                playlistSelectionState.clearSelection()
            }
        )
    }

    if (showDeletePlaylistConfirmation && pendingDeletePlaylistIds.isNotEmpty()) {
        DeletePlaylistsConfirmationDialog(
            count = pendingDeletePlaylistIds.size,
            onConfirm = {
                playlistViewModel.deletePlaylistsInBatch(pendingDeletePlaylistIds)
                playlistSelectionState.clearSelection()
                showDeletePlaylistConfirmation = false
                pendingDeletePlaylistIds = emptyList()
            },
            onDismiss = {
                showDeletePlaylistConfirmation = false
                pendingDeletePlaylistIds = emptyList()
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
                val genresToResolve = selectedGenres
                selectedGenres = persistentListOf()
                showGenreMultiSelectionSheet = false
                scope.launch {
                    val songs = playerViewModel.getSongsForGenres(genresToResolve)
                    if (songs.isNotEmpty()) {
                        playlistSheetSongs = songs.toImmutableList()
                        showPlaylistPickerSheet = true
                    }
                }
            }
        )
    }

    if (showPlaylistPickerSheet && playlistSheetSongs.isNotEmpty()) {
        BatchPlaylistPickerSheet(
            playlists = playlistUiState.playlists.filterNot { it.isSmartPlaylist },
            onDismiss = { showPlaylistPickerSheet = false },
            onConfirm = { targetPlaylistIds ->
                playlistViewModel.addSongsToPlaylists(
                    songIds = playlistSheetSongs.map { it.id },
                    playlistIds = targetPlaylistIds
                )
                showPlaylistPickerSheet = false
                multiSelectionState.clearSelection()
            }
        )
    }
}

@Composable
fun SearchResultSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp)
    )
}

@Composable
fun EmptySearchResults(searchQuery: String, colorScheme: ColorScheme) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SymbolIcon(
            symbol = MaterialSymbols.Search,
            contentDescription = stringResource(Res.string.cd_no_search_results),
            modifier = Modifier
                .size(80.dp)
                .padding(bottom = 16.dp),
            tint = colorScheme.primary.copy(alpha = 0.6f)
        )
        Text(
            text = if (searchQuery.isNotBlank()) {
                stringResource(Res.string.search_no_results_for_query, searchQuery)
            } else {
                stringResource(Res.string.search_nothing_found)
            },
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.search_try_different_or_filters),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SearchResultsList(
    results: ImmutableList<SearchResultItem>,
    onlineSearchUiState: AppleMusicOnlineSearchUiState = AppleMusicOnlineSearchUiState(),
    searchQuery: String,
    selectedFilter: SearchFilterType,
    playerViewModel: SharedPlayerViewModel,
    onItemSelected: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenOnlineArtist: (AppleMusicArtistSummary) -> Unit = {},
    onOpenOnlineAlbum: (AppleMusicAlbumSummary) -> Unit = {},
    onOpenOnlineSong: (AppleMusicTrackMetadata) -> Unit = {},
    currentPlayingSongId: String?,
    isPlaying: Boolean,
    onSongMoreOptionsClick: (Song) -> Unit,
    isSongSelectionMode: Boolean = false,
    selectedSongIds: Set<String> = emptySet(),
    getSongSelectionIndex: (String) -> Int? = { null },
    onSongLongPress: (Song) -> Unit = {},
    currentSelectedSongIds: () -> Set<String> = { emptySet() },
    onSongDragSelectionChange: (select: List<Song>, deselect: List<Song>) -> Unit = { _, _ -> },
    isAlbumSelectionMode: Boolean = false,
    selectedAlbumIds: Set<Long> = emptySet(),
    getAlbumSelectionIndex: (Long) -> Int? = { null },
    onAlbumLongPress: (Album) -> Unit = {},
    onAlbumSelectionToggle: (Album) -> Unit = {},
    isPlaylistSelectionMode: Boolean = false,
    selectedPlaylistIds: Set<String> = emptySet(),
    getPlaylistSelectionIndex: (String) -> Int? = { null },
    onPlaylistLongPress: (Playlist) -> Unit = {},
    onPlaylistSelectionToggle: (Playlist) -> Unit = {},
    bottomPadding: Dp = 96.dp
) {
    val playerStableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    if (results.isEmpty() && !onlineSearchUiState.hasAnyResults && !onlineSearchUiState.isLoading) {
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(Res.string.search_no_results_found), style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    val groupedResults = remember(results) {
        results.groupBy { item ->
            when (item) {
                is SearchResultItem.SongItem -> SearchFilterType.SONGS
                is SearchResultItem.AlbumItem -> SearchFilterType.ALBUMS
                is SearchResultItem.ArtistItem -> SearchFilterType.ARTISTS
                is SearchResultItem.PlaylistItem -> SearchFilterType.PLAYLISTS
            }
        }
    }
    val sectionTypes = remember(groupedResults) { groupedResults.keys }
    val listState = rememberSaveable(selectedFilter, sectionTypes, saver = LazyListState.Saver) {
        LazyListState()
    }
    val songResultsQueue = remember(groupedResults) {
        buildList {
            groupedResults[SearchFilterType.SONGS]?.forEach { item ->
                (item as? SearchResultItem.SongItem)?.song?.let(::add)
            }
        }
    }
    val searchQueueName = remember(searchQuery) {
        searchQuery.trim().takeIf { it.isNotEmpty() }?.let { "Search: $it" } ?: "Search Results"
    }
    val scope = rememberCoroutineScope()
    val dragToSelectState = rememberDragToSelectState<Song>()
    val resultItemKeys = remember(groupedResults) {
        buildList<SearchResultItem?> {
            listOf(
                SearchFilterType.SONGS,
                SearchFilterType.ALBUMS,
                SearchFilterType.ARTISTS,
                SearchFilterType.PLAYLISTS
            ).forEach { filterType ->
                val itemsForType = groupedResults[filterType]
                if (!itemsForType.isNullOrEmpty()) {
                    add(null) // header
                    addAll(itemsForType)
                }
            }
        }
    }

    ViewportListEnrichmentEffect(listState = listState) { range ->
        val visibleSongs = collectWindowItems(range, resultItemKeys.size) { index ->
            (resultItemKeys.getOrNull(index) as? SearchResultItem.SongItem)?.song
        }
        playerViewModel.enrichSongsOnDemand(visibleSongs)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .dragToSelect(
                state = dragToSelectState,
                listState = listState,
                itemAt = { index -> (resultItemKeys.getOrNull(index) as? SearchResultItem.SongItem)?.song },
                itemKey = Song::id,
                selectedKeys = currentSelectedSongIds,
                onSelectionChange = onSongDragSelectionChange
            ),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val sectionsOrder = listOf(
            SearchFilterType.SONGS to Res.string.library_tab_songs,
            SearchFilterType.ALBUMS to Res.string.library_tab_albums,
            SearchFilterType.ARTISTS to Res.string.library_tab_artists,
            SearchFilterType.PLAYLISTS to Res.string.library_tab_playlists
        )
        sectionsOrder.forEach { (filterType, headerRes) ->
            val itemsForType = groupedResults[filterType]
            if (!itemsForType.isNullOrEmpty()) {
                item(key = "header_${filterType.name}") {
                    SearchResultSectionHeader(title = stringResource(headerRes))
                }
                items(
                    items = itemsForType,
                    key = { item ->
                        when (item) {
                            is SearchResultItem.SongItem -> "song_${item.song.id}"
                            is SearchResultItem.AlbumItem -> "album_${item.album.id}"
                            is SearchResultItem.ArtistItem -> "artist_${item.artist.id}"
                            is SearchResultItem.PlaylistItem -> "playlist_${item.playlist.id}"
                        }
                    }
                ) { item ->
                    when (item) {
                        is SearchResultItem.SongItem -> {
                            val song = item.song
                            EnhancedSongListItem(
                                song = song,
                                isPlaying = isPlaying,
                                isCurrentSong = currentPlayingSongId == song.id,
                                isSelected = song.id in selectedSongIds,
                                isSelectionMode = isSongSelectionMode,
                                selectionIndex = getSongSelectionIndex(song.id),
                                onMoreOptionsClick = onSongMoreOptionsClick,
                                onLongPress = {
                                    onSongLongPress(song)
                                    dragToSelectState.onItemLongPressed(song)
                                },
                                onClick = {
                                    val queue = if (songResultsQueue.any { it.id == song.id }) songResultsQueue else listOf(song)
                                    playerViewModel.showAndPlaySong(song, queue = queue, sourceName = searchQueueName)
                                    onItemSelected()
                                }
                            )
                        }
                        is SearchResultItem.AlbumItem -> {
                            SearchResultAlbumItem(
                                album = item.album,
                                onPlayClick = {
                                    playerViewModel.playAlbum(item.album)
                                    onItemSelected()
                                },
                                onOpenClick = {
                                    onOpenAlbum(item.album.id.toString())
                                    onItemSelected()
                                },
                                isSelected = item.album.id in selectedAlbumIds,
                                selectionIndex = getAlbumSelectionIndex(item.album.id),
                                isSelectionMode = isAlbumSelectionMode,
                                onLongPress = { onAlbumLongPress(item.album) },
                                onSelectionToggle = { onAlbumSelectionToggle(item.album) }
                            )
                        }
                        is SearchResultItem.ArtistItem -> {
                            SearchResultArtistItem(
                                artist = item.artist,
                                onPlayClick = {
                                    playerViewModel.playArtist(item.artist)
                                    onItemSelected()
                                },
                                onOpenClick = {
                                    onOpenArtist(item.artist.id.toString())
                                    onItemSelected()
                                }
                            )
                        }
                        is SearchResultItem.PlaylistItem -> {
                            val playlistSongs by remember(item.playlist.songIds, playerViewModel) {
                                playerViewModel.observeSongs(item.playlist.songIds).map { it.toImmutableList() }
                            }.collectAsStateWithLifecycle(initialValue = persistentListOf())
                            SearchResultPlaylistItem(
                                playlist = item.playlist,
                                playlistSongs = playlistSongs,
                                onPlayClick = {
                                    scope.launch {
                                        val songs = playerViewModel.getSongs(item.playlist.songIds)
                                        if (songs.isNotEmpty()) {
                                            playerViewModel.playSongs(songs, sourceName = item.playlist.name)
                                            if (playerStableState.isShuffleEnabled) playerViewModel.toggleShuffle()
                                        }
                                        onItemSelected()
                                    }
                                },
                                onOpenClick = {
                                    onOpenPlaylist(item.playlist.id)
                                    onItemSelected()
                                },
                                isSelected = item.playlist.id in selectedPlaylistIds,
                                selectionIndex = getPlaylistSelectionIndex(item.playlist.id),
                                isSelectionMode = isPlaylistSelectionMode,
                                onLongPress = { onPlaylistLongPress(item.playlist) },
                                onSelectionToggle = { onPlaylistSelectionToggle(item.playlist) }
                            )
                        }
                    }
                }
            }
        }

        if (onlineSearchUiState.isLoading || onlineSearchUiState.hasAnyResults) {
            item(key = "apple_catalog_divider_header") {
                Spacer(modifier = Modifier.height(if (results.isNotEmpty()) 16.dp else 4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Apple Music Catalog",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Preview only",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (onlineSearchUiState.isLoading) {
                        Spacer(modifier = Modifier.weight(1f))
                        ContainedLoadingIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }

            if (onlineSearchUiState.artists.isNotEmpty()) {
                item(key = "apple_online_artists_header") {
                    SearchResultSectionHeader(title = stringResource(Res.string.library_tab_artists))
                }
                items(
                    count = onlineSearchUiState.artists.size,
                    key = { index -> "apple_artist_${onlineSearchUiState.artists[index].artistId}" }
                ) { index ->
                    val artist = onlineSearchUiState.artists[index]
                    AppleOnlineSearchResultCard(
                        title = artist.name,
                        subtitle = artist.genres.take(2).joinToString(" · ").ifBlank { "Artist" },
                        imageUrl = artist.artworkUrl(400),
                        badgeLabel = "Not in library",
                        isArtistAvatar = true,
                        onClick = { onOpenOnlineArtist(artist) }
                    )
                }
            }

            if (onlineSearchUiState.albums.isNotEmpty()) {
                item(key = "apple_online_albums_header") {
                    SearchResultSectionHeader(title = stringResource(Res.string.library_tab_albums))
                }
                items(
                    count = onlineSearchUiState.albums.size,
                    key = { index -> "apple_album_${onlineSearchUiState.albums[index].albumId}" }
                ) { index ->
                    val album = onlineSearchUiState.albums[index]
                    val year = album.releaseDate?.take(4)?.takeIf { it.isNotBlank() }
                    AppleOnlineSearchResultCard(
                        title = album.title,
                        subtitle = listOfNotNull(album.artistName.takeIf { it.isNotBlank() }, year).joinToString(" · "),
                        imageUrl = album.artworkUrl(400),
                        badgeLabel = "Not in library",
                        isArtistAvatar = false,
                        onClick = { onOpenOnlineAlbum(album) }
                    )
                }
            }

            if (onlineSearchUiState.songs.isNotEmpty()) {
                item(key = "apple_online_songs_header") {
                    SearchResultSectionHeader(title = stringResource(Res.string.library_tab_songs))
                }
                items(
                    count = onlineSearchUiState.songs.size,
                    key = { index -> "apple_song_${onlineSearchUiState.songs[index].trackId}" }
                ) { index ->
                    val song = onlineSearchUiState.songs[index]
                    AppleOnlineSearchResultCard(
                        title = song.title,
                        subtitle = listOfNotNull(song.artistName.takeIf { it.isNotBlank() }, song.albumName?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        imageUrl = song.artworkUrl(400),
                        badgeLabel = "Apple Music",
                        isArtistAvatar = false,
                        onClick = { onOpenOnlineSong(song) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleOnlineSearchResultCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    badgeLabel: String,
    isArtistAvatar: Boolean,
    onClick: () -> Unit
) {
    val itemShape = remember { AbsoluteSmoothCornerShape(cornerRadius = 24.dp, smoothnessAsPercent = 60) }
    Card(
        onClick = onClick,
        shape = itemShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SmartImage(
                model = imageUrl,
                contentDescription = title,
                shape = if (isArtistAvatar) ShapeCache.expressiveAvatar else ShapeCache.smooth14,
                placeholderSymbol = if (isArtistAvatar) MaterialSymbols.Person else MaterialSymbols.Album,
                targetSize = SmartImageListTargetSize,
                modifier = Modifier.size(52.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(badgeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            SymbolIcon(
                symbol = MaterialSymbols.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 20.dp
            )
        }
    }
}

@Composable
fun SearchResultAlbumItem(
    album: Album,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {}
) {
    val itemShape = remember { AbsoluteSmoothCornerShape(cornerRadius = 26.dp, smoothnessAsPercent = 60) }
    val selectionScale by animateSelectionScale(isSelected)
    val selectionBorderWidth by animateSelectionBorderWidth(isSelected)

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .searchResultSelection(
                shape = itemShape,
                scale = selectionScale,
                borderWidth = selectionBorderWidth,
                borderColor = MaterialTheme.colorScheme.primary,
                isSelected = isSelected,
                isSelectionMode = isSelectionMode,
                onClick = onOpenClick,
                onLongPress = onLongPress,
                onSelectionToggle = onSelectionToggle
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmartImage(
                    model = album.albumArtUriString,
                    contentDescription = stringResource(Res.string.cd_album_art_of, album.title),
                    targetSize = SmartImageListTargetSize,
                    shape = itemShape,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.albumTitleMarquee(),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.PlayArrow,
                        contentDescription = stringResource(Res.string.cd_play_album),
                        size = 24.dp
                    )
                }
            }
            if (isSelectionMode && isSelected) {
                SearchSelectionBadge(selectionIndex = selectionIndex, modifier = Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

@Composable
fun SearchResultArtistItem(
    artist: Artist,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit
) {
    val itemShape = remember { AbsoluteSmoothCornerShape(cornerRadius = 26.dp, smoothnessAsPercent = 60) }

    Card(
        onClick = onOpenClick,
        shape = itemShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!artist.effectiveImageUrl.isNullOrBlank()) {
                SmartImage(
                    model = artist.effectiveImageUrl,
                    contentDescription = stringResource(Res.string.cd_artist_format, artist.name),
                    targetSize = SmartImageListTargetSize,
                    shape = ShapeCache.expressiveAvatar,
                    modifier = Modifier.size(56.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.tertiaryContainer, ShapeCache.expressiveAvatar),
                    contentAlignment = Alignment.Center
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Artist,
                        contentDescription = stringResource(Res.string.cd_artist_icon),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        size = 28.dp
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatSongCount(artist.songCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledIconButton(
                onClick = onPlayClick,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f),
                    contentColor = MaterialTheme.colorScheme.onTertiary
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.PlayArrow,
                    contentDescription = stringResource(Res.string.cd_play_artist),
                    size = 24.dp
                )
            }
        }
    }
}

@Composable
fun SearchResultPlaylistItem(
    playlist: Playlist,
    playlistSongs: ImmutableList<Song>,
    onOpenClick: () -> Unit,
    onPlayClick: () -> Unit,
    isSelected: Boolean = false,
    selectionIndex: Int? = null,
    isSelectionMode: Boolean = false,
    onLongPress: () -> Unit = {},
    onSelectionToggle: () -> Unit = {}
) {
    val itemShape = remember { AbsoluteSmoothCornerShape(cornerRadius = 26.dp, smoothnessAsPercent = 60) }
    val selectionScale by animateSelectionScale(isSelected)
    val selectionBorderWidth by animateSelectionBorderWidth(isSelected)

    Card(
        shape = itemShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .searchResultSelection(
                shape = itemShape,
                scale = selectionScale,
                borderWidth = selectionBorderWidth,
                borderColor = MaterialTheme.colorScheme.primary,
                isSelected = isSelected,
                isSelectionMode = isSelectionMode,
                onClick = onOpenClick,
                onLongPress = onLongPress,
                onSelectionToggle = onSelectionToggle
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistCover(
                    playlist = playlist,
                    playlistSongs = playlistSongs,
                    size = 56.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatSongCount(playlist.songIds.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledIconButton(
                    onClick = onPlayClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.PlayArrow,
                        contentDescription = stringResource(Res.string.cd_play_playlist),
                        size = 24.dp
                    )
                }
            }
            if (isSelectionMode && isSelected) {
                SearchSelectionBadge(selectionIndex = selectionIndex, modifier = Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

@Composable
private fun animateSelectionScale(isSelected: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (isSelected) 0.98f else 1f,
    animationSpec = tween(durationMillis = 200),
    label = "searchSelectionScale"
)

@Composable
private fun animateSelectionBorderWidth(isSelected: Boolean): State<Dp> = animateDpAsState(
    targetValue = if (isSelected) 2.dp else 0.dp,
    animationSpec = tween(durationMillis = 200),
    label = "searchSelectionBorder"
)

private fun Modifier.searchResultSelection(
    shape: Shape,
    scale: Float,
    borderWidth: Dp,
    borderColor: Color,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onSelectionToggle: () -> Unit
): Modifier = this
    .scale(scale)
    .then(if (isSelected) Modifier.border(borderWidth, borderColor, shape) else Modifier)
    .clip(shape)
    .combinedClickable(
        onClick = if (isSelectionMode) onSelectionToggle else onClick,
        onLongClick = onLongPress
    )

@Composable
private fun SearchSelectionBadge(
    selectionIndex: Int?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(8.dp)
            .size(24.dp)
            .background(color = MaterialTheme.colorScheme.primary, shape = CircleShape),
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

@Composable
internal fun SearchResultsHeader(
    showSelectionActions: Boolean,
    filterChips: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    selectionActions: @Composable () -> Unit
) {
    Layout(
        contents = listOf(filterChips, selectionActions),
        modifier = modifier
    ) { (chipMeasurables, actionMeasurables), constraints ->
        val childConstraints = constraints.copy(minHeight = 0)
        val chips = chipMeasurables.map { it.measure(childConstraints) }
        val actions = actionMeasurables.map { it.measure(childConstraints) }
        val all = chips + actions
        val width = (all.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (all.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            val shown = if (showSelectionActions) actions else chips
            shown.forEach { it.placeRelative(x = 0, y = (height - it.height) / 2) }
        }
    }
}

private fun searchFilterLabelRes(filterType: SearchFilterType): StringResource = when (filterType) {
    SearchFilterType.ALL -> Res.string.search_filter_all
    SearchFilterType.SONGS -> Res.string.library_tab_songs
    SearchFilterType.ALBUMS -> Res.string.library_tab_albums
    SearchFilterType.ARTISTS -> Res.string.library_tab_artists
    SearchFilterType.PLAYLISTS -> Res.string.library_tab_playlists
    SearchFilterType.LYRICS -> Res.string.lyrics
}

@Composable
private fun OpenAppleLinkBannerCard(
    target: AppleMusicLinkTarget,
    isResolving: Boolean,
    onOpenClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val desc = when (target) {
        is AppleMusicLinkTarget.Song -> if (target.isClassical) "Classical Track" else "Apple Music Song"
        is AppleMusicLinkTarget.Album -> if (target.isClassical) "Classical Album" else "Apple Music Album"
        is AppleMusicLinkTarget.Artist -> if (target.isClassical) "Classical Artist / Composer" else "Apple Music Artist"
        is AppleMusicLinkTarget.Playlist -> if (target.isClassical) "Classical Playlist" else "Apple Music Playlist"
        is AppleMusicLinkTarget.Curator -> "Apple Music Curator / Editorial"
        is AppleMusicLinkTarget.Station -> "Apple Music Radio Station"
        is AppleMusicLinkTarget.Charts -> if (target.isClassical) "Apple Music Classical" else "Apple Music Charts & Genres"
        is AppleMusicLinkTarget.Search -> "Search \"${target.query}\""
        is AppleMusicLinkTarget.Unsupported -> target.reason
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(ShapeCache.expressiveHero).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                if (isResolving) {
                    LoadingIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                } else {
                    SymbolIcon(
                        symbol = MaterialSymbols.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        size = 20.dp
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Apple Music Link Detected",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onOpenClick,
                enabled = !isResolving,
                shapes = ButtonDefaults.shapes()
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowBack,
                    contentDescription = null,
                    size = 16.dp,
                    modifier = Modifier.graphicsLayer { scaleX = -1f }
                )
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(if (isResolving) "Opening…" else "Open")
            }
        }
    }
}
