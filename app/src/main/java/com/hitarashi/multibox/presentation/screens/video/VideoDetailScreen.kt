@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.hitarashi.multibox.presentation.components.MultiboxSnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Reefin-aligned Detail Screen wrapped in dynamic Material You colors extracted from the Show/Anime artwork.
 */
@Composable
fun VideoDetailScreen(
    onBackClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onHomeClick: () -> Unit = onBackClick,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
    onOpenSeason: (titleKey: String, seasonNumber: Int, highlightKey: String?) -> Unit = { _, _, _ -> },
    onOpenEpisode: (titleKey: String, episodeKey: String) -> Unit = { _, _ -> },
    onOpenPerson: (MediaCreditPerson) -> Unit = {},
    viewModel: VideoDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showColorSchemePair by viewModel.showColorScheme.collectAsStateWithLifecycle()
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val baseScheme = MaterialTheme.colorScheme
    val dynamicScheme = remember(showColorSchemePair, isDarkTheme, baseScheme) {
        showColorSchemePair?.let { if (isDarkTheme) it.dark else it.light } ?: baseScheme
    }

    MaterialTheme(colorScheme = dynamicScheme) {
        val context = LocalContext.current
        val media = uiState.media
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var downloadFocusEpisode by remember { mutableStateOf<MediaEpisodeGroup?>(null) }
        var showDownloadSheet by remember { mutableStateOf(false) }
        var showArtworkSheet by remember { mutableStateOf(false) }
        var selectedExtraCategory by remember(uiState.selectedSeason) {
            mutableStateOf<MediaExtraCategory?>(null)
        }
        val movieExtras = remember(media?.extras, uiState.isMovie) {
            if (uiState.isMovie) media?.extras.orEmpty() else emptyList()
        }
        val extrasCategories = remember(movieExtras) {
            movieExtras
                .map { MediaExtraCategory.fromWire(it.episode.extraCategory) ?: MediaExtraCategory.OTHER }
                .distinct()
        }
        val filteredMovieExtras = remember(movieExtras, selectedExtraCategory) {
            val activeCat = selectedExtraCategory
            if (activeCat == null) movieExtras
            else movieExtras.filter {
                (MediaExtraCategory.fromWire(it.episode.extraCategory) ?: MediaExtraCategory.OTHER) == activeCat
            }
        }

        LaunchedEffect(uiState.statusMessage) {
            val msg = uiState.statusMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                viewModel.dismissStatusMessage()
            }
        }

        Scaffold(
            snackbarHost = { MultiboxSnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (media == null) {
                    EpisodicDetailSkeleton(modifier = Modifier.fillMaxSize())
                    EpisodicDetailTopBar(
                        onBackClick = onBackClick,
                        onChangeArtworkClick = { showArtworkSheet = true }
                    )
                } else {
                    val primaryEp = uiState.primaryEpisode
                    val primaryProg = primaryEp?.progress
                    val durationMs = primaryProg?.durationMs?.takeIf { it > 0L }
                        ?: ((primaryEp?.episode?.runtimeMinutes ?: 0) * 60_000L)
                    val resumePosMs = primaryProg?.positionMs ?: 0L
                    val minutesLeft = if (durationMs > resumePosMs && resumePosMs > 0L) {
                        (durationMs - resumePosMs) / 60_000L
                    } else null
                    val hasResume = resumePosMs > 60_000L && primaryProg?.isWatched != true
                    val listState = rememberLazyListState()
                    val pullToRefreshState = rememberPullToRefreshState()

                    LaunchedEffect(uiState.highlightedEpisodeKey, media.episodes, media.extras, uiState.isMovie) {
                        val targetKey = uiState.highlightedEpisodeKey ?: return@LaunchedEffect
                        if (!uiState.isMovie) {
                            val targetEp = (media.episodes + media.extras)
                                .firstOrNull { it.episode.episodeKey == targetKey }
                            if (targetEp != null) {
                                viewModel.clearHighlightedEpisode()
                                onOpenSeason(media.title.titleKey, targetEp.episode.seasonNumber, targetKey)
                            }
                        }
                    }
                    val heroScrollUpPx by remember {
                        derivedStateOf {
                            if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            } else {
                                Float.MAX_VALUE
                            }
                        }
                    }
                    val pullFraction = pullToRefreshState.distanceFraction.coerceAtLeast(0f)
                    val bgColor = MaterialTheme.colorScheme.background
                    val heroPullScrimBrush = remember(bgColor) {
                        episodicHeroPullRevealBrush(bgColor)
                    }

                    ExpressivePullToRefreshBox(
                        isRefreshing = uiState.isRefreshingMetadata,
                        onRefresh = { viewModel.refreshMetadata() },
                        respectStatusBarInset = true,
                        backdropColor = Color.Transparent,
                        backdropBrush = heroPullScrimBrush,
                        state = pullToRefreshState,
                        pinnedBackdrop = { offsetPx, pullFrac ->
                            EpisodicPinnedHeroBackdrop(
                                artworkUrl = media.title.bannerUrl
                                    ?: media.title.backdropUrl
                                    ?: media.title.posterUrl,
                                baseHeight = 310.dp,
                                pullOffsetPx = offsetPx,
                                pullFraction = pullFrac,
                                scrollUpPx = heroScrollUpPx
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 36.dp + navBottom),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                        item(key = "reefin_hero_header") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(310.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .padding(bottom = 4.dp)
                                ) {
                                    val logoUrl = media.title.logoUrl
                                    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
                                    if (!logoUrl.isNullOrBlank() && !logoFailed) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(logoUrl).crossfade(true).build(),
                                            contentDescription = media.title.title,
                                            contentScale = ContentScale.Fit,
                                            onError = { logoFailed = true },
                                            modifier = Modifier
                                                .height(74.dp)
                                                .fillMaxWidth(0.76f)
                                        )
                                    } else {
                                        Text(
                                            text = media.title.title,
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    media.title.originalTitle?.takeIf { it != media.title.title }?.let { orig ->
                                        Text(
                                            text = orig,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (media.genres.isNotEmpty()) {
                                        Text(
                                            text = media.genres.take(4).joinToString(" · "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val airRange = remember(
                                        media.title.releaseYear,
                                        media.title.endYear,
                                        media.title.status,
                                        media.title.mediaType,
                                        media.episodes
                                    ) {
                                        formatAirYearRange(
                                            startYear = media.title.releaseYear,
                                            endYear = media.title.endYear,
                                            status = media.title.status,
                                            isMovie = media.title.mediaType == "movie",
                                            maxEpisodeYear = media.episodes
                                                .filter { it.episode.seasonNumber > 0 }
                                                .mapNotNull { it.episode.airDate?.take(4)?.toIntOrNull() }
                                                .maxOrNull()
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        media.title.rating?.let { rating ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Star,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFFD54F),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    text = "%.1f".format(rating),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        airRange?.let { range ->
                                            Text(
                                                text = range,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "reefin_actions") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (uiState.isAvailableInLibrary) {
                                    ReefinQuickActionsBar(
                                        actions = listOf(
                                            ReefinActionSpec(
                                                icon = Icons.Rounded.Check,
                                                label = if (primaryProg?.isWatched == true) "Watched" else "Watched it?",
                                                active = primaryProg?.isWatched == true,
                                                onClick = { primaryEp?.let { viewModel.toggleWatched(it) } }
                                            ),
                                            ReefinActionSpec(
                                                icon = if (media.title.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                label = "Favorite",
                                                active = media.title.isFavorite,
                                                onClick = { viewModel.toggleTitleFavorite() }
                                            ),
                                            ReefinActionSpec(
                                                icon = if (media.title.isWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                label = "Watchlist",
                                                active = media.title.isWatchlist,
                                                onClick = { viewModel.toggleTitleWatchlist() }
                                            ),
                                            ReefinActionSpec(
                                                icon = Icons.Rounded.Download,
                                                label = "Download",
                                                active = media.episodes.any { VideoDownloadManager.isEpisodeDownloaded(it) },
                                                onClick = {
                                                    downloadFocusEpisode = primaryEp
                                                    showDownloadSheet = true
                                                }
                                            )
                                        )
                                    )

                                    val primaryEpLabel = primaryEp?.let {
                                        val ep = it.episode
                                        if (uiState.isMovie) {
                                            val cutTitle = ep.episodeTitle?.takeIf { title ->
                                                media.episodes.size > 1 && title.isNotBlank()
                                            }
                                            when {
                                                hasResume && cutTitle != null -> "Resume · $cutTitle"
                                                cutTitle != null -> "Watch · $cutTitle"
                                                hasResume -> "Resume Movie"
                                                else -> "Watch Movie"
                                            }
                                        } else if (hasResume) {
                                            "Resume S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
                                        } else {
                                            "Watch S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
                                        }
                                    } ?: "No stream linked"

                                    val primarySubLabel = uiState.primaryBundle?.let { bundle ->
                                        VideoCatalogRepository.formatWatchCtaSubtitle(
                                            bundle = bundle,
                                            runtimeMinutes = primaryEp?.episode?.runtimeMinutes,
                                            remainingMinutes = minutesLeft,
                                            hasResume = hasResume
                                        )
                                    }

                                    ReefinPillCtaButton(
                                        label = primaryEpLabel,
                                        subtitle = primarySubLabel,
                                        enabled = uiState.primaryBundle != null,
                                        onClick = {
                                            primaryEp?.let { onPlayEpisode(media.title.titleKey, it.episode.episodeKey) }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                media.title.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                                    EpisodicOverviewBox(text = overview, maxCollapsedLines = 3)
                                }

                                if (uiState.isAvailableInLibrary && uiState.isMovie && primaryEp != null) {
                                    EpisodicTrackSelectorsSection(
                                        episode = primaryEp,
                                        bundle = uiState.primaryBundle,
                                        onSelectVideoQuality = { viewModel.selectVideoQuality(primaryEp, it) },
                                        onSelectAudioLang = { viewModel.selectAudioLang(primaryEp, it) },
                                        onSelectSubLang = { viewModel.selectSubLang(primaryEp, it) }
                                    )
                                }
                            }
                        }

                        if (!uiState.isAvailableInLibrary) {
                            item(key = "video_not_available_yet") {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val countPrefix = if (!uiState.isMovie) {
                                        media.title.totalEpisodes?.takeIf { it > 0 }?.let { "$it Episodes · " }.orEmpty()
                                    } else ""
                                    Text(
                                        text = "${countPrefix}Not available yet",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold
                                    )
                                    EpisodicNotAvailableCard(
                                        message = "This title isn't in your library yet. Refresh library to check again.",
                                        isRefreshing = uiState.isRefreshingMetadata,
                                        onRefreshClick = { viewModel.refreshMetadata() }
                                    )
                                }
                            }
                        }

                        if (!uiState.isMovie && uiState.seasonSummaries.isNotEmpty()) {
                            item(key = "reefin_seasons_section") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Seasons",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val seasonHeaderStatus = when {
                                            !uiState.isAvailableInLibrary ->
                                                "${uiState.seasonSummaries.size} ${if (uiState.seasonSummaries.size == 1) "Season" else "Seasons"}"
                                            uiState.missingEpisodesTotal > 0 -> {
                                                val n = uiState.missingEpisodesTotal
                                                "$n missing episode${if (n == 1) "" else "s"}"
                                            }
                                            uiState.missingSeasonCount > 0 -> {
                                                val n = uiState.missingSeasonCount
                                                "$n missing season${if (n == 1) "" else "s"}"
                                            }
                                            else -> "${uiState.seasonSummaries.size} ${if (uiState.seasonSummaries.size == 1) "Season" else "Seasons"}"
                                        }
                                        val showMissingWarningColor = uiState.isAvailableInLibrary &&
                                            (uiState.missingEpisodesTotal > 0 || uiState.missingSeasonCount > 0)
                                        Text(
                                            text = seasonHeaderStatus,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            color = if (showMissingWarningColor) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(
                                            items = uiState.seasonSummaries,
                                            key = { "season_${it.seasonNumber}" }
                                        ) { season ->
                                            EpisodicSeasonPosterCard(
                                                season = season,
                                                onClick = {
                                                    onOpenSeason(media.title.titleKey, season.seasonNumber, null)
                                                },
                                                modifier = Modifier.width(136.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isAvailableInLibrary && uiState.isMovie && media.episodes.size > 1) {
                            item(key = "reefin_movie_cuts_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Editions & Cuts",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${media.episodes.size} versions",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(media.episodes, key = { it.episode.episodeKey }) { cutGroup ->
                                val cutItem = if (cutGroup.episode.stillUrl.isNullOrBlank()) {
                                    cutGroup.copy(
                                        episode = cutGroup.episode.copy(
                                            stillUrl = media.title.backdropUrl ?: media.title.posterUrl
                                        )
                                    )
                                } else {
                                    cutGroup
                                }
                                EpisodicEpisodeRow(
                                    episode = cutItem,
                                    isDownloaded = VideoDownloadManager.isEpisodeDownloaded(cutGroup),
                                    downloadProgress = VideoDownloadManager.episodeDownloadProgress(
                                        cutGroup,
                                        uiState.downloadStates
                                    ),
                                    isHighlighted = cutGroup.episode.episodeKey == uiState.highlightedEpisodeKey,
                                    onEpisodeClick = {
                                        viewModel.clearHighlightedEpisode()
                                        onPlayEpisode(media.title.titleKey, cutGroup.episode.episodeKey)
                                    },
                                    onToggleWatched = { viewModel.toggleWatched(cutGroup) },
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        if (uiState.isAvailableInLibrary && uiState.isMovie && movieExtras.isNotEmpty()) {
                            item(key = "reefin_extras_header") {
                                EpisodicExtrasSectionHeader(
                                    totalCount = movieExtras.size,
                                    categories = extrasCategories,
                                    selectedCategory = selectedExtraCategory,
                                    onSelectCategory = { selectedExtraCategory = it }
                                )
                            }
                            items(filteredMovieExtras, key = { it.episode.episodeKey }) { extra ->
                                EpisodicExtraRow(
                                    extra = extra,
                                    fallbackArtworkUrl = media.title.backdropUrl ?: media.title.thumbUrl,
                                    isDownloaded = VideoDownloadManager.isEpisodeDownloaded(extra),
                                    downloadProgress = VideoDownloadManager.episodeDownloadProgress(
                                        extra,
                                        uiState.downloadStates
                                    ),
                                    isHighlighted = extra.episode.episodeKey == uiState.highlightedEpisodeKey,
                                    onClick = {
                                        viewModel.clearHighlightedEpisode()
                                        onOpenEpisode(media.title.titleKey, extra.episode.episodeKey)
                                    },
                                    onPlayClick = {
                                        viewModel.clearHighlightedEpisode()
                                        onPlayEpisode(media.title.titleKey, extra.episode.episodeKey)
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        item(key = "reefin_footer_ratings") {
                            EpisodicProviderRatingsSection(
                                title = media.title,
                                providerRatings = media.providerRatings,
                                fallbackScore = media.title.rating
                            )
                        }

                        if (uiState.isLoadingCredits || uiState.credits?.isEmpty == false) {
                            item(key = "reefin_credits_section") {
                                EpisodicCreditsRailsSection(
                                    credits = uiState.credits,
                                    isLoading = uiState.isLoadingCredits,
                                    onPersonClick = onOpenPerson
                                )
                            }
                        }
                    }

                            EpisodicDetailTopBar(
                                onBackClick = onBackClick,
                                onChangeArtworkClick = if (uiState.isAvailableInLibrary) {
                                    { showArtworkSheet = true }
                                } else {
                                    null
                                },
                                scrimAlpha = (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }
        }

        val currentMedia = uiState.media
        if (currentMedia != null && uiState.isAvailableInLibrary) {
            EpisodicMediaDialogsAndSheets(
                currentMedia = currentMedia,
                uiState = uiState,
                viewModel = viewModel,
                downloadFocusEpisode = downloadFocusEpisode,
                showDownloadSheet = showDownloadSheet,
                showArtworkSheet = showArtworkSheet,
                onDismissDownloadSheet = { showDownloadSheet = false },
                onDismissArtworkSheet = { showArtworkSheet = false }
            )
        }
    }
}

private fun formatAirYearRange(
    startYear: Int?,
    endYear: Int?,
    status: String?,
    isMovie: Boolean,
    maxEpisodeYear: Int?
): String? {
    val start = startYear ?: return null
    if (isMovie) return start.toString()
    val ongoing = status.equals("RELEASING", ignoreCase = true) ||
        status.equals("continuing", ignoreCase = true) ||
        status.equals("returning series", ignoreCase = true) ||
        status.equals("in production", ignoreCase = true) ||
        status.equals("Running", ignoreCase = true)
    if (ongoing) return "$start–Present"
    val resolvedEnd = listOfNotNull(endYear, maxEpisodeYear).maxOrNull()
    return if (resolvedEnd != null && resolvedEnd > start) "$start–$resolvedEnd" else start.toString()
}
