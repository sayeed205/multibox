@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import coil3.size.Size
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistAlbumSection
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistDetailUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.collapseKey
import com.hitarashi.multibox.shared.presentation.viewmodel.isAlbumSectionExpanded
import com.hitarashi.multibox.shared.presentation.viewmodel.isAnyAlbumSectionExpanded
import com.hitarashi.multibox.shared.ui.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.shared.ui.components.DetailHeroFloatingLayer
import com.hitarashi.multibox.shared.ui.components.DetailHeroMenuAction
import com.hitarashi.multibox.shared.ui.components.DetailHeroPinnedActionsHeight
import com.hitarashi.multibox.shared.ui.components.DetailSongSelectionControls
import com.hitarashi.multibox.shared.ui.components.DetailSongSelectionControlsHeight
import com.hitarashi.multibox.shared.ui.components.DetailSongsSummary
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.ExpressiveDropdownMenu
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.HeroPlayState
import com.hitarashi.multibox.shared.ui.components.MediaDetailHero
import com.hitarashi.multibox.shared.ui.components.OfflineModeFilterBanner
import com.hitarashi.multibox.shared.ui.components.PlaylistBottomSheet
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.SmartImageCompactListTargetSize
import com.hitarashi.multibox.shared.ui.components.albumTitleMarquee
import com.hitarashi.multibox.shared.ui.components.rememberDetailHeroDock
import com.hitarashi.multibox.shared.ui.components.rememberOpenFilePickerLauncher
import com.hitarashi.multibox.shared.ui.components.rememberSongCollectionMenuActions
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.selection.DetailSongSelection
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.shapes.SegmentedItemShapeDefaults
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import com.hitarashi.multibox.shared.ui.theme.withInterfaceFont
import com.hitarashi.multibox.shared.ui.util.formatDuration
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.artist_page_collapse_all_albums
import multibox.shared.generated.resources.artist_page_expand_all_albums
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cd_shuffle_play_album
import multibox.shared.generated.resources.detail_hero_album_count_many
import multibox.shared.generated.resources.detail_hero_album_count_one
import multibox.shared.generated.resources.library_retry
import multibox.shared.generated.resources.presentation_batch_d_cd_collapse_title
import multibox.shared.generated.resources.presentation_batch_d_cd_expand_title
import multibox.shared.generated.resources.presentation_batch_d_cd_open_album_title
import multibox.shared.generated.resources.presentation_batch_d_cd_play_title
import multibox.shared.generated.resources.presentation_batch_d_edit_artist_image_cd
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val UseSharedArtistTopBarProbe = true
private val ArtistHeroHeaderOverlap = 120.dp

