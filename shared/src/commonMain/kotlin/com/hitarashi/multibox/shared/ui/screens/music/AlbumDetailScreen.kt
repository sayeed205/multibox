@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImagePainter
import coil3.size.Size
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Album
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumDetailUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumTrackEntry
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.ClassicalWorkSectionHeader
import com.hitarashi.multibox.shared.ui.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.shared.ui.components.DetailHeroArtistChip
import com.hitarashi.multibox.shared.ui.components.DetailHeroFloatingLayer
import com.hitarashi.multibox.shared.ui.components.DetailHeroPinnedActionsHeight
import com.hitarashi.multibox.shared.ui.components.DetailSongsSummary
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.HeroPlayState
import com.hitarashi.multibox.shared.ui.components.MediaDetailHero
import com.hitarashi.multibox.shared.ui.components.OfflineModeFilterBanner
import com.hitarashi.multibox.shared.ui.components.PlaylistBottomSheet
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.formatMovementTitle
import com.hitarashi.multibox.shared.ui.components.rememberDetailHeroDock
import com.hitarashi.multibox.shared.ui.components.rememberSongCollectionMenuActions
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.screens.search.components.GenreTypography
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.shapes.getSegmentedItemShape
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.shared.ui.theme.LocalShowScrollbar
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.withInterfaceFont
import com.hitarashi.multibox.shared.ui.util.formatDuration
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import com.hitarashi.multibox.utils.GenreParser
import kotlin.math.roundToInt
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.album_cover_for
import multibox.shared.generated.resources.album_detail_meta_line
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cd_shuffle_play_album
import multibox.shared.generated.resources.disc_number_header
import multibox.shared.generated.resources.library_retry
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val UseSharedCollapsibleTopBarProbe = true

