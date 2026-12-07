@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.hitarashi.multibox.presentation.screens.video

import android.text.format.DateFormat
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.hitarashi.multibox.presentation.components.MultiboxSnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import java.io.File
import java.util.Locale

/**
 * Dedicated Reefin-aligned Episode (or Extra) Detail screen showing the hero still frame,
 * episode overview, action controls, video/audio/subtitle selectors, and play CTA.
 */
@Composable
fun VideoEpisodeDetailScreen(
    onBackClick: () -> Unit,
    onPlayEpisode: (titleKey: String, episodeKey: String) -> Unit,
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
        val episodeGroup = uiState.primaryEpisode
        val missingEp = uiState.missingEpisode
        val bundle = uiState.primaryBundle
        val snackbarHostState = remember { SnackbarHostState() }
        var showDownloadSheet by remember { mutableStateOf(false) }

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
                if (media == null || (episodeGroup == null && missingEp == null)) {
                    EpisodicEpisodeSkeleton(modifier = Modifier.fillMaxSize())
                    EpisodicDetailTopBar(onBackClick = onBackClick)
                } else {
                    val ep = episodeGroup?.episode
                    val epSeason = ep?.seasonNumber ?: missingEp?.seasonNumber ?: 0
                    val epNumber = ep?.episodeNumber ?: missingEp?.episodeNumber ?: 0
                    val epTitle = ep?.episodeTitle ?: missingEp?.episodeTitle
                    val epOverview = ep?.overview ?: missingEp?.overview
                    val epStillUrl = ep?.stillUrl ?: missingEp?.stillUrl
                    val epAirDate = ep?.airDate ?: missingEp?.airDate
                    val epRuntimeMinutes = ep?.runtimeMinutes ?: missingEp?.runtimeMinutes
                    val epRating = ep?.rating ?: missingEp?.rating
                    val epIsExtra = ep?.isExtra == true

                    val isWatched = episodeGroup?.progress?.isWatched == true
                    val isFavorite = ep?.isFavorite == true
                    val isDownloaded = episodeGroup?.let { VideoDownloadManager.isEpisodeDownloaded(it) } == true
                    val downloadProgress = episodeGroup?.let {
                        VideoDownloadManager.episodeDownloadProgress(it, uiState.downloadStates)
                    }
                    val durationMs = episodeGroup?.progress?.durationMs?.takeIf { it > 0L }
                        ?: ((epRuntimeMinutes ?: 0) * 60_000L)
                    val posMs = episodeGroup?.progress?.positionMs ?: 0L
                    val remainingMins = when {
                        durationMs > posMs && posMs > 0L && !isWatched ->
                            ((durationMs - posMs) / 60_000L).toInt().coerceAtLeast(1)
                        epRuntimeMinutes != null && epRuntimeMinutes > 0 -> epRuntimeMinutes
                        else -> null
                    }
                    val endsAt = remember(remainingMins) {
                        formatEndsAtSubtitle(remainingMins, DateFormat.is24HourFormat(context))
                    }
                    val fallbackBackdrop = media.title.backdropUrl ?: media.title.thumbUrl ?: media.title.posterUrl
                    val heroArtwork = remember(epStillUrl, epIsExtra, fallbackBackdrop) {
                        val still = epStillUrl?.takeIf { it.isNotBlank() }
                        when {
                            still != null && still.startsWith("/") ->
                                File(still).takeIf { it.exists() }?.absolutePath ?: fallbackBackdrop
                            still != null -> still
                            else -> fallbackBackdrop
                        }
                    }

                    val listState = rememberLazyListState()
                    val pullToRefreshState = rememberPullToRefreshState()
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
                                artworkUrl = heroArtwork,
                                baseHeight = 280.dp,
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
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                item(key = "episode_hero_header") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(top = 154.dp, start = 16.dp, end = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val breadcrumb = buildList {
                                            add(media.title.title)
                                            when {
                                                epIsExtra -> {
                                                    MediaExtraCategory.fromWire(ep?.extraCategory)?.displayLabel?.let(::add)
                                                }
                                                epSeason == 0 -> add("Specials")
                                                epSeason > 0 && episodeGroup == null -> add("Season $epSeason")
                                            }
                                        }.joinToString(" · ")
                                        Text(
                                            text = breadcrumb,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        val titlePart = epTitle?.takeIf { it.isNotBlank() }
                                            ?: "Episode $epNumber"
                                        val headlineText = when {
                                            epIsExtra -> epTitle?.takeIf { it.isNotBlank() } ?: "Extra"
                                            epSeason > 0 -> "S%dE%d · %s".format(
                                                epSeason,
                                                epNumber,
                                                titlePart
                                            )
                                            else -> "E%d · %s".format(epNumber, titlePart)
                                        }
                                        Text(
                                            text = headlineText,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        val formattedDate = remember(epAirDate) { formatEpisodicDate(epAirDate) }
                                        val ratingText = epRating?.takeIf { it > 0f }?.let {
                                            String.format(Locale.US, "%.1f", it)
                                        }
                                        val runtimeText = epRuntimeMinutes?.takeIf { it > 0 }?.let { "${it}min" }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (ratingText != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFF5C518)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Star,
                                                            contentDescription = null,
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = ratingText,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.Black
                                                        )
                                                    }
                                                }
                                            }
                                            val metaText = listOfNotNull(formattedDate, runtimeText).joinToString(" • ")
                                            if (metaText.isNotEmpty()) {
                                                Text(
                                                    text = if (ratingText != null) "• $metaText" else metaText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        bundle?.videoStream?.qualityLabel?.takeIf { it.isNotBlank() }?.let { qLabel ->
                                            Text(
                                                text = qLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        if (downloadProgress != null) {
                                            LinearProgressIndicator(
                                                progress = { downloadProgress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp)
                                            )
                                        }
                                    }
                                }

                                item(key = "episode_actions_and_cta") {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        if (episodeGroup != null && ep != null) {
                                            val episodeActions = buildList {
                                                if (!ep.isExtra) {
                                                    add(
                                                        ReefinActionSpec(
                                                            icon = Icons.Rounded.Check,
                                                            label = if (isWatched) "Watched" else "Watched it?",
                                                            active = isWatched,
                                                            onClick = { viewModel.toggleWatched(episodeGroup) }
                                                        )
                                                    )
                                                }
                                                add(
                                                    ReefinActionSpec(
                                                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                        label = "Favorite",
                                                        active = isFavorite,
                                                        onClick = { viewModel.toggleEpisodeFavorite(episodeGroup) }
                                                    )
                                                )
                                                add(
                                                    ReefinActionSpec(
                                                        icon = when {
                                                            isDownloaded -> Icons.Rounded.DeleteOutline
                                                            downloadProgress != null -> Icons.Rounded.DownloadDone
                                                            else -> Icons.Rounded.Download
                                                        },
                                                        label = when {
                                                            isDownloaded -> "Remove DL"
                                                            downloadProgress != null -> "${(downloadProgress * 100).toInt()}%"
                                                            else -> "Download"
                                                        },
                                                        active = isDownloaded || downloadProgress != null,
                                                        onClick = {
                                                            if (isDownloaded) {
                                                                viewModel.deleteEpisodeDownload(episodeGroup)
                                                            } else {
                                                                showDownloadSheet = true
                                                            }
                                                        }
                                                    )
                                                )
                                            }
                                            ReefinQuickActionsBar(actions = episodeActions)

                                            val watchLabel = if (posMs > 60_000L && !isWatched) "Resume" else "Watch Now"
                                            ReefinPillCtaButton(
                                                label = watchLabel,
                                                subtitle = endsAt,
                                                enabled = bundle != null,
                                                onClick = { onPlayEpisode(media.title.titleKey, ep.episodeKey) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            EpisodicNotAvailableCard(
                                                message = "This episode isn't in your library yet. Refresh library to check again.",
                                                isRefreshing = uiState.isRefreshingMetadata,
                                                onRefreshClick = { viewModel.refreshMetadata() }
                                            )
                                        }

                                        epOverview?.takeIf { it.isNotBlank() }?.let { overview ->
                                            EpisodicOverviewBox(text = overview, maxCollapsedLines = 4)
                                        }
                                    }
                                }

                                if (episodeGroup != null) {
                                    item(key = "episode_tracks") {
                                        EpisodicTrackSelectorsSection(
                                            episode = episodeGroup,
                                            bundle = bundle,
                                            onSelectVideoQuality = { viewModel.selectVideoQuality(episodeGroup, it) },
                                            onSelectAudioLang = { viewModel.selectAudioLang(episodeGroup, it) },
                                            onSelectSubLang = { viewModel.selectSubLang(episodeGroup, it) },
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }

                                val epScore = epRating?.takeIf { it > 0f }
                                if (epScore != null) {
                                    item(key = "episode_footer_rating") {
                                        EpisodicProviderRatingsSection(
                                            title = media.title,
                                            providerRatings = listOf(
                                                MediaProviderRating(
                                                    provider = "score",
                                                    scoreText = String.format(Locale.US, "%.1f", epScore),
                                                    normalizedTenScale = epScore
                                                )
                                            ),
                                            fallbackScore = epScore
                                        )
                                    }
                                }

                                if (!epIsExtra && (uiState.isLoadingCredits || uiState.credits?.isEmpty == false)) {
                                    item(key = "episode_credits_section") {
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
                                scrimAlpha = (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }
        }

        val currentMedia = uiState.media
        if (currentMedia != null && episodeGroup != null) {
            EpisodicMediaDialogsAndSheets(
                currentMedia = currentMedia,
                uiState = uiState,
                viewModel = viewModel,
                downloadFocusEpisode = episodeGroup,
                showDownloadSheet = showDownloadSheet,
                onDismissDownloadSheet = { showDownloadSheet = false }
            )
        }
    }
}