@Composable
fun ArtistDetailScreen(
    artistId: String,
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String, String?) -> Unit = { _, _ -> },
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
    viewModel: ArtistDetailViewModel = koinViewModel(key = artistId) { parametersOf(artistId) },
    playlistViewModel: PlaylistViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val albumExpansionOverrides = viewModel.albumExpansionOverrides.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val selection = remember(artistId) { DetailSongSelection<String>() }
    val isSelectionMode = selection.isActive
    val haptic = LocalHapticFeedback.current
    val onBackResolved: () -> Unit = {
        if (selection.isActive) selection.clear() else onBack()
    }
    PlatformBackHandler(enabled = isSelectionMode) {
        selection.clear()
    }

    var isTransitionFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        isTransitionFinished = true
    }

    val lazyListState = rememberLazyListState()
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = MiniPlayerHeight + systemNavBarInset + 8.dp
    val selectionBottomPadding = if (stablePlayerState.currentSong != null) {
        listBottomPadding
    } else {
        systemNavBarInset + 8.dp
    }
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var showArtistPlaylistSheet by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val coroutineScope = rememberCoroutineScope()
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val baseColorScheme = MaterialTheme.colorScheme

    val artistColorSchemePair by viewModel.artistColorScheme.collectAsStateWithLifecycle()
    val artistColorScheme = remember(artistColorSchemePair, isDarkTheme, baseColorScheme) {
        artistColorSchemePair?.let { pair -> if (isDarkTheme) pair.dark else pair.light }
            ?: baseColorScheme
    }

    val imagePickerLauncher = rememberOpenFilePickerLauncher(
        mimeTypes = listOf("image/*")
    ) { uri ->
        if (!uri.isNullOrBlank()) {
            viewModel.setCustomImage(uri)
        }
    }

    LaunchedEffect(Unit) {
        playerViewModel.collapsePlayerSheet()
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 300.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val headerImageRequestSize = remember(containerWidthPx, maxTopBarHeightPx) {
        Size(
            width = containerWidthPx.coerceAtLeast(1),
            height = maxTopBarHeightPx.roundToInt().coerceAtLeast(1)
        )
    }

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

    var lastScrollTowardsTop by remember { mutableStateOf(true) }
    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (delta != 0f) lastScrollTowardsTop = !isScrollingDown

                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch {
                        topBarHeight.snapTo(newHeight)
                    }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return super.onPostFling(consumed, available)
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val shouldExpand = lastScrollTowardsTop ||
                topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2

            val targetValue = if (shouldExpand && canExpand) {
                maxTopBarHeightPx
            } else {
                minTopBarHeightPx
            }

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = artistColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.nestedScroll(nestedScrollConnection)) {
                when {
                    uiState.isLoading && uiState.artist == null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator()
                        }
                    }
                    uiState.error != null && uiState.artist == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = uiState.error!!,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                FilledTonalButton(onClick = { viewModel.retry() }) {
                                    Text(stringResource(Res.string.library_retry))
                                }
                            }
                        }
                    }
                    uiState.artist != null -> {
                        val artist = uiState.artist!!
                        val offlineModeEnabled by playerViewModel.offlineModeEnabled.collectAsStateWithLifecycle()
                        val allSongs = uiState.songs
                        val songs = remember(allSongs, offlineModeEnabled) {
                            if (offlineModeEnabled) allSongs.filter { it.isPlayableOffline } else allSongs
                        }
                        val hiddenOfflineCount = (allSongs.size - songs.size).coerceAtLeast(0)
                        val artistDurationMs = remember(songs) { songs.sumOf { it.duration } }
                        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

                        val rawAlbumSections = uiState.albumSections
                        val albumSections = remember(rawAlbumSections, offlineModeEnabled) {
                            if (!offlineModeEnabled) {
                                rawAlbumSections
                            } else {
                                rawAlbumSections.mapNotNull { section ->
                                    val offlineSectionSongs = section.songs.filter { it.isPlayableOffline }
                                    if (offlineSectionSongs.isEmpty()) null else section.copy(songs = offlineSectionSongs)
                                }
                            }
                        }
                        val heroOverlapPx = with(density) { ArtistHeroHeaderOverlap.toPx() }
                        val listTopPadding = minTopBarHeight + 8.dp
                        val listTopPaddingPx = with(density) { listTopPadding.toPx() }
                        val listOffsetPx: () -> Int = {
                            (topBarHeight.value - minTopBarHeightPx - heroOverlapPx * (1f - collapseFraction))
                                .roundToInt()
                                .coerceAtLeast(0)
                        }
                        val heroDock = rememberDetailHeroDock(
                            heroTopPx = {
                                if (lazyListState.firstVisibleItemIndex == 0) {
                                    listOffsetPx() + listTopPaddingPx - lazyListState.firstVisibleItemScrollOffset
                                } else {
                                    null
                                }
                            },
                            dockStartHeroTopPx = listTopPaddingPx,
                            heroStartPadding = 16.dp,
                            collapsedBarBottom = minTopBarHeight,
                            hasBarSubtitle = true,
                            collapsedTitleEndPadding = 88.dp
                        )
                        val hasDownloadableArtistTracks = remember(songs) {
                            songs.any { it.isTelegramTrack && !it.isOfflineDownloaded }
                        }
                        val artistMenuActions = rememberSongCollectionMenuActions(
                            onAddToPlaylist = { showArtistPlaylistSheet = true },
                            onPlayNext = { if (songs.isNotEmpty()) playerViewModel.addSelectedAsNext(songs) },
                            onAddToQueue = { if (songs.isNotEmpty()) playerViewModel.addSelectedToQueue(songs) },
                            downloadActionLabel = if (hasDownloadableArtistTracks) "Download artist" else null,
                            onDownloadAll = if (hasDownloadableArtistTracks) {
                                { playerViewModel.downloadSongsForOffline(songs) }
                            } else {
                                null
                            }
                        )
                        val songIdsInScope = remember(songs) { songs.mapTo(HashSet()) { it.id } }
                        val currentSongId = stablePlayerState.currentSong?.id
                        val heroPlayState = when {
                            currentSongId == null || currentSongId !in songIdsInScope -> HeroPlayState.Idle
                            stablePlayerState.isPlaying -> HeroPlayState.Playing
                            else -> HeroPlayState.Paused
                        }
                        val onHeroShuffle: () -> Unit = {
                            if (songs.isNotEmpty()) {
                                playerViewModel.playSongsShuffled(songs, artist.name, startAtZero = true)
                            }
                        }
                        val onHeroPlay: () -> Unit = {
                            if (heroPlayState == HeroPlayState.Idle) {
                                songs.firstOrNull()?.let { first ->
                                    playerViewModel.showAndPlaySong(first, songs, artist.name)
                                }
                            } else {
                                playerViewModel.playPause()
                            }
                        }
                        val barScrimFadePx = with(density) { 24.dp.toPx() }
                        val barContainerAlpha by remember(barScrimFadePx) {
                            derivedStateOf {
                                if (lazyListState.firstVisibleItemIndex > 0) 1f
                                else (lazyListState.firstVisibleItemScrollOffset / barScrimFadePx).coerceIn(0f, 1f)
                            }
                        }
                        val visibleSections = remember(albumSections) { albumSections.filter { it.songs.isNotEmpty() } }
                        val visibleSectionKeys = remember(visibleSections) { visibleSections.map { it.collapseKey() } }
                        val albumCount = visibleSections.size
                        val appleDetail = uiState.appleArtistDetail
                        val albumCountLabel = if (albumCount == 1) {
                            stringResource(Res.string.detail_hero_album_count_one)
                        } else {
                            stringResource(Res.string.detail_hero_album_count_many, albumCount)
                        }
                        val heroMetaLine = remember(appleDetail, albumCount, albumCountLabel) {
                            val genreText = appleDetail?.artist?.genres
                                ?.filterNot { it.equals("Music", ignoreCase = true) }
                                ?.take(2)
                                ?.joinToString(" · ")
                                ?.takeIf { it.isNotBlank() }
                            listOfNotNull(
                                genreText,
                                albumCountLabel.takeIf { albumCount > 0 } ?: if (appleDetail != null) "Apple Music Preview" else null
                            ).joinToString(" · ").ifBlank { null }
                        }
                        val albumsCollapsedByDefault = uiState.albumsCollapsedByDefault
                        val isSectionExpanded: (String) -> Boolean = remember(
                            albumExpansionOverrides, albumsCollapsedByDefault, albumCount
                        ) {
                            { sectionKey ->
                                isAlbumSectionExpanded(
                                    key = sectionKey,
                                    overrides = albumExpansionOverrides.value,
                                    collapsedByDefault = albumsCollapsedByDefault,
                                    sectionCount = albumCount
                                )
                            }
                        }
                        val displayedSongs = remember(isTransitionFinished) {
                            { section: ArtistAlbumSection ->
                                if (isTransitionFinished) section.songs else section.songs.take(5)
                            }
                        }
                        val visibleSongs = remember(visibleSections, visibleSectionKeys, isSectionExpanded, displayedSongs) {
                            derivedStateOf {
                                buildMap {
                                    visibleSections.forEachIndexed { index, section ->
                                        if (isSectionExpanded(visibleSectionKeys[index])) {
                                            displayedSongs(section).forEach { song -> put(song.id, song) }
                                        }
                                    }
                                }
                            }
                        }
                        val anySectionExpanded = remember(
                            albumExpansionOverrides,
                            visibleSectionKeys,
                            albumsCollapsedByDefault
                        ) {
                            derivedStateOf {
                                isAnyAlbumSectionExpanded(
                                    sectionKeys = visibleSectionKeys,
                                    overrides = albumExpansionOverrides.value,
                                    collapsedByDefault = albumsCollapsedByDefault
                                )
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
                        val scrollbarInset by animateDpAsState(
                            targetValue = if (showScrollBar) 8.dp else 0.dp,
                            label = "artistScrollbarInset"
                        )

                        if (UseSharedArtistTopBarProbe) {
                            ArtistHeaderBackdrop(
                                artistName = artist.name,
                                effectiveImageUrl = uiState.effectiveImageUrl,
                                collapseFraction = collapseFraction,
                                headerHeight = currentTopBarHeightDp,
                                headerImageRequestSize = headerImageRequestSize
                            )
                        }

                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, listOffsetPx()) },
                            contentPadding = PaddingValues(
                                top = listTopPadding,
                                start = 16.dp,
                                end = 16.dp,
                                bottom = listBottomPadding +
                                    if (isSelectionMode) DetailSongSelectionControlsHeight else 0.dp
                            )
                        ) {
                            item(key = "artist_hero", contentType = "artist_hero") {
                                MediaDetailHero(
                                    title = artist.name,
                                    metaLine = heroMetaLine,
                                    onShuffle = onHeroShuffle,
                                    onPlay = onHeroPlay,
                                    playState = heroPlayState,
                                    menuActions = artistMenuActions,
                                    enabled = songs.isNotEmpty(),
                                    modifier = Modifier.padding(bottom = 8.dp),
                                    dock = heroDock
                                )
                            }
                            if (uiState.isPreviewOnly || songs.any { it.isTelegramTrack }) {
                                item(key = "artist_offline_or_preview", contentType = "artist_offline") {
                                    ArtistOfflineAndPreviewCard(
                                        uiState = uiState,
                                        onDownloadAll = { viewModel.downloadAllOwned() },
                                        onRemoveAll = { viewModel.removeAllArtistDownloads() },
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                            val artistBioText = appleDetail?.artist?.bio?.takeIf { it.isNotBlank() }
                                ?: appleDetail?.artist?.editorialNotesStandard?.takeIf { it.isNotBlank() }
                                ?: appleDetail?.artist?.editorialNotesShort?.takeIf { it.isNotBlank() }
                            if (!artistBioText.isNullOrBlank()) {
                                item(key = "artist_bio", contentType = "artist_bio") {
                                    ArtistBioCard(
                                        artistName = artist.name,
                                        text = artistBioText,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                            val latestRelease = appleDetail?.latestRelease
                            if (latestRelease != null) {
                                item(key = "artist_latest_release", contentType = "artist_latest_release") {
                                    ArtistLatestReleaseCard(
                                        album = latestRelease,
                                        isOwned = latestRelease.albumId in uiState.ownedAlbumIds,
                                        onClick = {
                                            onOpenAlbum(
                                                "${AppleCatalogRepository.APPLE_ROUTE_PREFIX}${latestRelease.albumId}",
                                                null
                                            )
                                        },
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    )
                                }
                            }
                            val topSongs = appleDetail?.topSongs.orEmpty().take(5)
                            if (topSongs.isNotEmpty()) {
                                item(key = "artist_top_songs", contentType = "artist_top_songs") {
                                    ArtistAppleTopSongsSection(
                                        topSongs = topSongs,
                                        ownedSongsById = allSongs.associateBy { it.id.toLongOrNull() },
                                        ownedTrackToSongId = uiState.ownedTrackToSongId,
                                        onPlayOwnedSong = { song ->
                                            playerViewModel.showAndPlaySong(song, songs.ifEmpty { listOf(song) })
                                        },
                                        onOpenUnownedAlbum = { track ->
                                            val targetAlbumId = track.albumCatalogId
                                            if (!targetAlbumId.isNullOrBlank()) {
                                                onOpenAlbum(
                                                    "${AppleCatalogRepository.APPLE_ROUTE_PREFIX}$targetAlbumId",
                                                    track.trackId
                                                )
                                            } else {
                                                playerViewModel.sendToast("Album details unavailable on Apple Music")
                                            }
                                        },
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    )
                                }
                            }
                            if (visibleSections.isNotEmpty()) {
                                item(key = "artist_library_header", contentType = "section_header") {
                                    Text(
                                        text = "In Your Library",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
                                    )
                                }
                            }
                            if (offlineModeEnabled && hiddenOfflineCount > 0) {
                                item(key = "offline_mode_filter_banner") {
                                    OfflineModeFilterBanner(
                                        hiddenCount = hiddenOfflineCount,
                                        visibleCount = songs.size,
                                        onDisableOfflineMode = { playerViewModel.setOfflineModeEnabled(false) },
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                            }
                            if (songs.isNotEmpty()) {
                                item(key = "artist_songs_summary", contentType = "detail_songs_summary") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, bottom = 12.dp)
                                            .padding(end = scrollbarInset),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        DetailSongsSummary(
                                            songCount = songs.size,
                                            durationMs = artistDurationMs,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (albumCount > 1) {
                                            val anyExpanded = anySectionExpanded.value
                                            ArtistAlbumsExpandAllButton(
                                                anyExpanded = anyExpanded,
                                                onClick = { viewModel.setAllAlbumSectionsExpanded(!anyExpanded) }
                                            )
                                        }
                                    }
                                }
                            }
                            visibleSections.forEachIndexed { index, section ->
                                val sectionKey = visibleSectionKeys[index]
                                val isFirstSection = index == 0
                                val isLastSection = index == visibleSections.lastIndex
                                val isExpanded = isSectionExpanded(sectionKey)
                                val sectionSongs = displayedSongs(section)

                                item(
                                    key = "${sectionKey}_header",
                                    contentType = "artist_section_header"
                                ) {
                                    CollapsibleAlbumSectionHeader(
                                        modifier = Modifier.padding(end = scrollbarInset),
                                        section = section,
                                        isExpanded = isExpanded,
                                        isFirstSection = isFirstSection,
                                        isLastSection = isLastSection,
                                        onToggleExpanded = {
                                            viewModel.setAlbumSectionExpanded(sectionKey, !isExpanded)
                                        },
                                        onOpenAlbum = {
                                            if (section.albumId != 0L && section.albumId != -1L) {
                                                onOpenAlbum(section.albumId.toString(), null)
                                            }
                                        },
                                        onPlayAlbum = {
                                            section.songs.firstOrNull()?.let { firstSong ->
                                                playerViewModel.showAndPlaySong(firstSong, section.songs, section.title)
                                            }
                                        }
                                    )
                                }

                                if (isExpanded) {
                                    item(
                                        key = "${sectionKey}_song_group_spacer",
                                        contentType = "artist_section_spacer"
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(durationMillis = 160),
                                                    fadeOutSpec = tween(durationMillis = 120),
                                                    placementSpec = tween(durationMillis = 180)
                                                )
                                                .padding(end = scrollbarInset)
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                        )
                                    }

                                    itemsIndexed(
                                        items = sectionSongs,
                                        key = { songIndex, song -> "${sectionKey}_song_${song.id}_$songIndex" },
                                        contentType = { _, _ -> "artist_section_song" }
                                    ) { songIndex, song ->
                                        ArtistAlbumSectionSongItem(
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(durationMillis = 180),
                                                    fadeOutSpec = tween(durationMillis = 120),
                                                    placementSpec = tween(durationMillis = 200)
                                                )
                                                .padding(end = scrollbarInset),
                                            song = song,
                                            songIndex = songIndex,
                                            songCount = section.songs.size,
                                            isLastSection = isLastSection,
                                            isCurrentSong = stablePlayerState.currentSong?.id == song.id,
                                            isPlaying = stablePlayerState.isPlaying,
                                            isSelected = song.id in selection.keys,
                                            isSelectionMode = isSelectionMode,
                                            onSelectSong = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selection.toggle(song.id)
                                            },
                                            onSongClick = {
                                                playerViewModel.showAndPlaySong(song, section.songs, section.title)
                                            },
                                            onSwipeToQueue = swipeToQueue?.let { { it(song) } },
                                            onMoreOptionsClick = {
                                                playerViewModel.selectSongForInfo(song)
                                                showSongInfoBottomSheet = true
                                            }
                                        )
                                    }
                                }

                                item(
                                    key = "${sectionKey}_footer",
                                    contentType = "artist_section_footer"
                                ) {
                                    Spacer(modifier = Modifier.height(if (isLastSection) 20.dp else 4.dp))
                                }
                            }

                            if (appleDetail != null && (
                                    appleDetail.fullAlbums.isNotEmpty() ||
                                        appleDetail.singlesAndEps.isNotEmpty() ||
                                        appleDetail.liveAlbums.isNotEmpty() ||
                                        appleDetail.compilations.isNotEmpty()
                                    )
                            ) {
                                item(key = "artist_apple_discography", contentType = "artist_apple_discography") {
                                    ArtistAppleDiscographySection(
                                        appleDetail = appleDetail,
                                        ownedAlbumIds = uiState.ownedAlbumIds,
                                        onAlbumClick = { album ->
                                            onOpenAlbum(
                                                "${AppleCatalogRepository.APPLE_ROUTE_PREFIX}${album.albumId}",
                                                null
                                            )
                                        },
                                        modifier = Modifier.padding(bottom = 20.dp)
                                    )
                                }
                            }

                            val similarArtists = appleDetail?.similarArtists.orEmpty()
                            if (similarArtists.isNotEmpty()) {
                                item(key = "artist_similar_artists", contentType = "artist_similar_artists") {
                                    ArtistSimilarArtistsSection(
                                        similarArtists = similarArtists,
                                        onArtistClick = { similar ->
                                            onOpenArtist("${AppleCatalogRepository.APPLE_ROUTE_PREFIX}${similar.artistId}")
                                        },
                                        modifier = Modifier.padding(bottom = 24.dp)
                                    )
                                }
                            }
                        }

                        if (showScrollBar) {
                            ExpressiveScrollBar(
                                listState = lazyListState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(
                                        top = minTopBarHeight + DetailHeroPinnedActionsHeight + 4.dp,
                                        bottom = listBottomPadding +
                                            if (isSelectionMode) DetailSongSelectionControlsHeight else 0.dp
                                    )
                            )
                        }

                        if (UseSharedArtistTopBarProbe) {
                            SharedArtistTopBarProbe(
                                artist = artist,
                                songsCount = songs.size,
                                collapseFraction = collapseFraction,
                                titleAlpha = heroDock.barTitleAlpha,
                                subtitleAlpha = heroDock.barSubtitleAlpha,
                                containerAlpha = maxOf(barContainerAlpha, heroDock.barContainerAlpha),
                                headerHeight = currentTopBarHeightDp,
                                hasCustomImage = !artist.customImageUri.isNullOrBlank(),
                                onBackPressed = onBackResolved,
                                onChangeImage = { imagePickerLauncher() },
                                onClearCustomImage = { viewModel.clearCustomImage() }
                            )
                        } else {
                            CustomCollapsingTopBar(
                                artist = artist,
                                effectiveImageUrl = uiState.effectiveImageUrl,
                                hasCustomImage = !artist.customImageUri.isNullOrBlank(),
                                songsCount = songs.size,
                                collapseFraction = collapseFraction,
                                headerHeight = currentTopBarHeightDp,
                                headerImageRequestSize = headerImageRequestSize,
                                onBackPressed = onBackResolved,
                                onPlayClick = {
                                    if (songs.isNotEmpty()) {
                                        playerViewModel.playSongsShuffled(songs, artist.name, startAtZero = true)
                                    }
                                },
                                onChangeImage = { imagePickerLauncher() },
                                onClearCustomImage = { viewModel.clearCustomImage() }
                            )
                        }

                        DetailHeroFloatingLayer(
                            title = artist.name,
                            dock = heroDock,
                            listState = lazyListState,
                            onShuffle = onHeroShuffle,
                            onPlay = onHeroPlay,
                            menuActions = artistMenuActions,
                            playState = heroPlayState,
                            enabled = songs.isNotEmpty(),
                            metaLine = heroMetaLine
                        )
                        DetailSongSelectionControls(
                            selection = selection,
                            visibleSongs = { visibleSongs.value },
                            favoriteSongIds = favoriteIds,
                            playerViewModel = playerViewModel,
                            playlistViewModel = playlistViewModel,
                            bottomBarHeight = bottomBarHeightDp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = selectionBottomPadding)
                        )
                    }
                }
            }
        }
    }

    if (showArtistPlaylistSheet && uiState.songs.isNotEmpty()) {
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        val artistSongs = remember(uiState.songs) { uiState.songs.toImmutableList() }
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = artistSongs,
            onDismiss = { showArtistPlaylistSheet = false },
            bottomBarHeight = bottomBarHeightDp,
            playerViewModel = playerViewModel
        )
    }

    if (showSongInfoBottomSheet && selectedSongForInfo != null) {
        val currentSong = selectedSongForInfo
        if (currentSong != null) {
            RecentlyPlayedSongOptionsSheet(
                song = currentSong,
                queueSongs = uiState.songs.toImmutableList(),
                queueName = uiState.artist?.name ?: "",
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel,
                onDismiss = { showSongInfoBottomSheet = false },
                onSongDeleted = { removed ->
                    viewModel.removeSongFromAlbumSection(removed.id)
                },
                onNavigateToAlbum = { song ->
                    onOpenAlbum(song.albumId.toString(), null)
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtist = { artistId ->
                    onOpenArtist(artistId)
                    showSongInfoBottomSheet = false
                },
                onNavigateToGenre = { song ->
                    song.genre?.let(onOpenGenre)
                    showSongInfoBottomSheet = false
                }
            )
        }
    }
}