@Composable
fun AlbumDetailScreen(
    albumId: String,
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
    viewModel: AlbumDetailViewModel = koinViewModel(key = albumId) { parametersOf(albumId) },
    playlistViewModel: PlaylistViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val isMiniPlayerVisible by remember {
        derivedStateOf { stablePlayerState.currentSong != null }
    }
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    val allArtists by playerViewModel.artists.collectAsStateWithLifecycle()
    var showAlbumPlaylistSheet by remember { mutableStateOf(false) }

    var showSongOptionsSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val baseColorScheme = MaterialTheme.colorScheme
    val albumArtUri = uiState.album?.albumArtUriString?.takeIf { it.isNotBlank() }
    val albumColorSchemeFlow = remember(albumArtUri) {
        albumArtUri?.let { playerViewModel.getAlbumColorSchemeFlow(it) }
    }
    val albumColorSchemePair = albumColorSchemeFlow?.collectAsStateWithLifecycle()?.value
    val albumColorScheme = remember(albumColorSchemePair, isDarkTheme, baseColorScheme) {
        albumColorSchemePair?.let { pair -> if (isDarkTheme) pair.dark else pair.light }
            ?: baseColorScheme
    }
    var headerArtworkLoaded by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    var themeRequestIssued by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    LaunchedEffect(albumArtUri, headerArtworkLoaded, themeRequestIssued) {
        if (!themeRequestIssued && headerArtworkLoaded && albumArtUri != null) {
            themeRequestIssued = true
            playerViewModel.ensureAlbumColorScheme(albumArtUri)
        }
    }
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = albumColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        val fabBottomPadding by animateDpAsState(
            targetValue = if (isMiniPlayerVisible) MiniPlayerHeight + 16.dp else 16.dp,
            label = "fabPadding"
        )

        when {
            uiState.isLoading && uiState.album == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }

            uiState.error != null && uiState.album == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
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

            uiState.album != null -> {
                val album = uiState.album!!
                val appleAlbum = uiState.appleAlbum
                val albumArtists = uiState.albumArtists
                val offlineModeEnabled by playerViewModel.offlineModeEnabled.collectAsStateWithLifecycle()
                val allSongs = uiState.songs
                val songs = remember(allSongs, offlineModeEnabled) {
                    if (offlineModeEnabled) allSongs.filter { it.isPlayableOffline } else allSongs
                }
                LaunchedEffect(songs) {
                    if (songs.isNotEmpty()) {
                        playerViewModel.enrichSongsOnDemand(songs)
                    }
                }
                val hiddenOfflineCount = (allSongs.size - songs.size).coerceAtLeast(0)
                val immutableSongs = remember(songs) { songs.toImmutableList() }
                val officialRows = remember(uiState.officialTrackRows, offlineModeEnabled) {
                    if (offlineModeEnabled) {
                        uiState.officialTrackRows.filter { it.ownedSong?.isPlayableOffline == true }
                    } else {
                        uiState.officialTrackRows
                    }
                }
                val rowsByDisc = remember(officialRows) {
                    officialRows.groupBy { it.discNumber.coerceAtLeast(1) }
                }
                val lazyListState = rememberLazyListState()
                val primaryAppleArtist = albumArtists.firstOrNull()
                val albumArtist = remember(songs, allArtists, primaryAppleArtist) {
                    val artistId = songs.firstOrNull()?.artistId
                    (artistId?.let { id -> allArtists.firstOrNull { it.id == id } })
                        ?: primaryAppleArtist?.let { apple ->
                            allArtists.firstOrNull { it.name.equals(apple.name, ignoreCase = true) }
                        }
                }
                val albumGenre = remember(songs, appleAlbum) {
                    appleAlbum?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }
                        ?: GenreParser.dominantGenre(songs.map { it.genre })
                }
                val albumDurationMs = remember(officialRows, songs) {
                    val totalApple = officialRows.sumOf { it.durationMs }
                    if (totalApple > 0L) totalApple else songs.sumOf { it.duration }
                }
                val songIdsInScope = remember(songs) { songs.mapTo(HashSet()) { it.id } }
                val currentSongId = stablePlayerState.currentSong?.id
                val heroPlayState = when {
                    currentSongId == null || currentSongId !in songIdsInScope -> HeroPlayState.Idle
                    stablePlayerState.isPlaying -> HeroPlayState.Playing
                    else -> HeroPlayState.Paused
                }
                val barScrimFadePx = with(density) { 24.dp.toPx() }
                val barContainerAlpha by remember(barScrimFadePx) {
                    derivedStateOf {
                        if (lazyListState.firstVisibleItemIndex > 0) 1f
                        else (lazyListState.firstVisibleItemScrollOffset / barScrimFadePx).coerceIn(0f, 1f)
                    }
                }
                val onHeroShuffle: () -> Unit = {
                    if (songs.isNotEmpty()) {
                        playerViewModel.playSongsShuffled(songs, album.title, startAtZero = true)
                    }
                }
                val onHeroPlay: () -> Unit = {
                    if (heroPlayState == HeroPlayState.Idle) {
                        songs.firstOrNull()?.let { first -> playerViewModel.showAndPlaySong(first, songs) }
                    } else {
                        playerViewModel.playPause()
                    }
                }
                val hasDownloadableAlbumTracks = remember(songs) {
                    songs.any { it.isTelegramTrack && !it.isOfflineDownloaded }
                }
                val albumMenuActions = rememberSongCollectionMenuActions(
                    onAddToPlaylist = { showAlbumPlaylistSheet = true },
                    onPlayNext = { if (songs.isNotEmpty()) playerViewModel.addSelectedAsNext(songs) },
                    onAddToQueue = { if (songs.isNotEmpty()) playerViewModel.addSelectedToQueue(songs) },
                    downloadActionLabel = if (hasDownloadableAlbumTracks) "Download album" else null,
                    onDownloadAll = if (hasDownloadableAlbumTracks) {
                        { viewModel.downloadAllOwned() }
                    } else {
                        null
                    }
                )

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

                val heroOverlapPx = with(density) { HeroHeaderOverlap.toPx() }
                val listTopPadding = minTopBarHeight + 8.dp
                val listTopPaddingPx = with(density) { listTopPadding.toPx() }
                val listOffsetPx: () -> Int = {
                    (topBarHeight.value - minTopBarHeightPx - heroOverlapPx * (1f - collapseFraction))
                        .roundToInt()
                        .coerceAtLeast(0)
                }
                val heroTitleStyle = GenreTypography.getGenreStyle(album.id.toString(), album.title)
                    .withInterfaceFont()
                val heroMetaLine = listOfNotNull(
                    albumGenre,
                    (appleAlbum?.releaseDate?.take(4)?.takeIf { it.isNotBlank() } ?: album.year.takeIf { it > 0 }?.toString())
                ).joinToString(" · ").ifBlank { null }
                val heroChip: @Composable () -> Unit = {
                    val artistName = album.albumArtist?.takeIf { it.isNotBlank() }
                        ?: primaryAppleArtist?.name
                        ?: album.artist
                    val artistImage = primaryAppleArtist?.artworkUrl(400) ?: albumArtist?.effectiveImageUrl
                    val artistRouteId = when {
                        primaryAppleArtist != null -> AppleCatalogRepository.APPLE_ROUTE_PREFIX + primaryAppleArtist.artistId
                        albumArtist != null -> albumArtist.id.toString()
                        else -> null
                    }
                    DetailHeroArtistChip(
                        name = artistName,
                        imageUrl = artistImage,
                        onClick = artistRouteId?.let { id -> { onOpenArtist(id) } }
                    )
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
                    collapsedTitleEndPadding = 24.dp,
                    titleStyle = heroTitleStyle
                )

                var lastScrollTowardsTop by remember { mutableStateOf(true) }
                val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            val delta = available.y
                            val isScrollingDown = delta < 0
                            if (delta != 0f) lastScrollTowardsTop = !isScrollingDown

                            if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                                return Offset.Zero
                            }

                            val previousHeight = topBarHeight.value
                            val newHeight =
                                (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                            val consumed = newHeight - previousHeight

                            if (consumed.roundToInt() != 0) {
                                coroutineScope.launch {
                                    topBarHeight.snapTo(newHeight)
                                }
                            }

                            val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                            return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
                        }
                    }
                }

                LaunchedEffect(lazyListState.isScrollInProgress) {
                    if (!lazyListState.isScrollInProgress) {
                        val canExpand =
                            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
                        val shouldExpand = lastScrollTowardsTop ||
                            topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2

                        val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx

                        if (topBarHeight.value != targetValue) {
                            coroutineScope.launch {
                                topBarHeight.animateTo(
                                    targetValue,
                                    spring(stiffness = Spring.StiffnessMedium)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color = MaterialTheme.colorScheme.surface)
                        .nestedScroll(nestedScrollConnection)
                ) {
                    val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
                    val showScrollBar =
                        LocalShowScrollbar.current &&
                            collapseFraction > 0.95f &&
                            (lazyListState.canScrollForward || lazyListState.canScrollBackward)
                    val scrollbarInset by animateDpAsState(
                        targetValue = if (showScrollBar) 8.dp else 0.dp,
                        label = "albumScrollbarInset"
                    )

                    if (UseSharedCollapsibleTopBarProbe) {
                        AlbumHeaderBackdrop(
                            album = album,
                            collapseFraction = collapseFraction,
                            headerHeight = currentTopBarHeightDp,
                            headerImageRequestSize = headerImageRequestSize,
                            onHeaderArtworkState = { state ->
                                if (state is AsyncImagePainter.State.Success) {
                                    headerArtworkLoaded = true
                                }
                            }
                        )
                    }

                    val highlightedItemKey = remember(officialRows) {
                        officialRows.firstOrNull { it.isHighlighted }?.key
                    }
                    var scrolledToHighlight by remember(highlightedItemKey) { mutableStateOf(false) }
                    LaunchedEffect(highlightedItemKey, officialRows.size) {
                        if (highlightedItemKey != null && !scrolledToHighlight) {
                            val total = lazyListState.layoutInfo.totalItemsCount
                            val fixedPrefix = 1 +
                                (if (appleAlbum != null && (appleAlbum.audioTraits.isNotEmpty() || appleAlbum.isMasteredForItunes || !appleAlbum.contentRating.isNullOrBlank())) 1 else 0) +
                                (if (uiState.isPreviewOnly || songs.any { it.isTelegramTrack }) 1 else 0) +
                                (if (!appleAlbum?.editorialNotesStandard.isNullOrBlank() || !appleAlbum?.editorialNotesShort.isNullOrBlank()) 1 else 0) +
                                (if (offlineModeEnabled && hiddenOfflineCount > 0) 1 else 0) +
                                (if (officialRows.isNotEmpty()) 1 else 0)
                            var offsetInRows = 0
                            var foundIdx = -1
                            rowsByDisc.entries.forEach { (_, discEntries) ->
                                if (foundIdx >= 0) return@forEach
                                if (rowsByDisc.size > 1) offsetInRows += 1
                                val hit = discEntries.indexOfFirst { it.key == highlightedItemKey }
                                if (hit >= 0) {
                                    foundIdx = fixedPrefix + offsetInRows + hit
                                } else {
                                    offsetInRows += discEntries.size
                                }
                            }
                            if (foundIdx >= 0 && (total == 0 || foundIdx < total)) {
                                scrolledToHighlight = true
                                lazyListState.animateScrollToItem(foundIdx)
                            }
                        }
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
                            bottom = fabBottomPadding + 80.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item(key = "album_hero", contentType = "album_hero") {
                            MediaDetailHero(
                                title = album.title,
                                metaLine = heroMetaLine,
                                chip = heroChip,
                                onShuffle = onHeroShuffle,
                                onPlay = onHeroPlay,
                                playState = heroPlayState,
                                menuActions = albumMenuActions,
                                enabled = songs.isNotEmpty(),
                                dock = heroDock,
                                titleStyle = heroTitleStyle
                            )
                        }
                        if (appleAlbum != null && (appleAlbum.audioTraits.isNotEmpty() || appleAlbum.isMasteredForItunes || !appleAlbum.contentRating.isNullOrBlank())) {
                            item(key = "album_traits", contentType = "album_traits") {
                                AlbumAudioTraitBadgesRow(
                                    appleAlbum = appleAlbum,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                        if (uiState.isPreviewOnly || songs.any { it.isTelegramTrack }) {
                            item(key = "album_offline_banner_or_actions", contentType = "album_offline_actions") {
                                AlbumOfflineAndPreviewCard(
                                    uiState = uiState,
                                    onDownloadAll = { viewModel.downloadAllOwned() },
                                    onRemoveAll = { viewModel.removeAllAlbumDownloads() },
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                        val editorialText = appleAlbum?.editorialNotesStandard
                            ?.takeIf { it.isNotBlank() }
                            ?: appleAlbum?.editorialNotesShort?.takeIf { it.isNotBlank() }
                        if (!editorialText.isNullOrBlank()) {
                            item(key = "album_editorial_notes", contentType = "album_editorial_notes") {
                                ExpandableEditorialNotesCard(
                                    text = editorialText,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                        if (offlineModeEnabled && hiddenOfflineCount > 0) {
                            item(key = "offline_mode_filter_banner") {
                                OfflineModeFilterBanner(
                                    hiddenCount = hiddenOfflineCount,
                                    visibleCount = songs.size,
                                    onDisableOfflineMode = { playerViewModel.setOfflineModeEnabled(false) },
                                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                                )
                            }
                        }
                        if (officialRows.isNotEmpty()) {
                            item(key = "album_songs_summary", contentType = "detail_songs_summary") {
                                DetailSongsSummary(
                                    songCount = officialRows.size,
                                    durationMs = albumDurationMs,
                                    modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 8.dp)
                                )
                            }
                        }
                        rowsByDisc.forEach { (discNumber, discEntries) ->
                            if (rowsByDisc.size > 1) {
                                item(key = "disc_header_$discNumber") {
                                    Text(
                                        text = stringResource(Res.string.disc_number_header, discNumber),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 8.dp)
                                    )
                                }
                            }
                            val workGroups = groupAlbumDiscByWork(discEntries)
                            workGroups.forEachIndexed { groupIdx, group ->
                                val workName = group.workName
                                if (workName != null) {
                                    val workOwnedSongs = group.entries.mapNotNull { it.ownedSong }
                                    item(key = "work_header_${discNumber}_$groupIdx") {
                                        ClassicalWorkSectionHeader(
                                            workName = workName,
                                            composerName = group.composerName,
                                            movementCount = group.movementCount ?: group.entries.size,
                                            onPlayWork = workOwnedSongs.takeIf { it.isNotEmpty() }?.let { playable ->
                                                { playerViewModel.showAndPlaySong(playable.first(), playable) }
                                            },
                                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp, end = scrollbarInset)
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = group.entries,
                                    key = { _, entry -> "album_song_${entry.key}" },
                                    contentType = { _, entry -> if (entry.ownedSong != null) "album_song" else "album_unowned_song" }
                                ) { index, entry ->
                                    val ownedSong = entry.ownedSong
                                    val itemShape = if (entry.isHighlighted) {
                                        RoundedCornerShape(22.dp)
                                    } else {
                                        getSegmentedItemShape(index, group.entries.size)
                                    }
                                    if (ownedSong != null) {
                                        val highlightModifier = if (entry.isHighlighted) {
                                            Modifier
                                                .padding(end = scrollbarInset)
                                                .border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = itemShape
                                                )
                                        } else {
                                            Modifier.padding(end = scrollbarInset)
                                        }
                                        val movementSong = remember(ownedSong, entry.movementName, entry.movementNumber) {
                                            if (!entry.movementName.isNullOrBlank()) {
                                                ownedSong.copy(
                                                    title = formatMovementTitle(
                                                        fallbackTitle = ownedSong.title,
                                                        movementName = entry.movementName,
                                                        movementNumber = entry.movementNumber
                                                    )
                                                )
                                            } else {
                                                ownedSong
                                            }
                                        }
                                        LibraryPlaybackAwareSongItem(
                                            modifier = highlightModifier,
                                            song = movementSong,
                                            playerViewModel = playerViewModel,
                                            customShape = itemShape,
                                            showAlbumArt = false,
                                            onSwipeToQueue = swipeToQueue?.let { { it(ownedSong) } },
                                            onMoreOptionsClick = {
                                                playerViewModel.selectSongForInfo(ownedSong)
                                                showSongOptionsSheet = true
                                            },
                                            onClick = { playerViewModel.showAndPlaySong(ownedSong, songs) }
                                        )
                                    } else {
                                        val displayEntry = remember(entry) {
                                            if (!entry.movementName.isNullOrBlank()) {
                                                entry.copy(
                                                    title = formatMovementTitle(
                                                        fallbackTitle = entry.title,
                                                        movementName = entry.movementName,
                                                        movementNumber = entry.movementNumber
                                                    )
                                                )
                                            } else {
                                                entry
                                            }
                                        }
                                        AppleUnownedAlbumTrackRow(
                                            entry = displayEntry,
                                            shape = itemShape,
                                            onClick = {
                                                playerViewModel.sendToast("\"${entry.title}\" is not in your library yet")
                                            },
                                            modifier = Modifier.padding(end = scrollbarInset)
                                        )
                                    }
                                }
                            }
                        }
                        if (appleAlbum != null && (!appleAlbum.recordLabel.isNullOrBlank() || !appleAlbum.copyright.isNullOrBlank() || !appleAlbum.releaseDate.isNullOrBlank())) {
                            item(key = "album_colophon", contentType = "album_colophon") {
                                AlbumColophonFooter(
                                    appleAlbum = appleAlbum,
                                    trackCount = officialRows.size,
                                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 8.dp, end = 8.dp)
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
                                    bottom = fabBottomPadding + 80.dp
                                )
                        )
                    }

                    if (UseSharedCollapsibleTopBarProbe) {
                        SharedAlbumTopBarProbe(
                            album = album,
                            songsCount = songs.size,
                            collapseFraction = collapseFraction,
                            titleAlpha = heroDock.barTitleAlpha,
                            subtitleAlpha = heroDock.barSubtitleAlpha,
                            containerAlpha = maxOf(barContainerAlpha, heroDock.barContainerAlpha),
                            headerHeight = currentTopBarHeightDp,
                            onBackPressed = onBack
                        )
                    } else {
                        CollapsingAlbumTopBar(
                            album = album,
                            songsCount = songs.size,
                            collapseFraction = collapseFraction,
                            headerHeight = currentTopBarHeightDp,
                            headerImageRequestSize = headerImageRequestSize,
                            onHeaderArtworkState = { state ->
                                if (state is AsyncImagePainter.State.Success) {
                                    headerArtworkLoaded = true
                                }
                            },
                            onBackPressed = onBack,
                            onPlayClick = {
                                if (songs.isNotEmpty()) {
                                    val randomSong = songs.random()
                                    playerViewModel.showAndPlaySong(randomSong, songs)
                                }
                            }
                        )
                    }

                    DetailHeroFloatingLayer(
                        title = album.title,
                        dock = heroDock,
                        listState = lazyListState,
                        onShuffle = onHeroShuffle,
                        onPlay = onHeroPlay,
                        menuActions = albumMenuActions,
                        playState = heroPlayState,
                        enabled = songs.isNotEmpty(),
                        titleStyle = heroTitleStyle,
                        metaLine = heroMetaLine,
                        chip = heroChip
                    )
                }

                if (showAlbumPlaylistSheet && immutableSongs.isNotEmpty()) {
                    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
                    PlaylistBottomSheet(
                        playlistUiState = playlistUiState,
                        songs = immutableSongs,
                        onDismiss = { showAlbumPlaylistSheet = false },
                        bottomBarHeight = bottomBarHeightDp,
                        playerViewModel = playerViewModel,
                        playlistViewModel = playlistViewModel
                    )
                }
            }
        }
        val currentSong = selectedSongForInfo
        if (showSongOptionsSheet && currentSong != null) {
            RecentlyPlayedSongOptionsSheet(
                song = currentSong,
                queueSongs = uiState.songs.toImmutableList(),
                queueName = uiState.album?.title ?: "Album",
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel,
                onDismiss = { showSongOptionsSheet = false },
                onSongDeleted = {
                    viewModel.update(uiState.songs.filterNot { it.id == currentSong.id })
                },
                onNavigateToAlbum = { song ->
                    if (song.albumId > 0L) onOpenAlbum(song.albumId.toString())
                },
                onNavigateToArtist = { id -> onOpenArtist(id) },
                onNavigateToGenre = { song ->
                    song.genre?.takeIf { it.isNotBlank() }?.let(onOpenGenre)
                }
            )
        }
    }
}

@Composable
private fun AlbumHeaderBackdrop(
    album: Album,
    collapseFraction: Float,
    headerHeight: Dp,
    headerImageRequestSize: Size,
    onHeaderArtworkState: ((AsyncImagePainter.State) -> Unit)? = null,
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val expandedContentAlpha = 1f - (collapseFraction * 2f).coerceIn(0f, 1f)
    val headerOverlayBrush = remember(surfaceColor, expandedContentAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                surfaceColor.copy(alpha = 0.22f * expandedContentAlpha),
                surfaceColor.copy(alpha = 0.82f * expandedContentAlpha),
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
        SmartImage(
            model = album.albumArtUriString,
            contentDescription = stringResource(Res.string.album_cover_for, album.title),
            contentScale = ContentScale.Crop,
            targetSize = headerImageRequestSize,
            crossfadeDurationMillis = 0,
            alpha = expandedContentAlpha,
            onState = onHeaderArtworkState,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(headerOverlayBrush)
        )
    }
}

private val HeroHeaderOverlap = 120.dp

@Composable
private fun SharedAlbumTopBarProbe(
    album: Album,
    songsCount: Int,
    collapseFraction: Float,
    titleAlpha: Float,
    subtitleAlpha: Float,
    containerAlpha: Float,
    headerHeight: Dp,
    onBackPressed: () -> Unit,
) {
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

        val titleEndPadding = 24.dp
        CollapsibleCommonTopBar(
            title = album.title,
            subtitle = "${album.artist} • ${formatSongCount(songsCount)}",
            collapseFraction = collapseFraction,
            headerHeight = headerHeight,
            onBackClick = onBackPressed,
            containerColor = surfaceColor.copy(alpha = containerAlpha * solidAlpha),
            collapsedTitleStartPadding = 68.dp,
            expandedTitleStartPadding = 24.dp,
            collapsedTitleEndPadding = titleEndPadding,
            expandedTitleEndPadding = titleEndPadding,
            containerHeightRange = 112.dp to 56.dp,
            titleStyle = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = RoundedSans,
                fontWeight = FontWeight.SemiBold,
                textGeometricTransform = TextGeometricTransform(scaleX = 1.08f)
            ),
            titleScaleRange = 1f to 1f,
            titleFontSizeRange = 30.sp to 18.sp,
            maxLines = 1,
            collapsedSubtitleMaxLines = 1,
            expandedSubtitleMaxLines = 1,
            contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha),
            subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = subtitleAlpha),
            fadeSubtitleOnCollapse = false,
            marqueeCollapsedTitle = true
        )
    }
}

@Composable
private fun CollapsingAlbumTopBar(
    album: Album,
    songsCount: Int,
    collapseFraction: Float,
    headerHeight: Dp,
    headerImageRequestSize: Size,
    onHeaderArtworkState: ((AsyncImagePainter.State) -> Unit)? = null,
    onBackPressed: () -> Unit,
    onPlayClick: () -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val statusBarColor =
        if (LocalMultiboxDarkTheme.current) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.4f)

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

    val titleScale = 1f + (0.75f - 1f) * collapseFraction
    val titlePaddingStart = lerp(24.dp, 58.dp, collapseFraction)
    val titleMaxLines = if (collapseFraction < 0.5f) 2 else 1
    val titleVerticalBias = 1f + (-1f - 1f) * collapseFraction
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
                SmartImage(
                    model = album.albumArtUriString,
                    contentDescription = stringResource(Res.string.album_cover_for, album.title),
                    contentScale = ContentScale.Crop,
                    targetSize = headerImageRequestSize,
                    crossfadeDurationMillis = 0,
                    alpha = headerContentAlpha,
                    onState = onHeaderArtworkState,
                    modifier = Modifier.fillMaxSize()
                )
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
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 4.dp),
                    onClick = onBackPressed,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    SymbolIcon(MaterialSymbols.ArrowBack, contentDescription = stringResource(Res.string.auth_cd_back))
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
                            text = album.title,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 26.sp,
                                textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = titleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                Res.string.album_detail_meta_line,
                                album.artist,
                                formatSongCount(songsCount)
                            ),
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
private fun AlbumAudioTraitBadgesRow(
    appleAlbum: AppleMusicAlbumSummary,
    modifier: Modifier = Modifier
) {
    val badges = remember(appleAlbum) {
        buildList {
            if ("spatial" in appleAlbum.audioTraits || "atmos" in appleAlbum.audioTraits) {
                add("Dolby Atmos" to MaterialSymbols.SpatialAudio)
            }
            if ("lossless" in appleAlbum.audioTraits) {
                add("Lossless" to MaterialSymbols.HighQuality)
            }
            if ("hi-res-lossless" in appleAlbum.audioTraits) {
                add("Hi-Res Lossless" to MaterialSymbols.HighQuality)
            }
            if (appleAlbum.isMasteredForItunes) {
                add("Apple Digital Master" to MaterialSymbols.CheckCircle)
            }
            if (appleAlbum.contentRating.equals("explicit", ignoreCase = true)) {
                add("Explicit" to null)
            }
        }
    }
    if (badges.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        badges.forEach { (label, symbol) ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (symbol != null) {
                        SymbolIcon(
                            symbol = symbol,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumOfflineAndPreviewCard(
    uiState: AlbumDetailUiState,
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
                        text = "Apple Music Preview",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Tracks from this album are not in your library yet.",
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
                            allDownloaded -> "Available offline"
                            uiState.downloadedCount > 0 -> "${uiState.downloadedCount} of $totalTelegram downloaded"
                            else -> "Offline downloads"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val remaining = (totalTelegram - uiState.downloadedCount).coerceAtLeast(0)
                    Text(
                        text = when {
                            allDownloaded -> "All $totalTelegram owned tracks saved locally"
                            isDownloading -> "Saving to offline cache"
                            else -> "$remaining owned track${if (remaining == 1) "" else "s"} ready to save offline"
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
                                    modifier = Modifier.size(18.dp)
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
                                text = { Text("Download remaining tracks") },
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
private fun ExpandableEditorialNotesCard(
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
                    text = "About This Album",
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
private fun AppleUnownedAlbumTrackRow(
    entry: AlbumTrackEntry,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHighlighted = entry.isHighlighted
    val containerColor = if (isHighlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderModifier = if (isHighlighted) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = shape
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(borderModifier)
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = entry.trackNumber.takeIf { it > 0 }?.toString()?.padStart(2, '0') ?: "--",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (isHighlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
                modifier = Modifier.width(26.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                        color = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.contentRating.equals("explicit", ignoreCase = true)) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "E",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                val supportingParts = listOfNotNull(
                    entry.artistName.takeIf { it.isNotBlank() },
                    entry.durationMs.takeIf { it > 0L }?.let { formatDuration(it) }
                ).joinToString(" · ")
                if (supportingParts.isNotBlank()) {
                    Text(
                        text = supportingParts,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = if (isHighlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.CloudOff,
                        contentDescription = null,
                        tint = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isHighlighted) "Not playable yet" else "Not in library",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumColophonFooter(
    appleAlbum: AppleMusicAlbumSummary,
    trackCount: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val summaryParts = listOfNotNull(
            appleAlbum.releaseDate?.takeIf { it.isNotBlank() },
            trackCount.takeIf { it > 0 }?.let { "$it songs" },
            appleAlbum.recordLabel?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (summaryParts.isNotBlank()) {
            Text(
                text = summaryParts,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        appleAlbum.copyright?.takeIf { it.isNotBlank() }?.let { copy ->
            Text(
                text = copy,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

private data class AlbumWorkGroup(
    val workName: String?,
    val composerName: String?,
    val movementCount: Int?,
    val entries: List<AlbumTrackEntry>
)

private fun groupAlbumDiscByWork(entries: List<AlbumTrackEntry>): List<AlbumWorkGroup> {
    if (entries.isEmpty()) return emptyList()
    val groups = mutableListOf<AlbumWorkGroup>()
    var currentWork: String? = null
    var currentComposer: String? = null
    var currentCount: Int? = null
    val bucket = mutableListOf<AlbumTrackEntry>()

    fun flush() {
        if (bucket.isNotEmpty()) {
            groups += AlbumWorkGroup(
                workName = currentWork,
                composerName = currentComposer,
                movementCount = currentCount,
                entries = bucket.toList()
            )
            bucket.clear()
        }
    }

    entries.forEach { entry ->
        val normalizedWork = entry.workName?.trim()?.takeIf { it.isNotEmpty() }
        if (bucket.isNotEmpty() && normalizedWork != currentWork) {
            flush()
        }
        if (bucket.isEmpty()) {
            currentWork = normalizedWork
            currentComposer = entry.composerName
            currentCount = entry.movementCount
        }
        bucket += entry
    }
    flush()
    return groups
}
