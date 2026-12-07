@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaSeasonSummary
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoEpisodeListEntry
import com.hitarashi.multibox.presentation.components.ConnectedToggleButtonRow
import com.hitarashi.multibox.presentation.components.rememberArtworkColorScheme
import com.hitarashi.multibox.presentation.viewmodel.ContinueWatchingEntry
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import timber.log.Timber
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EPISODIC_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

fun formatEpisodicDate(rawDate: String?): String? {
    val clean = rawDate?.trim()?.take(10)?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        LocalDate.parse(clean).format(EPISODIC_DATE_FORMAT)
    }.getOrDefault(clean)
}

/**
 * Full-bleed Reefin-style hero pager at the top of Series & Anime Home that fades into surface background.
 */
@Composable
fun EpisodicReefinHeroPager(
    items: List<MediaTitleWithStreams>,
    onPlayClick: (MediaTitleWithStreams) -> Unit,
    onDetailsClick: (MediaTitleWithStreams) -> Unit,
    pagerState: PagerState = rememberPagerState(pageCount = { items.size }),
    showArtwork: Boolean = true
) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    if (!isDragged && items.size > 1) {
        LaunchedEffect(pagerState, items.size) {
            while (true) {
                delay(5500L)
                val next = if (pagerState.canScrollForward) pagerState.currentPage + 1 else 0
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(390.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val media = items[page]
            val artwork = media.title.bannerUrl ?: media.title.backdropUrl ?: media.title.posterUrl
            val logoUrl = media.title.logoUrl
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onDetailsClick(media) }
            ) {
                if (showArtwork) {
                    if (!artwork.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(artwork).crossfade(true).build(),
                            contentDescription = media.title.title,
                            contentScale = ContentScale.Crop,
                            onError = { Timber.w(it.result.throwable, "Hero art failed: %s", artwork) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.25f),
                                0.5f to backgroundColor.copy(alpha = 0.45f),
                                0.9f to backgroundColor.copy(alpha = 0.94f),
                                1.0f to backgroundColor
                            )
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp)
                ) {
                    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
                    if (!logoUrl.isNullOrBlank() && !logoFailed) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(logoUrl).crossfade(true).build(),
                            contentDescription = media.title.title,
                            contentScale = ContentScale.Fit,
                            onError = { logoFailed = true },
                            modifier = Modifier
                                .height(68.dp)
                                .fillMaxWidth(0.75f)
                        )
                    } else {
                        Text(
                            text = media.title.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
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

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val nextEp = media.nextUpEpisode
                        val isMovie = media.title.mediaType == VideoMediaType.MOVIE.wireValue
                        val hasProgress = nextEp?.progress != null && nextEp.progress.positionMs > 0L
                        val ctaLabel = when {
                            nextEp == null -> "Explore"
                            isMovie && hasProgress -> "Resume"
                            hasProgress ->
                                "Resume S%02d:E%02d".format(nextEp!!.episode.seasonNumber, nextEp.episode.episodeNumber)
                            else -> "Watch Now"
                        }
                        val heroScheme = rememberArtworkColorScheme(artwork)
                        val heroCtaContainer by animateColorAsState(
                            targetValue = heroScheme.primary,
                            animationSpec = tween(durationMillis = 320),
                            label = "heroCtaContainer"
                        )
                        val heroCtaContent by animateColorAsState(
                            targetValue = heroScheme.onPrimary,
                            animationSpec = tween(durationMillis = 320),
                            label = "heroCtaContent"
                        )
                        ReefinPillCtaButton(
                            label = ctaLabel,
                            onClick = { onPlayClick(media) },
                            containerColor = heroCtaContainer,
                            contentColor = heroCtaContent
                        )

                        if (items.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(items.size) { idx ->
                                    val active = pagerState.currentPage == idx
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .width(if (active) 20.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (active) heroCtaContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Signature Reefin Watch CTA: full pill with contrasting circular Play icon badge inside the left edge.
 */
@Composable
fun ReefinPillCtaButton(
    label: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    modifier: Modifier = Modifier
) {
    val resolvedContainer = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerHigh
    val resolvedContent = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = resolvedContainer,
        contentColor = resolvedContent,
        modifier = modifier.height(60.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 10.dp, end = 22.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = resolvedContent.copy(alpha = if (enabled) 0.18f else 0.1f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = resolvedContent.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

data class ReefinActionSpec(
    val icon: ImageVector,
    val label: String,
    val active: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Material 3 Expressive [ButtonGroup] action row of [FilledTonalIconToggleButton] controls that
 * morph shapes (`circle <-> squircle`) on press/selection and expand gently within the group.
 */
@Composable
fun ReefinQuickActionsBar(
    actions: List<ReefinActionSpec>,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        ButtonGroup(
            overflowIndicator = { menuState ->
                IconButton(
                    onClick = { if (menuState.isShowing) menuState.dismiss() else menuState.show() },
                    shapes = IconButtonDefaults.shapes()
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                }
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            actions.forEach { action ->
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        ReefinCircularAction(
                            icon = action.icon,
                            label = action.label,
                            active = action.active,
                            onClick = action.onClick,
                            interactionSource = interactionSource,
                            modifier = Modifier
                                .weight(1f)
                                .animateWidth(interactionSource)
                        )
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text(action.label) },
                            leadingIcon = { Icon(action.icon, contentDescription = null) },
                            onClick = {
                                menuState.dismiss()
                                action.onClick()
                            }
                        )
                    }
                )
            }
        }
    }
}

/**
 * Borderless Reefin Continue Watching / Next Up widescreen 16:9 rail with progress pill.
 */
@Composable
fun EpisodicContinueRail(
    title: String,
    entries: List<ContinueWatchingEntry>,
    showProgressOnly: Boolean = false,
    onEntryClick: (ContinueWatchingEntry) -> Unit
) {
    if (entries.isEmpty()) return
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { it.episode.episode.episodeKey }) { entry ->
                val thumb = entry.episode.episode.stillUrl
                    ?: entry.title.title.thumbUrl
                    ?: entry.title.title.backdropUrl
                    ?: entry.title.title.posterUrl
                val ep = entry.episode.episode

                Column(
                    modifier = Modifier
                        .width(216.dp)
                        .clickable { onEntryClick(entry) },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.77f)
                            .clip(AbsoluteSmoothCornerShape(16.dp, 60))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        if (!thumb.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumb).crossfade(true).build(),
                                contentDescription = entry.title.title.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (entry.progressFraction > 0f) {
                            val thumbScheme = rememberArtworkColorScheme(thumb)
                            val progressColor by animateColorAsState(
                                targetValue = thumbScheme.primary,
                                animationSpec = tween(durationMillis = 280),
                                label = "continueProgressColor"
                            )
                            LinearProgressIndicator(
                                progress = { entry.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = progressColor,
                                trackColor = Color.White.copy(alpha = 0.28f)
                            )
                        }
                    }

                    Text(
                        text = entry.title.title.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val subLine = formatContinueSubLine(entry, showProgressOnly)
                    if (subLine.isNotEmpty()) {
                        Text(
                            text = subLine,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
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

internal fun formatContinueSubLine(
    entry: ContinueWatchingEntry,
    showProgressOnly: Boolean
): String {
    val ep = entry.episode.episode
    val isMovie = entry.title.title.mediaType == VideoMediaType.MOVIE.wireValue
    val episodeCode = when {
        isMovie -> null
        ep.isExtra -> "Extra"
        ep.episodeNumber > 0 && ep.seasonNumber > 0 -> "S%dE%d".format(ep.seasonNumber, ep.episodeNumber)
        ep.episodeNumber > 0 -> "E%d".format(ep.episodeNumber)
        else -> null
    }
    return if (showProgressOnly) {
        buildList {
            if (episodeCode != null) {
                add(episodeCode)
            } else {
                entry.title.title.releaseYear?.let { add(it.toString()) }
            }
            entry.title.title.rating?.let { add("★ %.1f".format(it)) }
            entry.remainingMinutes?.takeIf { it > 0 }?.let { add("${it}m left") }
        }.joinToString(" · ")
    } else {
        val codePrefix = episodeCode ?: "S%dE%d".format(ep.seasonNumber, ep.episodeNumber)
        "$codePrefix · ${ep.episodeTitle ?: "Episode ${ep.episodeNumber}"}"
    }
}

/**
 * Reefin section header with circular tonal `>` chevron on the right and horizontal poster cards.
 */
@Composable
fun EpisodicPosterRail(
    title: String,
    items: List<MediaTitleWithStreams>,
    onItemClick: (MediaTitleWithStreams) -> Unit,
    onSeeAllClick: (() -> Unit)? = null
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (onSeeAllClick != null) {
                Surface(
                    onClick = onSeeAllClick,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "See all $title",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.title.titleKey }) { media ->
                EpisodicPosterCard(
                    media = media,
                    onClick = { onItemClick(media) },
                    modifier = Modifier.width(136.dp)
                )
            }
        }
    }
}

@Composable
fun EpisodicPosterArtworkBox(
    posterUrl: String?,
    fallbackLabel: String,
    showBadge: Boolean,
    badgeCount: Int,
    allWatched: Boolean,
    modifier: Modifier = Modifier,
    overlayTitle: String? = null,
    isMissing: Boolean = false
) {
    val context = LocalContext.current
    val shape = AbsoluteSmoothCornerShape(16.dp, 60)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isMissing) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
    ) {
        var loadFailed by remember(posterUrl) { mutableStateOf(false) }
        val artModifier = if (isMissing) Modifier.fillMaxSize().alpha(0.55f) else Modifier.fillMaxSize()
        if (!posterUrl.isNullOrBlank() && !loadFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(posterUrl).crossfade(true).build(),
                contentDescription = fallbackLabel,
                contentScale = ContentScale.Crop,
                onError = {
                    loadFailed = true
                    Timber.w(it.result.throwable, "Poster art failed: %s", posterUrl)
                },
                modifier = artModifier
            )
            if (!overlayTitle.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.48f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.90f)
                            )
                        )
                )
                Text(
                    text = overlayTitle,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.65f),
                            blurRadius = 4f
                        )
                    ),
                    color = if (isMissing) Color.White.copy(alpha = 0.78f) else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        } else {
            Box(
                modifier = artModifier,
                contentAlignment = if (!overlayTitle.isNullOrBlank()) Alignment.BottomStart else Alignment.Center
            ) {
                Text(
                    text = overlayTitle?.takeIf { it.isNotBlank() } ?: fallbackLabel,
                    style = if (!overlayTitle.isNullOrBlank()) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                    fontWeight = if (!overlayTitle.isNullOrBlank()) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (isMissing) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Missing season",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .padding(5.dp)
                        .size(13.dp)
                )
            }
        } else if (allWatched || (showBadge && badgeCount > 0)) {
            val badgeScheme = rememberArtworkColorScheme(posterUrl)
            val badgeBg by animateColorAsState(
                targetValue = if (allWatched) badgeScheme.primary else badgeScheme.primaryContainer,
                animationSpec = tween(durationMillis = 280),
                label = "posterBadgeBg"
            )
            val badgeContent by animateColorAsState(
                targetValue = if (allWatched) badgeScheme.onPrimary else badgeScheme.onPrimaryContainer,
                animationSpec = tween(durationMillis = 280),
                label = "posterBadgeContent"
            )
            Surface(
                shape = CircleShape,
                color = badgeBg,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                if (allWatched) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Watched",
                        tint = badgeContent,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(13.dp)
                    )
                } else {
                    Text(
                        text = "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EpisodicPosterCard(
    media: MediaTitleWithStreams,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val poster = media.title.posterUrl ?: media.title.backdropUrl
    val unwatched = media.episodes.count { it.progress?.isWatched != true }
    val allWatched = media.episodes.isNotEmpty() && unwatched == 0

    Column(
        modifier = modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val isMovie = media.title.mediaType == VideoMediaType.MOVIE.wireValue
        EpisodicPosterArtworkBox(
            posterUrl = poster,
            fallbackLabel = media.title.title,
            showBadge = if (isMovie) allWatched else media.episodes.isNotEmpty(),
            badgeCount = unwatched,
            allWatched = allWatched,
            overlayTitle = media.title.title
        )

        val sub = buildList {
            media.title.releaseYear?.let { add(it.toString()) }
            media.title.rating?.let { add("★ %.1f".format(it)) }
        }.joinToString(" · ")
        Text(
            text = sub.ifEmpty { " " },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EpisodicSeasonPosterCard(
    season: MediaSeasonSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val airYear = remember(season.airDate) { season.airDate?.take(4)?.toIntOrNull() }
    Column(
        modifier = modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EpisodicPosterArtworkBox(
            posterUrl = season.posterUrl,
            fallbackLabel = season.label,
            showBadge = season.episodeCount > 0 || season.extras.isNotEmpty(),
            badgeCount = season.badgeCount,
            allWatched = season.allWatched,
            overlayTitle = season.label,
            isMissing = season.isMissing
        )

        val sub = if (season.isMissing) {
            if (season.missingEpisodeCount > 0) {
                "${season.missingEpisodeCount} missing"
            } else {
                "Not available yet"
            }
        } else {
            buildList {
                airYear?.let { add(it.toString()) }
                when {
                    season.episodeCount > 0 -> add("${season.episodeCount} ${if (season.episodeCount == 1) "ep" else "eps"}")
                    season.extras.isNotEmpty() -> add("${season.extras.size} ${if (season.extras.size == 1) "extra" else "extras"}")
                }
                if (season.missingEpisodeCount > 0) {
                    add("${season.missingEpisodeCount} missing")
                }
            }.joinToString(" · ")
        }
        Text(
            text = sub.ifEmpty { " " },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (season.isMissing || season.missingEpisodeCount > 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Soft vertical gradient used behind the reveal loader so it stays legible over bright hero art
 * without creating a hard horizontal cut line.
 */
fun episodicHeroPullRevealBrush(backgroundColor: Color): Brush = Brush.verticalGradient(
    0.0f to backgroundColor.copy(alpha = 0.78f),
    0.55f to backgroundColor.copy(alpha = 0.36f),
    1.0f to Color.Transparent
)

/**
 * Full-bleed hero artwork anchored at y = 0 that expands and zooms gently on pull-to-refresh
 * while parallax-clipping cleanly away as the user scrolls down the page.
 */
@Composable
fun EpisodicPinnedHeroBackdrop(
    artworkUrl: String?,
    baseHeight: Dp,
    pullOffsetPx: Float,
    pullFraction: Float,
    scrollUpPx: Float,
    modifier: Modifier = Modifier,
    parallaxFactor: Float = 0.45f,
    topScrimAlpha: Float = 0.22f,
    midScrimStop: Float = 0.55f,
    midScrimAlpha: Float = 0.55f,
    endScrimStop: Float = 0.92f,
    endScrimAlpha: Float = 0.96f
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val baseHeightPx = with(density) { baseHeight.toPx() }
    val clampedScrollUpPx = scrollUpPx.coerceAtLeast(0f)
    val visibleHeightPx = (baseHeightPx + pullOffsetPx - clampedScrollUpPx).coerceAtLeast(0f)
    if (visibleHeightPx <= 1f) return

    val visibleHeightDp = with(density) { visibleHeightPx.toDp() }
    val expandedHeightDp = with(density) { (baseHeightPx + pullOffsetPx).toDp() }
    val zoom = 1f + (pullFraction.coerceIn(0f, 1.4f) * 0.06f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(visibleHeightDp)
            .clipToBounds()
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(artworkUrl).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(expandedHeightDp)
                    .graphicsLayer {
                        translationY = -(clampedScrollUpPx * parallaxFactor)
                        scaleX = zoom
                        scaleY = zoom
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = topScrimAlpha),
                    midScrimStop to backgroundColor.copy(alpha = midScrimAlpha),
                    endScrimStop to backgroundColor.copy(alpha = endScrimAlpha),
                    1.0f to backgroundColor
                )
            )
        }
    }
}

@Composable
fun EpisodicDetailTopBar(
    onBackClick: () -> Unit,
    onChangeArtworkClick: (() -> Unit)? = null,
    scrimAlpha: Float = 1f
) {
    val bgScrim = MaterialTheme.colorScheme.background
    val clampedScrim = scrimAlpha.coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to bgScrim.copy(alpha = 0.68f * clampedScrim),
                    0.7f to bgScrim.copy(alpha = 0.30f * clampedScrim),
                    1.0f to Color.Transparent
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBackClick,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }

        if (onChangeArtworkClick != null) {
            IconButton(
                onClick = onChangeArtworkClick,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(Icons.Rounded.Image, contentDescription = "Change artwork")
            }
        }
    }
}

/**
 * Centered M3E morphing icon toggle action + caption underneath (e.g. Watched it?, Favorite, Watchlist, Download).
 */
@Composable
fun ReefinCircularAction(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.width(74.dp)
    ) {
        FilledTonalIconToggleButton(
            checked = active,
            onCheckedChange = { onClick() },
            shapes = IconButtonDefaults.toggleableShapes(),
            interactionSource = interactionSource,
            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.size(52.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EpisodicOverviewBox(
    text: String,
    maxCollapsedLines: Int = 3
) {
    var expanded by remember { mutableStateOf(false) }
    var clickable by remember { mutableStateOf(false) }

    Surface(
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .then(if (clickable) Modifier.clickable { expanded = !expanded } else Modifier)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else maxCollapsedLines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) clickable = it.hasVisualOverflow }
            )
            if (clickable) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * Clean borderless Reefin-style episode row: 16:9 thumbnail on left, S:E + title + date/runtime/rating on right.
 */
@Composable
fun EpisodicEpisodeRow(
    episode: MediaEpisodeGroup,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    isHighlighted: Boolean = false,
    onEpisodeClick: () -> Unit,
    onToggleWatched: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ep = episode.episode
    val isWatched = episode.progress?.isWatched == true
    val formattedDate = remember(ep.airDate) { formatEpisodicDate(ep.airDate) }
    val ratingText = ep.rating?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) }

    val rowContainerColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 320),
        label = "epRowBg"
    )
    val rowBorderColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 320),
        label = "epRowBorder"
    )
    val isDark = com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme.current
    val thumbOutlineColor = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)

    // Concentric radius: 18dp outer - 6dp padding = 12dp inner thumbnail radius
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AbsoluteSmoothCornerShape(18.dp, 60))
            .background(rowContainerColor)
            .then(
                if (isHighlighted) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = rowBorderColor,
                        shape = AbsoluteSmoothCornerShape(18.dp, 60)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onEpisodeClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .aspectRatio(1.77f)
                .clip(AbsoluteSmoothCornerShape(12.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.8.dp, thumbOutlineColor, AbsoluteSmoothCornerShape(12.dp, 60))
        ) {
            if (!ep.stillUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(ep.stillUrl).crossfade(true).build(),
                    contentDescription = ep.episodeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            if (isWatched) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Watched",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(12.dp)
                    )
                }
            } else if (isDownloaded) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(12.dp)
                    )
                }
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .height(3.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isHighlighted) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "New upload",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = if (ep.seasonNumber > 0 || ep.episodeNumber > 0) {
                    "S%d:E%d - %s".format(
                        ep.seasonNumber,
                        ep.episodeNumber,
                        ep.episodeTitle ?: "Episode ${ep.episodeNumber}"
                    )
                } else {
                    ep.episodeTitle?.takeIf { it.isNotBlank() } ?: "Main Feature"
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall
            )
            val bestVideo = remember(episode.videoStreams) {
                episode.videoStreams.maxWithOrNull(
                    compareBy<com.hitarashi.multibox.data.database.TelegramMediaStreamEntity> { it.height }
                        .thenBy { it.fileSizeBytes }
                )
            }
            val metaParts = buildList {
                formattedDate?.let(::add)
                ep.runtimeMinutes?.takeIf { it > 0 }?.let { add("${it}min") }
                bestVideo?.let { vid ->
                    val sz = VideoCatalogRepository.formatStreamFileSize(vid.fileSizeBytes)
                    val verSuffix = if (episode.videoStreams.size > 1) " (${episode.videoStreams.size})" else ""
                    if (sz != null) add("$sz$verSuffix")
                }
            }
            if (metaParts.isNotEmpty() || ratingText != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (ratingText != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFD54F),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = ratingText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        IconButton(onClick = onToggleWatched, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = if (isWatched) "Mark unwatched" else "Mark watched",
                tint = if (isWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun EpisodicMissingEpisodeRow(
    episode: VideoEpisodeListEntry.Missing,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val formattedDate = remember(episode.airDate) { formatEpisodicDate(episode.airDate) }
    val shape = AbsoluteSmoothCornerShape(18.dp, 60)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f))
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .aspectRatio(1.77f)
                .clip(AbsoluteSmoothCornerShape(12.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (!episode.stillUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(episode.stillUrl).crossfade(true).build(),
                    contentDescription = episode.episodeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.4f)
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Missing episode",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(6.dp).size(18.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "S%d:E%d - %s".format(
                    episode.seasonNumber,
                    episode.episodeNumber,
                    episode.episodeTitle?.takeIf { it.isNotBlank() } ?: "Episode ${episode.episodeNumber}"
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
            val metaParts = buildList {
                formattedDate?.let(::add)
                episode.runtimeMinutes?.takeIf { it > 0 }?.let { add("${it}min") }
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
            Text(
                text = "Not available yet",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "View episode info",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(20.dp)
        )
    }
}

@Composable
fun EpisodicNotAvailableCard(
    message: String,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(22.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Not available yet",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = onRefreshClick,
                enabled = !isRefreshing,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Refresh Library")
            }
        }
    }
}

@Composable
fun OutlinedBadgePill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun EpisodicExtrasSectionHeader(
    totalCount: Int,
    categories: List<MediaExtraCategory>,
    selectedCategory: MediaExtraCategory?,
    onSelectCategory: (MediaExtraCategory?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Extras",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$totalCount ${if (totalCount == 1) "item" else "items"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (categories.size > 1) {
            val labels = remember(categories) {
                (listOf("All") + categories.map { it.pluralLabel }).toImmutableList()
            }
            val selectedIndex = if (selectedCategory == null) {
                0
            } else {
                val idx = categories.indexOf(selectedCategory)
                if (idx >= 0) idx + 1 else 0
            }
            ConnectedToggleButtonRow(
                labels = labels,
                selectedIndex = selectedIndex,
                onSelect = { idx ->
                    if (idx == 0) {
                        onSelectCategory(null)
                    } else {
                        categories.getOrNull(idx - 1)?.let { cat ->
                            onSelectCategory(if (selectedCategory == cat) null else cat)
                        }
                    }
                },
                scrollable = true,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun EpisodicExtraRow(
    extra: MediaEpisodeGroup,
    fallbackArtworkUrl: String? = null,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    isHighlighted: Boolean = false,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ep = extra.episode
    val thumbData = remember(ep.stillUrl, fallbackArtworkUrl) {
        val localStill = ep.stillUrl?.takeIf { it.isNotBlank() }
        when {
            localStill != null && localStill.startsWith("/") ->
                File(localStill).takeIf { it.exists() }
            localStill != null -> localStill
            else -> fallbackArtworkUrl?.takeIf { it.isNotBlank() }
        }
    }
    val category = remember(ep.extraCategory) {
        MediaExtraCategory.fromWire(ep.extraCategory) ?: MediaExtraCategory.OTHER
    }
    val primaryVideo = remember(extra.videoStreams) {
        extra.videoStreams.maxWithOrNull(
            compareBy<com.hitarashi.multibox.data.database.TelegramMediaStreamEntity> { it.height }
                .thenBy { it.fileSizeBytes }
        )
    }
    val durationLabel = remember(primaryVideo?.durationSec) {
        val sec = primaryVideo?.durationSec ?: 0
        when {
            sec <= 0 -> null
            sec >= 3600 -> "%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60)
            else -> "%d:%02d".format(sec / 60, sec % 60)
        }
    }
    val specsText = remember(primaryVideo, extra.audioStreams, extra.subtitleStreams) {
        buildList {
            primaryVideo?.qualityLabel?.takeIf { it.isNotBlank() }?.let(::add)
            primaryVideo?.let { VideoCatalogRepository.formatStreamFileSize(it.fileSizeBytes) }?.let(::add)
            if (extra.audioStreams.isNotEmpty()) {
                val langs = extra.audioStreams.mapNotNull { it.lang?.uppercase() }.distinct()
                if (langs.isNotEmpty()) add(langs.joinToString("/"))
            }
            if (extra.subtitleStreams.isNotEmpty()) {
                add("${extra.subtitleStreams.size} Sub")
            }
        }.joinToString(" • ")
    }

    val rowContainerColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(durationMillis = 320),
        label = "extraRowBg"
    )
    val rowBorderColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 320),
        label = "extraRowBorder"
    )
    val isDark = com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme.current
    val thumbOutlineColor = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.08f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AbsoluteSmoothCornerShape(18.dp, 60))
            .background(rowContainerColor)
            .then(
                if (isHighlighted) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = rowBorderColor,
                        shape = AbsoluteSmoothCornerShape(18.dp, 60)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .aspectRatio(1.77f)
                .clip(AbsoluteSmoothCornerShape(12.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.8.dp, thumbOutlineColor, AbsoluteSmoothCornerShape(12.dp, 60))
        ) {
            if (thumbData != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(thumbData).crossfade(true).build(),
                    contentDescription = ep.episodeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            if (isDownloaded) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(11.dp)
                    )
                }
            }
            if (durationLabel != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                ) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .height(3.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isHighlighted) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "New",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = category.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = ep.episodeTitle ?: category.displayLabel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall
            )
            if (specsText.isNotEmpty()) {
                Text(
                    text = specsText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        FilledTonalIconButton(
            onClick = onPlayClick,
            enabled = extra.videoStreams.isNotEmpty(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play extra",
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