private val SectionOuterCorner = 24.dp
private val SectionInnerCorner = 8.dp

@Composable
private fun ArtistAlbumsExpandAllButton(
    anyExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val height = ButtonDefaults.ExtraSmallContainerHeight
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true)
    ) {
        SymbolIcon(
            symbol = if (anyExpanded) MaterialSymbols.UnfoldLess else MaterialSymbols.UnfoldMore,
            contentDescription = null,
            size = ButtonDefaults.iconSizeFor(height)
        )
        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(height)))
        Text(
            text = stringResource(
                if (anyExpanded) Res.string.artist_page_collapse_all_albums else Res.string.artist_page_expand_all_albums
            ),
            style = ButtonDefaults.textStyleFor(height),
            maxLines = 1
        )
    }
}

@Composable
private fun CollapsibleAlbumSectionHeader(
    section: ArtistAlbumSection,
    isExpanded: Boolean,
    isFirstSection: Boolean,
    isLastSection: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenAlbum: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayAlbum: () -> Unit
) {
    val expandIconRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "ArtistAlbumExpandRotation"
    )
    val songCountText = formatSongCount(section.songs.size)
    val subtitle = remember(section.year, section.genre, songCountText) {
        listOfNotNull(
            section.year?.takeIf { it > 0 }?.toString(),
            songCountText,
            section.genre
        ).joinToString(" • ")
    }

    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
    val top = if (isFirstSection) SectionOuterCorner else SectionInnerCorner
    val bottom = when {
        isExpanded -> 0.dp
        isLastSection -> SectionOuterCorner
        else -> SectionInnerCorner
    }
    val shape = remember(top, bottom) {
        AbsoluteSmoothCornerShape(
            cornerRadiusTR = top, smoothnessAsPercentTR = 60,
            cornerRadiusTL = top, smoothnessAsPercentTL = 60,
            cornerRadiusBR = bottom, smoothnessAsPercentBR = 60,
            cornerRadiusBL = bottom, smoothnessAsPercentBL = 60
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onToggleExpanded)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val canOpenAlbum = section.albumId != 0L && section.albumId != -1L
            val openAlbumLabel = stringResource(
                Res.string.presentation_batch_d_cd_open_album_title,
                section.title
            )
            SmartImage(
                model = section.albumArtUriString,
                contentDescription = if (canOpenAlbum) openAlbumLabel else section.title,
                targetSize = SmartImageCompactListTargetSize,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (canOpenAlbum) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = openAlbumLabel,
                                onClick = onOpenAlbum
                            )
                        } else {
                            Modifier
                        }
                    )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.albumTitleMarquee(),
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalIconButton(
                onClick = onPlayAlbum,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.PlayArrow,
                    contentDescription = stringResource(Res.string.presentation_batch_d_cd_play_title, section.title)
                )
            }
            SymbolIcon(
                symbol = MaterialSymbols.ExpandMore,
                contentDescription = if (isExpanded) {
                    stringResource(Res.string.presentation_batch_d_cd_collapse_title, section.title)
                } else {
                    stringResource(Res.string.presentation_batch_d_cd_expand_title, section.title)
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    rotationZ = expandIconRotation
                }
            )
        }
    }
}

