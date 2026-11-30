@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme

/**
 * Reefin-aligned Detail Screen wrapped in dynamic Material You colors extracted from the Show/Anime artwork.
 */
@Composable
fun VideoDetailScreen(
    onBackClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onHomeClick: () -> Unit = onBackClick,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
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
        var detailEpisode by remember { mutableStateOf<MediaEpisodeGroup?>(null) }
        var downloadFocusEpisode by remember { mutableStateOf<MediaEpisodeGroup?>(null) }
        var showDownloadSheet by remember { mutableStateOf(false) }
        var showArtworkSheet by remember { mutableStateOf(false) }
        var seasonMenuExpanded by remember { mutableStateOf(false) }
        var selectedExtraCategory by remember(uiState.selectedSeason) {
            mutableStateOf<MediaExtraCategory?>(null)
        }
        val extrasCategories = remember(uiState.extrasInSeason) {
            uiState.extrasInSeason
                .map { MediaExtraCategory.fromWire(it.episode.extraCategory) ?: MediaExtraCategory.OTHER }
                .distinct()
        }
        val filteredExtrasInSeason = remember(uiState.extrasInSeason, selectedExtraCategory) {
            val activeCat = selectedExtraCategory
            if (activeCat == null) uiState.extrasInSeason
            else uiState.extrasInSeason.filter {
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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (media == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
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

                    val density = LocalDensity.current
                    LaunchedEffect(uiState.highlightedEpisodeKey, uiState.episodesInSeason) {
                        val targetKey = uiState.highlightedEpisodeKey ?: return@LaunchedEffect
                        val epIdx = uiState.episodesInSeason.indexOfFirst { it.episode.episodeKey == targetKey }
                        if (epIdx >= 0) {
                            val headerItems = 2 + if (uiState.seasons.isNotEmpty() || uiState.episodesInSeason.isNotEmpty()) 1 else 0
                            val topClearancePx = with(density) { 104.dp.roundToPx() }
                            listState.animateScrollToItem(
                                index = (headerItems + epIdx).coerceAtLeast(0),
                                scrollOffset = -topClearancePx
                            )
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
                            LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(bottom = 36.dp),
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    ReefinCircularAction(
                                        icon = Icons.Rounded.Check,
                                        label = if (primaryProg?.isWatched == true) "Watched" else "Watched it?",
                                        active = primaryProg?.isWatched == true,
                                        onClick = { primaryEp?.let { viewModel.toggleWatched(it) } }
                                    )
                                    ReefinCircularAction(
                                        icon = if (media.title.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        label = "Favorite",
                                        active = media.title.isFavorite,
                                        onClick = { viewModel.toggleTitleFavorite() }
                                    )
                                    ReefinCircularAction(
                                        icon = if (media.title.isWatchlist) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        label = "Watchlist",
                                        active = media.title.isWatchlist,
                                        onClick = { viewModel.toggleTitleWatchlist() }
                                    )
                                    ReefinCircularAction(
                                        icon = Icons.Rounded.Download,
                                        label = "Download",
                                        active = media.episodes.any { VideoDownloadManager.isEpisodeDownloaded(it) },
                                        onClick = {
                                            downloadFocusEpisode = primaryEp
                                            showDownloadSheet = true
                                        }
                                    )
                                }

                                val primaryEpLabel = primaryEp?.let {
                                    val ep = it.episode
                                    if (hasResume) {
                                        "Resume S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
                                    } else {
                                        "Watch S%d:E%d".format(ep.seasonNumber, ep.episodeNumber)
                                    }
                                } ?: "No stream linked"

                                val primarySubLabel = uiState.primaryBundle?.let { bundle ->
                                    buildList {
                                        if (hasResume && minutesLeft != null && minutesLeft > 0) {
                                            add("${minutesLeft}m left")
                                        } else {
                                            primaryEp?.episode?.runtimeMinutes?.let { add("${it}m") }
                                        }
                                        bundle.audioStream?.lang?.let { add(it.uppercase()) }
                                        bundle.subtitleStream?.lang?.let { add("SUB:${it.uppercase()}") }
                                    }.joinToString(" · ")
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

                                if (hasResume) {
                                    Surface(
                                        onClick = {
                                            primaryEp?.let { onPlayEpisode(media.title.titleKey, it.episode.episodeKey) }
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Start from Beginning",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                media.title.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                                    EpisodicOverviewBox(text = overview, maxCollapsedLines = 3)
                                }
                            }
                        }

                        if (uiState.seasons.isNotEmpty() || uiState.episodesInSeason.isNotEmpty()) {
                            item(key = "reefin_season_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box {
                                        val seasonTitle = when (val s = uiState.selectedSeason) {
                                            null -> "All Episodes"
                                            0 -> "Specials"
                                            else -> "Season $s"
                                        }
                                        Surface(
                                            onClick = { seasonMenuExpanded = true },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = seasonTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = "Choose season",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = seasonMenuExpanded,
                                            onDismissRequest = { seasonMenuExpanded = false }
                                        ) {
                                            uiState.seasons.forEach { season ->
                                                val label = if (season == 0) "Specials" else "Season $season"
                                                DropdownMenuItem(
                                                    text = { Text(label) },
                                                    onClick = {
                                                        seasonMenuExpanded = false
                                                        viewModel.selectSeason(season)
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = "${uiState.episodesInSeason.size} Episodes",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(uiState.episodesInSeason, key = { it.episode.episodeKey }) { episode ->
                            EpisodicEpisodeRow(
                                episode = episode,
                                isDownloaded = VideoDownloadManager.isEpisodeDownloaded(episode),
                                downloadProgress = VideoDownloadManager.episodeDownloadProgress(
                                    episode,
                                    uiState.downloadStates
                                ),
                                isHighlighted = episode.episode.episodeKey == uiState.highlightedEpisodeKey,
                                onEpisodeClick = {
                                    viewModel.clearHighlightedEpisode()
                                    detailEpisode = episode
                                },
                                onToggleWatched = { viewModel.toggleWatched(episode) },
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }

                        if (uiState.extrasInSeason.isNotEmpty()) {
                            item(key = "reefin_extras_header") {
                                EpisodicExtrasSectionHeader(
                                    totalCount = uiState.extrasInSeason.size,
                                    categories = extrasCategories,
                                    selectedCategory = selectedExtraCategory,
                                    onSelectCategory = { selectedExtraCategory = it }
                                )
                            }
                            items(filteredExtrasInSeason, key = { it.episode.episodeKey }) { extra ->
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
                                        detailEpisode = extra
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
                    }

                            EpisodicDetailTopBar(
                                onBackClick = onBackClick,
                                onChangeArtworkClick = { showArtworkSheet = true },
                                scrimAlpha = (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }
        }

        val currentMedia = uiState.media
        if (currentMedia != null) {
            detailEpisode?.let { targetEp ->
                val latestEp = (currentMedia.episodes + currentMedia.extras)
                    .firstOrNull { it.episode.episodeKey == targetEp.episode.episodeKey }
                    ?: targetEp
                val epBundle = remember(latestEp, currentMedia, uiState.primaryBundle) {
                    if (latestEp.episode.episodeKey == uiState.primaryEpisode?.episode?.episodeKey) {
                        uiState.primaryBundle
                    } else {
                        VideoCatalogRepository.resolvePlaybackBundleSync(latestEp, currentMedia)
                    }
                }
                EpisodicEpisodeDetailSheet(
                    showTitle = currentMedia.title.title,
                    episode = latestEp,
                    bundle = epBundle,
                    fallbackArtworkUrl = currentMedia.title.backdropUrl ?: currentMedia.title.thumbUrl,
                    isDownloaded = VideoDownloadManager.isEpisodeDownloaded(latestEp),
                    downloadProgress = VideoDownloadManager.episodeDownloadProgress(latestEp, uiState.downloadStates),
                    onToggleWatched = { viewModel.toggleWatched(latestEp) },
                    onToggleFavorite = { viewModel.toggleEpisodeFavorite(latestEp) },
                    onOpenDownloadSheet = {
                        downloadFocusEpisode = latestEp
                        detailEpisode = null
                        showDownloadSheet = true
                    },
                    onDeleteDownload = { viewModel.deleteEpisodeDownload(latestEp) },
                    onSelectAudioLang = { viewModel.selectAudioLang(latestEp, it) },
                    onSelectSubLang = { viewModel.selectSubLang(latestEp, it) },
                    onWatchNow = {
                        val key = latestEp.episode.episodeKey
                        val tKey = uiState.titleKey
                        detailEpisode = null
                        onPlayEpisode(tKey, key)
                    },
                    onDismiss = { detailEpisode = null }
                )
            }

            if (showDownloadSheet) {
                EpisodicDownloadOptionsSheet(
                    media = currentMedia,
                    selectedSeason = uiState.selectedSeason,
                    focusEpisode = downloadFocusEpisode,
                    defaultAudioLang = uiState.primaryBundle?.audioStream?.lang,
                    defaultSubLang = uiState.primaryBundle?.subtitleStream?.lang,
                    onConfirmDownload = { eps, quality, audios, subs ->
                        viewModel.enqueueDownload(eps, quality, audios, subs)
                    },
                    onDismiss = { showDownloadSheet = false }
                )
            }

            if (showArtworkSheet) {
                EpisodicArtworkPickerSheet(
                    media = currentMedia,
                    onSelectArtwork = { kind, url -> viewModel.updateArtwork(kind, url) },
                    onDismiss = { showArtworkSheet = false }
                )
            }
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
