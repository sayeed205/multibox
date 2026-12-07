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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.hitarashi.multibox.presentation.components.MultiboxSnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.data.video.VideoEpisodeListEntry
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import kotlinx.coroutines.launch

/**
 * Season-scoped detail screen showing the season poster, metadata, episode list, and extras.
 */
@Composable
fun VideoSeasonDetailScreen(
    onBackClick: () -> Unit,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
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
        val media = uiState.media
        val season = uiState.selectedSeasonSummary
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var showDownloadSheet by remember { mutableStateOf(false) }
        var showArtworkSheet by remember { mutableStateOf(false) }
        var selectedExtraCategory by remember(uiState.selectedSeason) {
            mutableStateOf<MediaExtraCategory?>(null)
        }

        val extras = season?.extras ?: uiState.extrasInSeason
        val extrasCategories = remember(extras) {
            extras
                .map { MediaExtraCategory.fromWire(it.episode.extraCategory) ?: MediaExtraCategory.OTHER }
                .distinct()
        }
        val filteredExtras = remember(extras, selectedExtraCategory) {
            val activeCat = selectedExtraCategory
            if (activeCat == null) extras
            else extras.filter {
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
                    EpisodicSeasonSkeleton(modifier = Modifier.fillMaxSize())
                    EpisodicDetailTopBar(onBackClick = onBackClick)
                } else {
                    val seasonEpisodes = season?.episodes ?: uiState.episodesInSeason
                    val seasonDisplayEntries = uiState.seasonDisplayEntries.ifEmpty {
                        seasonEpisodes.map { VideoEpisodeListEntry.Available(it) }
                    }
                    val primaryEp = uiState.primaryEpisode
                    val primaryProg = primaryEp?.progress
                    val durationMs = primaryProg?.durationMs?.takeIf { it > 0L }
                        ?: ((primaryEp?.episode?.runtimeMinutes ?: 0) * 60_000L)
                    val resumePosMs = primaryProg?.positionMs ?: 0L
                    val minutesLeft = if (durationMs > resumePosMs && resumePosMs > 0L) {
                        (durationMs - resumePosMs) / 60_000L
                    } else null
                    val hasResume = resumePosMs > 60_000L && primaryProg?.isWatched != true
                    val seasonAllWatched = season?.allWatched ?: false
                    val seasonDownloaded = seasonEpisodes.any { VideoDownloadManager.isEpisodeDownloaded(it) }
                    val listState = rememberLazyListState()
                    val pullToRefreshState = rememberPullToRefreshState()

                    val density = LocalDensity.current
                    LaunchedEffect(uiState.highlightedEpisodeKey, seasonDisplayEntries, filteredExtras) {
                        val targetKey = uiState.highlightedEpisodeKey ?: return@LaunchedEffect
                        val epIdx = seasonDisplayEntries.indexOfFirst {
                            it is VideoEpisodeListEntry.Available && it.group.episode.episodeKey == targetKey
                        }
                        val targetIndex = if (epIdx >= 0) {
                            2 + epIdx
                        } else {
                            val extraIdx = filteredExtras.indexOfFirst { it.episode.episodeKey == targetKey }
                            if (extraIdx >= 0) 2 + seasonDisplayEntries.size + 1 + extraIdx else -1
                        }
                        if (targetIndex >= 0) {
                            val topClearancePx = with(density) { 104.dp.roundToPx() }
                            listState.animateScrollToItem(
                                index = targetIndex,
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
                                artworkUrl = season?.bannerUrl
                                    ?: media.title.bannerUrl
                                    ?: media.title.backdropUrl
                                    ?: season?.posterUrl,
                                baseHeight = 250.dp,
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
                                item(key = "season_hero_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(top = 64.dp, start = 16.dp, end = 16.dp, bottom = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        EpisodicPosterArtworkBox(
                                            posterUrl = season?.posterUrl ?: media.title.posterUrl,
                                            fallbackLabel = season?.label ?: "Season",
                                            showBadge = false,
                                            badgeCount = 0,
                                            allWatched = false,
                                            modifier = Modifier.width(108.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = media.title.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = season?.label ?: "Season ${uiState.selectedSeason ?: ""}".trim(),
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            season?.customName?.let { custom ->
                                                Text(
                                                    text = custom,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val metaSummary = buildList {
                                                season?.airDate?.take(4)?.let(::add)
                                                when {
                                                    seasonEpisodes.isNotEmpty() -> {
                                                        add("${seasonEpisodes.size} ${if (seasonEpisodes.size == 1) "Episode" else "Episodes"}")
                                                        if (uiState.seasonMissingCount > 0) {
                                                            add("${uiState.seasonMissingCount} missing")
                                                        }
                                                    }
                                                    else -> {
                                                        val expected = maxOf(season?.expectedEpisodeCount ?: 0, seasonDisplayEntries.size)
                                                        if (expected > 0) {
                                                            add("$expected ${if (expected == 1) "Episode" else "Episodes"}")
                                                        }
                                                        add("Not available yet")
                                                    }
                                                }
                                                if (extras.isNotEmpty()) {
                                                    add("${extras.size} ${if (extras.size == 1) "Extra" else "Extras"}")
                                                }
                                            }.joinToString(" · ")
                                            if (metaSummary.isNotEmpty()) {
                                                Text(
                                                    text = metaSummary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                item(key = "season_actions") {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        if (seasonEpisodes.isNotEmpty()) {
                                            ReefinQuickActionsBar(
                                                actions = listOf(
                                                    ReefinActionSpec(
                                                        icon = Icons.Rounded.Check,
                                                        label = if (seasonAllWatched) "Watched" else "Watched it?",
                                                        active = seasonAllWatched,
                                                        onClick = { season?.let { viewModel.toggleSeasonWatched(it) } }
                                                    ),
                                                    ReefinActionSpec(
                                                        icon = Icons.Rounded.Download,
                                                        label = "Download",
                                                        active = seasonDownloaded,
                                                        onClick = { showDownloadSheet = true }
                                                    )
                                                )
                                            )

                                            val primaryEpLabel = primaryEp?.let {
                                                val ep = it.episode
                                                if (hasResume) {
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
                                        } else {
                                            EpisodicNotAvailableCard(
                                                message = "This season isn't in your library yet. Refresh library to check again.",
                                                isRefreshing = uiState.isRefreshingMetadata,
                                                onRefreshClick = { viewModel.refreshMetadata() }
                                            )
                                        }

                                        val seasonOverview = season?.overview?.takeIf { it.isNotBlank() }
                                        if (seasonOverview != null) {
                                            EpisodicOverviewBox(text = seasonOverview, maxCollapsedLines = 3)
                                        }
                                    }
                                }

                                if (seasonDisplayEntries.isNotEmpty()) {
                                    item(key = "season_episodes_header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val episodeHeaderCount = seasonDisplayEntries.size.coerceAtLeast(seasonEpisodes.size)
                                            Text(
                                                text = "$episodeHeaderCount ${if (episodeHeaderCount == 1) "Episode" else "Episodes"}",
                                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (uiState.seasonMissingCount > 0) {
                                                val n = uiState.seasonMissingCount
                                                Text(
                                                    text = "$n missing episode${if (n == 1) "" else "s"}",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    items(seasonDisplayEntries, key = { it.stableKey }) { entry ->
                                        when (entry) {
                                            is VideoEpisodeListEntry.Available -> {
                                                val episode = entry.group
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
                                                        onOpenEpisode(media.title.titleKey, episode.episode.episodeKey)
                                                    },
                                                    onToggleWatched = { viewModel.toggleWatched(episode) },
                                                    modifier = Modifier.padding(horizontal = 12.dp)
                                                )
                                            }

                                            is VideoEpisodeListEntry.Missing -> {
                                                EpisodicMissingEpisodeRow(
                                                    episode = entry,
                                                    onClick = {
                                                        viewModel.clearHighlightedEpisode()
                                                        onOpenEpisode(media.title.titleKey, entry.stableKey)
                                                    },
                                                    modifier = Modifier.padding(horizontal = 12.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (extras.isNotEmpty()) {
                                    item(key = "season_extras_header") {
                                        EpisodicExtrasSectionHeader(
                                            totalCount = extras.size,
                                            categories = extrasCategories,
                                            selectedCategory = selectedExtraCategory,
                                            onSelectCategory = { selectedExtraCategory = it }
                                        )
                                    }
                                    items(filteredExtras, key = { it.episode.episodeKey }) { extra ->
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

                                item(key = "season_footer_ratings") {
                                    EpisodicProviderRatingsSection(
                                        title = media.title,
                                        providerRatings = season?.providerRatings.orEmpty(),
                                        fallbackScore = season?.averageEpisodeRating
                                    )
                                }

                                if (uiState.isLoadingCredits || uiState.credits?.isEmpty == false) {
                                    item(key = "season_credits_section") {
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
                                onChangeArtworkClick = if (uiState.isAvailableInLibrary && seasonEpisodes.isNotEmpty()) {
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
                downloadFocusEpisode = null,
                showDownloadSheet = showDownloadSheet,
                showArtworkSheet = showArtworkSheet,
                artworkForSelectedSeason = true,
                onDismissDownloadSheet = { showDownloadSheet = false },
                onDismissArtworkSheet = { showArtworkSheet = false }
            )
        }
    }
}