@Composable
private fun ArtistAlbumSectionSongItem(
    modifier: Modifier = Modifier,
    song: Song,
    songIndex: Int,
    songCount: Int,
    isLastSection: Boolean,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onSelectSong: () -> Unit,
    onSongClick: () -> Unit,
    onSwipeToQueue: (() -> Unit)?,
    onMoreOptionsClick: () -> Unit
) {
    val isLastSong = songIndex == songCount - 1

    val songItemShape = getSegmentedItemShape(
        index = songIndex,
        count = songCount,
        outerRadius = SegmentedItemShapeDefaults.CardOuterCornerRadius
    )

    val containerShape = remember(isLastSong, isLastSection) {
        if (isLastSong) {
            val bottom = if (isLastSection) SectionOuterCorner else SectionInnerCorner
            AbsoluteSmoothCornerShape(
                cornerRadiusTR = 0.dp, smoothnessAsPercentTR = 0,
                cornerRadiusTL = 0.dp, smoothnessAsPercentTL = 0,
                cornerRadiusBR = bottom, smoothnessAsPercentBR = 60,
                cornerRadiusBL = bottom, smoothnessAsPercentBL = 60
            )
        } else {
            RectangleShape
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f), containerShape)
            .padding(horizontal = 8.dp)
    ) {
        Column {
            if (songIndex > 0) {
                Spacer(modifier = Modifier.height(4.dp))
            }

            EnhancedSongListItem(
                modifier = Modifier.fillMaxWidth(),
                song = song,
                isCurrentSong = isCurrentSong,
                isPlaying = isPlaying,
                isSelected = isSelected,
                isSelectionMode = isSelectionMode,
                onLongPress = onSelectSong,
                showAlbumArt = false,
                customShape = songItemShape,
                onSwipeToQueue = onSwipeToQueue,
                onMoreOptionsClick = { onMoreOptionsClick() },
                onClick = onSongClick
            )

            if (isLastSong) {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ArtistHeaderBackdrop(
    artistName: String,
    effectiveImageUrl: String?,
    collapseFraction: Float,
    headerHeight: Dp,
    headerImageRequestSize: Size,
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val expandedContentAlpha = 1f - (collapseFraction * 2f).coerceIn(0f, 1f)
    val displayUrl = effectiveImageUrl?.takeIf { it.isNotBlank() }
    val headerOverlayBrush = remember(surfaceColor, expandedContentAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                surfaceColor.copy(alpha = 0.24f * expandedContentAlpha),
                surfaceColor.copy(alpha = 0.84f * expandedContentAlpha),
                surfaceColor
            )
        )
    }
    if (expandedContentAlpha <= 0.01f) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
            .clipToBounds()
    ) {
        if (!displayUrl.isNullOrEmpty()) {
            SmartImage(
                model = displayUrl,
                contentDescription = artistName,
                contentScale = ContentScale.Crop,
                targetSize = headerImageRequestSize,
                crossfadeDurationMillis = 0,
                alpha = expandedContentAlpha,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            MusicIconPattern(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = expandedContentAlpha }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(headerOverlayBrush)
        )
    }
}

@Composable
private fun SharedArtistTopBarProbe(
    artist: Artist,
    songsCount: Int,
    collapseFraction: Float,
    titleAlpha: Float,
    subtitleAlpha: Float,
    containerAlpha: Float,
    headerHeight: Dp,
    hasCustomImage: Boolean,
    onBackPressed: () -> Unit,
    onChangeImage: () -> Unit,
    onClearCustomImage: () -> Unit
) {
    var showImageMenu by remember { mutableStateOf(false) }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val statusBarColor =
        if (LocalMultiboxDarkTheme.current) Color.Black.copy(alpha = 0.6f)
        else Color.White.copy(alpha = 0.4f)
    val solidAlpha = (collapseFraction * 2f).coerceIn(0f, 1f)
    val statusBarBrush = remember(statusBarColor) {
        Brush.verticalGradient(colors = listOf(statusBarColor, Color.Transparent))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(statusBarBrush)
                .align(Alignment.TopCenter)
        )

        CollapsibleCommonTopBar(
            title = artist.name,
            subtitle = formatSongCount(songsCount),
            collapseFraction = collapseFraction,
            headerHeight = headerHeight,
            onBackClick = onBackPressed,
            containerColor = surfaceColor.copy(alpha = containerAlpha * solidAlpha),
            collapsedTitleStartPadding = 68.dp,
            expandedTitleStartPadding = 24.dp,
            collapsedTitleEndPadding = 88.dp,
            expandedTitleEndPadding = 88.dp,
            containerHeightRange = 112.dp to 56.dp,
            titleStyle = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = RoundedSans,
                fontWeight = FontWeight.SemiBold,
                textGeometricTransform = TextGeometricTransform(scaleX = 1.08f)
            ).withInterfaceFont(),
            titleScaleRange = 1f to 1f,
            titleFontSizeRange = 30.sp to 18.sp,
            maxLines = 1,
            collapsedSubtitleMaxLines = 1,
            expandedSubtitleMaxLines = 1,
            contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha),
            subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = subtitleAlpha),
            fadeSubtitleOnCollapse = false,
            actions = {
                Box(
                    modifier = Modifier.padding(end = 12.dp, top = 4.dp)
                ) {
                    FilledIconButton(
                        onClick = { showImageMenu = true },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Edit,
                            contentDescription = stringResource(Res.string.presentation_batch_d_edit_artist_image_cd)
                        )
                    }

                    ExpressiveDropdownMenu(
                        expanded = showImageMenu,
                        onDismissRequest = { showImageMenu = false },
                        actions = artistImageMenuActions(
                            hasCustomImage = hasCustomImage,
                            onChangeImage = onChangeImage,
                            onClearCustomImage = onClearCustomImage
                        )
                    )
                }
            }
        )
    }
}

