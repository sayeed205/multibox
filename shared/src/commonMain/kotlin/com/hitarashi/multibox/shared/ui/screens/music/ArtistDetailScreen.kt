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
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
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
import com.hitarashi.multibox.core.model.applemusic.AppleMusicArtistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.shared.ui.components.DetailHeroFloatingLayer
import com.hitarashi.multibox.shared.ui.components.DetailHeroHeaderOverlap
import com.hitarashi.multibox.shared.ui.components.DetailHeroMenuAction
import com.hitarashi.multibox.shared.ui.components.DetailHeroPinnedActionsHeight
import com.hitarashi.multibox.shared.ui.components.EnhancedSongListItem
import com.hitarashi.multibox.shared.ui.components.ExpressiveDropdownMenu
import com.hitarashi.multibox.shared.ui.components.ExpressiveScrollBar
import com.hitarashi.multibox.shared.ui.components.HeroPlayState
import com.hitarashi.multibox.shared.ui.components.MediaDetailHero
import com.hitarashi.multibox.shared.ui.components.OfflineModeFilterBanner
import com.hitarashi.multibox.shared.ui.components.PlaylistBottomSheet
import com.hitarashi.multibox.shared.ui.components.RecentlyPlayedSongOptionsSheet
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.detailHeaderOverlayBrush
import com.hitarashi.multibox.shared.ui.components.rememberDetailHeroDock
import com.hitarashi.multibox.shared.ui.components.rememberOpenFilePickerLauncher
import com.hitarashi.multibox.shared.ui.components.rememberSongCollectionMenuActions
import com.hitarashi.multibox.shared.ui.components.rememberSwipeToQueue
import com.hitarashi.multibox.shared.ui.components.resolveDetailHeroHeaderMaxHeight
import com.hitarashi.multibox.shared.ui.components.resolveNavBarOccupiedHeight
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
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
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cd_shuffle_play_album
import multibox.shared.generated.resources.detail_hero_album_count_many
import multibox.shared.generated.resources.detail_hero_album_count_one
import multibox.shared.generated.resources.library_retry
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val UseSharedArtistTopBarProbe = true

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
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    val lazyListState = rememberLazyListState()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = MiniPlayerHeight + systemNavBarInset + 8.dp
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    var showArtistPlaylistSheet by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val containerWidthPx = containerSize.width
    val containerHeightDp = with(density) { containerSize.height.toDp() }
    val coroutineScope = rememberCoroutineScope()
    val bridge = rememberPlatformAppBridge()
    val uriHandler = LocalUriHandler.current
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
    val maxTopBarHeight = resolveDetailHeroHeaderMaxHeight(containerHeightDp, minTopBarHeight)

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val headerImageRequestSize = remember(containerWidthPx, maxTopBarHeightPx) {
        val artworkSidePx = maxOf(containerWidthPx, maxTopBarHeightPx.roundToInt()).coerceAtLeast(1)
        Size(width = artworkSidePx, height = artworkSidePx)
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
                        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

                        val heroOverlapPx = with(density) { DetailHeroHeaderOverlap.toPx() }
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
                        val artistMenuActions = rememberSongCollectionMenuActions(
                            onAddToPlaylist = { showArtistPlaylistSheet = true },
                            onPlayNext = { if (songs.isNotEmpty()) playerViewModel.addSelectedAsNext(songs) },
                            onAddToQueue = { if (songs.isNotEmpty()) playerViewModel.addSelectedToQueue(songs) }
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
                        val appleDetail = uiState.appleArtistDetail
                        val albumCount = remember(uiState.albumSections, appleDetail) {
                            val localCount = uiState.albumSections.count { it.songs.isNotEmpty() }
                            if (localCount > 0) localCount else appleDetail?.fullAlbums?.size ?: 0
                        }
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

                        val isScrollbarEnabled = LocalShowScrollbar.current
                        val showScrollBar by remember(isScrollbarEnabled) {
                            derivedStateOf {
                                isScrollbarEnabled &&
                                    collapseFraction > 0.95f &&
                                    (lazyListState.canScrollForward || lazyListState.canScrollBackward)
                            }
                        }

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
                                bottom = listBottomPadding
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
                            if (uiState.isPreviewOnly) {
                                item(key = "artist_preview_banner", contentType = "artist_preview") {
                                    ArtistPreviewBanner(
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
                            if (offlineModeEnabled && hiddenOfflineCount > 0) {
                                item(key = "offline_mode_filter_banner") {
                                    OfflineModeFilterBanner(
                                        hiddenCount = hiddenOfflineCount,
                                        visibleCount = songs.size,
                                        onDisableOfflineMode = { playerViewModel.setOfflineModeEnabled(false) },
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                            val topSongs = appleDetail?.topSongs.orEmpty().take(5)
                            if (topSongs.isNotEmpty()) {
                                item(key = "artist_top_songs", contentType = "artist_top_songs") {
                                    val ownedSongsById = remember(allSongs) { allSongs.associateBy { it.id.toLongOrNull() } }
                                    val playableTopSongs = remember(topSongs, ownedSongsById, uiState.ownedTrackToSongId) {
                                        topSongs.mapNotNull { track ->
                                            uiState.ownedTrackToSongId[track.trackId]?.let { ownedSongsById[it] }
                                        }
                                    }
                                    val topSongsSourceName = "${artist.name} · Top Songs"
                                    ArtistAppleTopSongsSection(
                                        topSongs = topSongs,
                                        ownedSongsById = ownedSongsById,
                                        ownedTrackToSongId = uiState.ownedTrackToSongId,
                                        currentSongId = stablePlayerState.currentSong?.id,
                                        isPlaying = stablePlayerState.isPlaying,
                                        onPlayOwnedSong = { song ->
                                            playerViewModel.showAndPlaySong(
                                                song = song,
                                                queue = playableTopSongs.ifEmpty { songs.ifEmpty { listOf(song) } },
                                                sourceName = topSongsSourceName
                                            )
                                        },
                                        onSwipeToQueue = swipeToQueue,
                                        onMoreOptionsOwnedSong = { song ->
                                            playerViewModel.selectSongForInfo(song)
                                            showSongInfoBottomSheet = true
                                        },
                                        onShareTrack = { track ->
                                            val shareUrl = track.url?.takeIf { it.isNotBlank() }
                                                ?: "https://music.apple.com/${track.storefront}/song/${track.trackId}"
                                            bridge.shareText(
                                                title = "${track.title} - ${track.artistName}",
                                                text = shareUrl
                                            )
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
                            val openAppleAlbum: (AppleMusicAlbumSummary) -> Unit = { summary ->
                                onOpenAlbum(
                                    "${AppleCatalogRepository.APPLE_ROUTE_PREFIX}${summary.albumId}",
                                    null
                                )
                            }
                            val albumSectionsFromApple = listOf(
                                "artist_essential_albums" to ("Essential Albums" to appleDetail?.essentialAlbums.orEmpty()),
                                "artist_full_albums" to ("Albums" to appleDetail?.fullAlbums.orEmpty()),
                                "artist_singles_eps" to ("Singles & EPs" to appleDetail?.singlesAndEps.orEmpty())
                            )
                            albumSectionsFromApple.forEach { (sectionKey, titleAndItems) ->
                                val (sectionTitle, sectionAlbums) = titleAndItems
                                if (sectionAlbums.isNotEmpty()) {
                                    item(key = sectionKey, contentType = "artist_album_carousel") {
                                        ArtistAlbumCarouselSection(
                                            title = sectionTitle,
                                            albums = sectionAlbums,
                                            ownedAlbumIds = uiState.ownedAlbumIds,
                                            onAlbumClick = openAppleAlbum,
                                            modifier = Modifier.padding(bottom = 20.dp)
                                        )
                                    }
                                }
                            }

                            val artistPlaylists = appleDetail?.playlists.orEmpty()
                            if (artistPlaylists.isNotEmpty()) {
                                item(key = "artist_playlists", contentType = "artist_playlist_carousel") {
                                    ArtistPlaylistsCarouselSection(
                                        title = "Playlists",
                                        playlists = artistPlaylists,
                                        onPlaylistClick = { playlist ->
                                            val playlistUrl = playlist.url?.takeIf { it.isNotBlank() }
                                                ?: "https://music.apple.com/${playlist.storefront}/playlist/${playlist.playlistId}"
                                            runCatching { uriHandler.openUri(playlistUrl) }
                                        },
                                        modifier = Modifier.padding(bottom = 20.dp)
                                    )
                                }
                            }

                            val secondaryAlbumSections = listOf(
                                "artist_live_albums" to ("Live Albums" to appleDetail?.liveAlbums.orEmpty()),
                                "artist_compilations" to ("Compilations" to appleDetail?.compilations.orEmpty()),
                                "artist_appears_on" to ("Appears On" to appleDetail?.appearsOnAlbums.orEmpty())
                            )
                            secondaryAlbumSections.forEach { (sectionKey, titleAndItems) ->
                                val (sectionTitle, sectionAlbums) = titleAndItems
                                if (sectionAlbums.isNotEmpty()) {
                                    item(key = sectionKey, contentType = "artist_album_carousel") {
                                        ArtistAlbumCarouselSection(
                                            title = sectionTitle,
                                            albums = sectionAlbums,
                                            ownedAlbumIds = uiState.ownedAlbumIds,
                                            onAlbumClick = openAppleAlbum,
                                            modifier = Modifier.padding(bottom = 20.dp)
                                        )
                                    }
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
                                        bottom = listBottomPadding
                                    )
                            )
                        }

                        val onShareArtistAction: () -> Unit = remember(artist.name, appleDetail, bridge) {
                            {
                                val shareUrl = appleDetail?.artist?.url?.takeIf { it.isNotBlank() }
                                    ?: appleDetail?.artist?.let { meta ->
                                        "https://music.apple.com/${meta.storefront}/artist/${meta.artistId}"
                                    }
                                    ?: artist.name
                                bridge.shareText(title = artist.name, text = shareUrl)
                            }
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
                                onBackPressed = onBack,
                                onShareArtist = onShareArtistAction,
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
                                onBackPressed = onBack,
                                onPlayClick = {
                                    if (songs.isNotEmpty()) {
                                        playerViewModel.playSongsShuffled(songs, artist.name, startAtZero = true)
                                    }
                                },
                                onShareArtist = onShareArtistAction,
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
        detailHeaderOverlayBrush(surfaceColor, expandedContentAlpha)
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
    onShareArtist: () -> Unit,
    onChangeImage: () -> Unit,
    onClearCustomImage: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }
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
                        onClick = { showMoreMenu = true },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.MoreVert,
                            contentDescription = "More artist actions"
                        )
                    }

                    ExpressiveDropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        actions = artistMoreMenuActions(
                            hasCustomImage = hasCustomImage,
                            onShareArtist = onShareArtist,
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
    onShareArtist: () -> Unit,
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
                    var showMoreMenu by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 12.dp, top = 4.dp)
                            .graphicsLayer { alpha = 1f - (collapseFraction * 4).coerceAtMost(1f) }
                    ) {
                        SmallFloatingActionButton(
                            onClick = { showMoreMenu = true },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.MoreVert,
                                contentDescription = "More artist actions"
                            )
                        }
                        ExpressiveDropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            actions = artistMoreMenuActions(
                                hasCustomImage = hasCustomImage,
                                onShareArtist = onShareArtist,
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
private fun artistMoreMenuActions(
    hasCustomImage: Boolean,
    onShareArtist: () -> Unit,
    onChangeImage: () -> Unit,
    onClearCustomImage: () -> Unit
): ImmutableList<DetailHeroMenuAction> {
    val changeLabel = "Change artist image"
    val removeLabel = "Remove custom image"
    return remember(hasCustomImage, onShareArtist, onChangeImage, onClearCustomImage, changeLabel, removeLabel) {
        buildList {
            add(
                DetailHeroMenuAction(
                    label = "Share artist",
                    symbol = MaterialSymbols.Share,
                    onClick = onShareArtist
                )
            )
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
private fun ArtistPreviewBanner(
    modifier: Modifier = Modifier
) {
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
}

@Composable
private fun ArtistBioCard(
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            SymbolIcon(
                symbol = if (expanded) MaterialSymbols.ExpandLess else MaterialSymbols.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
    currentSongId: String?,
    isPlaying: Boolean,
    onPlayOwnedSong: (Song) -> Unit,
    onSwipeToQueue: ((Song) -> Unit)?,
    onMoreOptionsOwnedSong: (Song) -> Unit,
    onShareTrack: (AppleMusicTrackMetadata) -> Unit,
    onOpenUnownedAlbum: (AppleMusicTrackMetadata) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Top Songs",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
        )
        topSongs.forEachIndexed { index, track ->
            val ownedSong = ownedTrackToSongId[track.trackId]?.let { ownedSongsById[it] }
            val shape = getSegmentedItemShape(index, topSongs.size)
            if (ownedSong != null) {
                EnhancedSongListItem(
                    song = ownedSong,
                    customShape = shape,
                    isCurrentSong = currentSongId == ownedSong.id,
                    isPlaying = isPlaying && currentSongId == ownedSong.id,
                    onClick = { onPlayOwnedSong(ownedSong) },
                    onSwipeToQueue = onSwipeToQueue?.let { { it(ownedSong) } },
                    onMoreOptionsClick = onMoreOptionsOwnedSong
                )
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable { onOpenUnownedAlbum(track) },
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SmartImage(
                            model = track.artworkUrl(300),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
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
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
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
                        var unownedMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(
                                onClick = { unownedMenuExpanded = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.MoreVert,
                                    contentDescription = "More options for ${track.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = 20.dp
                                )
                            }
                            DropdownMenu(
                                expanded = unownedMenuExpanded,
                                onDismissRequest = { unownedMenuExpanded = false }
                            ) {
                                if (!track.albumCatalogId.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Go to album") },
                                        leadingIcon = {
                                            SymbolIcon(MaterialSymbols.Album, contentDescription = null)
                                        },
                                        onClick = {
                                            unownedMenuExpanded = false
                                            onOpenUnownedAlbum(track)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = {
                                        SymbolIcon(MaterialSymbols.Share, contentDescription = null)
                                    },
                                    onClick = {
                                        unownedMenuExpanded = false
                                        onShareTrack(track)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAlbumCarouselSection(
    title: String,
    albums: List<AppleMusicAlbumSummary>,
    ownedAlbumIds: Set<String>,
    onAlbumClick: (AppleMusicAlbumSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    if (albums.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(
                items = albums,
                key = { "${title}_${it.albumId}" }
            ) { album ->
                val isOwned = album.albumId in ownedAlbumIds
                ArtistCatalogMediaCard(
                    artworkUrl = album.artworkUrl(500),
                    title = album.title,
                    subtitle = album.releaseDate?.take(4)?.takeIf { it.isNotBlank() } ?: album.artistName,
                    badgeText = if (isOwned) "In Library" else "Preview",
                    badgeHighlighted = isOwned,
                    onClick = { onAlbumClick(album) }
                )
            }
        }
    }
}

@Composable
private fun ArtistPlaylistsCarouselSection(
    title: String,
    playlists: List<AppleMusicPlaylistSummary>,
    onPlaylistClick: (AppleMusicPlaylistSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    if (playlists.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(
                items = playlists,
                key = { it.playlistId }
            ) { playlist ->
                ArtistCatalogMediaCard(
                    artworkUrl = playlist.artworkUrl(500),
                    title = playlist.name,
                    subtitle = playlist.curatorName ?: "Apple Music",
                    badgeText = null,
                    badgeHighlighted = false,
                    onClick = { onPlaylistClick(playlist) }
                )
            }
        }
    }
}

@Composable
private fun ArtistCatalogMediaCard(
    artworkUrl: String?,
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeHighlighted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                SmartImage(
                    model = artworkUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = if (badgeHighlighted) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (badgeHighlighted) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