@Composable
private fun CustomCollapsingTopBar(
    artist: Artist,
    effectiveImageUrl: String?,
    hasCustomImage: Boolean,
    songsCount: Int,
    collapseFraction: Float,
    headerHeight: Dp,
    headerImageRequestSize: Size,
    onBackPressed: () -> Unit,
    onPlayClick: () -> Unit,
    onChangeImage: () -> Unit,
    onClearCustomImage: () -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val statusBarColor = if (LocalMultiboxDarkTheme.current) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.4f)

    val fabScale = 1f - collapseFraction
    val backgroundAlpha = collapseFraction
    val headerContentAlpha = 1f - (collapseFraction * 2).coerceAtMost(1f)
    val showExpandedArtwork = headerContentAlpha > 0.01f
    val headerOverlayBrush = remember(surfaceColor, headerContentAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                surfaceColor.copy(alpha = 0.30f * headerContentAlpha),
                surfaceColor.copy(alpha = 0.90f * headerContentAlpha),
                surfaceColor.copy(alpha = headerContentAlpha)
            )
        )
    }
    val statusBarBrush = remember(statusBarColor) {
        Brush.verticalGradient(colors = listOf(statusBarColor, Color.Transparent))
    }

    val titleScale = lerp(1f, 0.75f, collapseFraction)
    val titlePaddingStart = lerp(24.dp, 58.dp, collapseFraction)
    val titleMaxLines = if (collapseFraction < 0.5f) 2 else 1
    val titleVerticalBias = lerp(1f, -1f, collapseFraction)
    val animatedTitleAlignment = BiasAlignment(horizontalBias = -1f, verticalBias = titleVerticalBias)
    val titleContainerHeight = lerp(88.dp, 56.dp, collapseFraction)
    val yOffsetCorrection = lerp((titleContainerHeight / 2) - 64.dp, 0.dp, collapseFraction)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .background(surfaceColor.copy(alpha = backgroundAlpha))
        ) {
            if (showExpandedArtwork) {
                val displayUrl = effectiveImageUrl?.takeIf { it.isNotBlank() }
                if (!displayUrl.isNullOrEmpty()) {
                    SmartImage(
                        model = displayUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        targetSize = headerImageRequestSize,
                        crossfadeDurationMillis = 0,
                        alpha = headerContentAlpha,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    MusicIconPattern(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = headerContentAlpha }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(headerOverlayBrush)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .background(statusBarBrush)
                    .align(Alignment.TopCenter)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                FilledIconButton(
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 4.dp),
                    onClick = onBackPressed,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    SymbolIcon(MaterialSymbols.ArrowBack, contentDescription = stringResource(Res.string.auth_cd_back))
                }

                if (collapseFraction < 0.5f) {
                    var showImageMenu by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 12.dp, top = 4.dp)
                            .graphicsLayer { alpha = 1f - (collapseFraction * 4).coerceAtMost(1f) }
                    ) {
                        SmallFloatingActionButton(
                            onClick = { showImageMenu = true },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Edit,
                                contentDescription = stringResource(Res.string.presentation_batch_d_edit_artist_image_cd)
                            )
                        }
                        ExpressiveDropdownMenu(
                            expanded = showImageMenu,
                            onDismissRequest = { showImageMenu = false },
                            actions = artistImageMenuActions(
                                hasCustomImage = hasCustomImage,
                                onChangeImage = onChangeImage,
                                onClearCustomImage = onClearCustomImage
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(animatedTitleAlignment)
                        .height(titleContainerHeight)
                        .fillMaxWidth()
                        .offset(y = yOffsetCorrection)
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = titlePaddingStart, end = 120.dp)
                            .graphicsLayer {
                                scaleX = titleScale
                                scaleY = titleScale
                            },
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold,
                                textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                                fontSize = 26.sp
                            ).withInterfaceFont(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = titleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = formatSongCount(songsCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LargeExtendedFloatingActionButton(
                    onClick = onPlayClick,
                    shape = RoundedStarShape(sides = 8, curve = 0.05, rotation = 0f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = fabScale
                            scaleY = fabScale
                            alpha = fabScale
                        }
                ) {
                    SymbolIcon(MaterialSymbols.Shuffle, contentDescription = stringResource(Res.string.cd_shuffle_play_album))
                }
            }
        }
    }
}

@Composable
private fun MusicIconPattern(modifier: Modifier = Modifier) {
    val symbol1 = MaterialSymbols.MusicNote
    val symbol2 = MaterialSymbols.Album
    val symbol3 = MaterialSymbols.Mic
    val symbol4 = MaterialSymbols.Headphones
    val symbol5 = MaterialSymbols.GraphicEq
    val symbol6 = MaterialSymbols.SurroundSound

    val iconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            SymbolIcon(symbol1, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -15f })
            SymbolIcon(symbol2, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 20f })
            SymbolIcon(symbol3, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -5f })
            SymbolIcon(symbol4, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 10f })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            SymbolIcon(symbol5, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 25f })
            SymbolIcon(symbol6, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -10f })
            SymbolIcon(symbol1, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 5f })
            SymbolIcon(symbol2, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -20f })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            SymbolIcon(symbol3, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 15f })
            SymbolIcon(symbol4, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -25f })
            SymbolIcon(symbol5, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = 10f })
            SymbolIcon(symbol6, null, tint = iconColor, size = 48.dp, modifier = Modifier.graphicsLayer { rotationZ = -5f })
        }
    }
}

@Composable
private fun artistImageMenuActions(
    hasCustomImage: Boolean,
    onChangeImage: () -> Unit,
    onClearCustomImage: () -> Unit
): ImmutableList<DetailHeroMenuAction> {
    val changeLabel = "Change artist image"
    val removeLabel = "Remove custom image"
    return remember(hasCustomImage, onChangeImage, onClearCustomImage, changeLabel, removeLabel) {
        buildList {
            add(
                DetailHeroMenuAction(
                    label = changeLabel,
                    symbol = MaterialSymbols.AddAPhoto,
                    onClick = onChangeImage
                )
            )
            if (hasCustomImage) {
                add(
                    DetailHeroMenuAction(
                        label = removeLabel,
                        symbol = MaterialSymbols.Delete,
                        onClick = onClearCustomImage
                    )
                )
            }
        }.toImmutableList()
    }
}

@Composable
private fun ArtistOfflineAndPreviewCard(
    uiState: ArtistDetailUiState,
    onDownloadAll: () -> Unit,
    onRemoveAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.isPreviewOnly) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Apple Music Artist Preview",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Browse discography and top songs. Owned tracks will become playable once synced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }
        return
    }

    val totalTelegram = uiState.songs.count { it.isTelegramTrack }
    if (totalTelegram == 0) return
    val isDownloading = uiState.downloadingCount > 0
    val allDownloaded = uiState.downloadedCount >= totalTelegram
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SymbolIcon(
                    symbol = if (allDownloaded) MaterialSymbols.DownloadDone else MaterialSymbols.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isDownloading -> "Downloading ${uiState.downloadingCount} track${if (uiState.downloadingCount == 1) "" else "s"}"
                            allDownloaded -> "All owned songs offline"
                            uiState.downloadedCount > 0 -> "${uiState.downloadedCount} of $totalTelegram owned tracks offline"
                            else -> "Offline artist downloads"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val remaining = (totalTelegram - uiState.downloadedCount).coerceAtLeast(0)
                    Text(
                        text = when {
                            allDownloaded -> "Saved to Download/Multibox/Music"
                            isDownloading -> "Saving owned tracks offline"
                            else -> "$remaining owned track${if (remaining == 1) "" else "s"} ready"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.TonalLeadingButton(
                                onClick = { if (!allDownloaded) onDownloadAll() },
                                enabled = !allDownloaded && !isDownloading
                            ) {
                                SymbolIcon(
                                    symbol = if (allDownloaded) MaterialSymbols.DownloadDone else MaterialSymbols.Download,
                                    contentDescription = null,
                                    size = 18.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        allDownloaded -> "Downloaded"
                                        isDownloading -> "Queued"
                                        else -> "Download"
                                    },
                                    maxLines = 1
                                )
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TonalTrailingButton(
                                checked = menuExpanded,
                                onCheckedChange = { menuExpanded = it }
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.KeyboardArrowDown,
                                    contentDescription = "Offline download options"
                                )
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (!allDownloaded) {
                            DropdownMenuItem(
                                text = { Text("Download all owned") },
                                leadingIcon = { SymbolIcon(MaterialSymbols.Download, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDownloadAll()
                                }
                            )
                        }
                        if (uiState.downloadedCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Remove downloaded files") },
                                leadingIcon = { SymbolIcon(MaterialSymbols.DeleteOutline, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRemoveAll()
                                }
                            )
                        }
                    }
                }
            }
            if (isDownloading) {
                LinearWavyProgressIndicator(
                    progress = { uiState.aggregateDownloadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ArtistBioCard(
    artistName: String,
    text: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember(text) { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(RoundedCornerShape(22.dp))
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "About $artistName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                SymbolIcon(
                    symbol = if (expanded) MaterialSymbols.ExpandLess else MaterialSymbols.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ArtistLatestReleaseCard(
    album: AppleMusicAlbumSummary,
    isOwned: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Latest Release",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SmartImage(
                    model = album.artworkUrl(500),
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isOwned) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = if (isOwned) "In Library" else "Not in library",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOwned) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        album.releaseDate?.take(4)?.takeIf { it.isNotBlank() },
                        album.trackCount.takeIf { it > 0 }?.let { formatSongCount(it) }
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAppleTopSongsSection(
    topSongs: List<AppleMusicTrackMetadata>,
    ownedSongsById: Map<Long?, Song>,
    ownedTrackToSongId: Map<String, Long>,
    onPlayOwnedSong: (Song) -> Unit,
    onOpenUnownedAlbum: (AppleMusicTrackMetadata) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Top Songs on Apple Music",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
        )
        topSongs.forEachIndexed { index, track ->
            val ownedSong = ownedTrackToSongId[track.trackId]?.let { ownedSongsById[it] }
            val shape = getSegmentedItemShape(index, topSongs.size)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable {
                        if (ownedSong != null) onPlayOwnedSong(ownedSong) else onOpenUnownedAlbum(track)
                    },
                shape = shape,
                color = if (ownedSong != null) {
                    MaterialTheme.colorScheme.surfaceContainerLow
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SmartImage(
                        model = track.artworkUrl(300),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ownedSong != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = listOfNotNull(
                            track.albumName.takeIf { it.isNotBlank() },
                            track.durationMs.takeIf { it > 0L }?.let { formatDuration(it) }
                        ).joinToString(" · ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (ownedSong != null) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SymbolIcon(
                                symbol = if (ownedSong != null) MaterialSymbols.PlayArrow else MaterialSymbols.Album,
                                contentDescription = null,
                                tint = if (ownedSong != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 14.dp
                            )
                            Text(
                                text = if (ownedSong != null) "Play" else "View album",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ownedSong != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class DiscographyCategory(val label: String) {
    ALBUMS("Albums"),
    SINGLES("Singles & EPs"),
    OTHER("Live & Compilations")
}

@Composable
private fun ArtistAppleDiscographySection(
    appleDetail: AppleMusicArtistDetail,
    ownedAlbumIds: Set<String>,
    onAlbumClick: (AppleMusicAlbumSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val buckets = remember(appleDetail) {
        buildList {
            if (appleDetail.fullAlbums.isNotEmpty()) {
                add(DiscographyCategory.ALBUMS to appleDetail.fullAlbums)
            }
            if (appleDetail.singlesAndEps.isNotEmpty()) {
                add(DiscographyCategory.SINGLES to appleDetail.singlesAndEps)
            }
            val other = (appleDetail.liveAlbums + appleDetail.compilations).distinctBy { it.albumId }
            if (other.isNotEmpty()) {
                add(DiscographyCategory.OTHER to other)
            }
        }
    }
    if (buckets.isEmpty()) return

    var selectedCategory by remember(appleDetail.artist.artistId) {
        mutableStateOf(buckets.first().first)
    }
    val currentAlbums = remember(buckets, selectedCategory) {
        buckets.firstOrNull { it.first == selectedCategory }?.second ?: buckets.first().second
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Apple Music Discography",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        if (buckets.size > 1) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                buckets.forEachIndexed { index, (cat, _) ->
                    val checked = selectedCategory == cat
                    val interactionSource = remember { MutableInteractionSource() }
                    ToggleButton(
                        checked = checked,
                        onCheckedChange = { selectedCategory = cat },
                        interactionSource = interactionSource,
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            buckets.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(cat.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(
                items = currentAlbums,
                key = { it.albumId }
            ) { album ->
                val isOwned = album.albumId in ownedAlbumIds
                Surface(
                    modifier = Modifier
                        .width(148.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onAlbumClick(album) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            SmartImage(
                                model = album.artworkUrl(500),
                                contentDescription = album.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isOwned) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = if (isOwned) "In Library" else "Preview",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOwned) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = album.releaseDate?.take(4)?.takeIf { it.isNotBlank() } ?: "Apple Music",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistSimilarArtistsSection(
    similarArtists: List<AppleMusicArtistSummary>,
    onArtistClick: (AppleMusicArtistSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Similar Artists",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(
                items = similarArtists,
                key = { it.artistId }
            ) { similar ->
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onArtistClick(similar) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val imgUrl = similar.artworkUrl(400)
                    if (!imgUrl.isNullOrBlank()) {
                        SmartImage(
                            model = imgUrl,
                            contentDescription = similar.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(ShapeCache.expressiveAvatar)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, ShapeCache.expressiveAvatar),
                            contentAlignment = Alignment.Center
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Artist,
                                contentDescription = similar.name,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                size = 40.dp
                            )
                        }
                    }
                    Text(
                        text = similar.name,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
