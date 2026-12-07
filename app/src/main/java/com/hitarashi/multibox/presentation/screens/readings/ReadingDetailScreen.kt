@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class
)

package com.hitarashi.multibox.presentation.screens.readings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingChapterListEntry
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.buildReadingChapterDisplayList
import kotlinx.coroutines.launch
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.components.MultiboxSnackbarHost
import com.hitarashi.multibox.presentation.components.rememberArtworkColorScheme
import com.hitarashi.multibox.presentation.components.rememberModalSheetState
import com.hitarashi.multibox.presentation.screens.video.BrandTonalPillButton
import com.hitarashi.multibox.presentation.screens.video.EpisodicDetailTopBar
import com.hitarashi.multibox.presentation.screens.video.EpisodicOverviewBox
import com.hitarashi.multibox.presentation.screens.video.EpisodicPinnedHeroBackdrop
import com.hitarashi.multibox.presentation.screens.video.ReefinActionSpec
import com.hitarashi.multibox.presentation.screens.video.ReefinQuickActionsBar
import com.hitarashi.multibox.presentation.screens.video.episodicHeroPullRevealBrush
import com.hitarashi.multibox.presentation.screens.video.providerVisualSpec
import com.hitarashi.multibox.presentation.viewmodel.ReadingsHubViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import com.hitarashi.multibox.ui.theme.ShapeCache
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.util.Locale
import kotlin.math.roundToInt

private enum class ChapterFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    DOWNLOADED("Offline")
}

@Composable
fun ReadingDetailScreen(
    seriesKey: String,
    onBackClick: () -> Unit,
    onOpenChapterReader: (seriesKey: String, chapterKey: String) -> Unit,
    onSearchTag: (tag: String) -> Unit = {},
    viewModel: ReadingsHubViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val isDark = LocalMultiboxDarkTheme.current
    val coverOutline = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f)

    val seriesFlow = remember(seriesKey) { viewModel.observeSeriesDetail(seriesKey) }
    val series by seriesFlow.collectAsStateWithLifecycle(initialValue = null)
    val isRefreshingMetadata by viewModel.isRefreshingMetadataState.collectAsStateWithLifecycle()
    val downloadingChapters by viewModel.downloadingChaptersState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessageState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }

    val heroArt = series?.entity?.coverUrl ?: series?.entity?.bannerUrl
    val dynamicScheme = rememberArtworkColorScheme(heroArt)

    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val scrollUpPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat()
            else Float.MAX_VALUE
        }
    }
    val pullFraction = pullToRefreshState.distanceFraction.coerceAtLeast(0f)

    var chapterFilter by rememberSaveable { mutableStateOf(ChapterFilter.ALL) }
    var tagsExpanded by rememberSaveable { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }
    var showArtworkSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = dynamicScheme) {
        val bgColor = MaterialTheme.colorScheme.background
        val heroPullScrimBrush = remember(bgColor) { episodicHeroPullRevealBrush(bgColor) }

        Scaffold(
            snackbarHost = { MultiboxSnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = bgColor
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                val current = series
                if (current == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator(modifier = Modifier.size(44.dp))
                    }
                    EpisodicDetailTopBar(onBackClick = onBackClick, scrimAlpha = 0f)
                } else {
                    val displayChapters = remember(current) { buildReadingChapterDisplayList(current) }
                    val orderedRows = remember(displayChapters, current.chapters, chapterFilter) {
                        when (chapterFilter) {
                            ChapterFilter.ALL -> displayChapters.allItems
                            ChapterFilter.UNREAD -> current.chapters
                                .filter { !(it.progress?.isRead ?: false) }
                                .map { ReadingChapterListEntry.Available(it) }
                            ChapterFilter.DOWNLOADED -> current.chapters
                                .filter { it.isDownloaded }
                                .map { ReadingChapterListEntry.Available(it) }
                        }
                    }

                    val allTags = remember(current.publishers, current.genres, current.tags) {
                        val seen = LinkedHashSet<String>()
                        val result = mutableListOf<Pair<String, Boolean>>()
                        current.publishers.forEach { pub ->
                            val clean = pub.trim()
                            if (clean.isNotBlank() && seen.add(clean.lowercase(Locale.ROOT))) {
                                result += clean to true
                            }
                        }
                        (current.genres + current.tags).forEach { tag ->
                            val clean = tag.trim()
                            if (clean.isNotBlank() && seen.add(clean.lowercase(Locale.ROOT))) {
                                result += clean to false
                            }
                        }
                        result.take(18)
                    }

                    val nextChapter = current.continueChapter

                    ExpressivePullToRefreshBox(
                        isRefreshing = isRefreshingMetadata,
                        onRefresh = { viewModel.refreshSeriesMetadata(seriesKey) },
                        respectStatusBarInset = true,
                        backdropColor = Color.Transparent,
                        backdropBrush = heroPullScrimBrush,
                        state = pullToRefreshState,
                        pinnedBackdrop = { offsetPx, pullFrac ->
                            EpisodicPinnedHeroBackdrop(
                                artworkUrl = current.entity.bannerUrl ?: current.entity.coverUrl,
                                baseHeight = 350.dp,
                                pullOffsetPx = offsetPx,
                                pullFraction = pullFrac,
                                scrollUpPx = scrollUpPx,
                                topScrimAlpha = 0.35f,
                                midScrimStop = 0.50f,
                                midScrimAlpha = 0.55f,
                                endScrimStop = 0.92f,
                                endScrimAlpha = 0.98f
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 96.dp, bottom = 104.dp + navBottom),
                            verticalArrangement = Arrangement.Top,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "header") {
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(120.dp)
                                                .aspectRatio(0.68f)
                                                .clip(AbsoluteSmoothCornerShape(18.dp, 60))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                .border(0.8.dp, coverOutline, AbsoluteSmoothCornerShape(18.dp, 60))
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(current.entity.coverUrl).crossfade(true).build(),
                                                contentDescription = current.entity.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = current.entity.title,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            current.entity.originalTitle?.takeIf {
                                                !it.equals(current.entity.title, ignoreCase = true)
                                            }?.let { orig ->
                                                Text(
                                                    text = orig,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val creators = (current.authors + current.artists).distinct().take(2).joinToString(" · ")
                                            if (creators.isNotBlank()) {
                                                Text(
                                                    text = creators,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                current.entity.rating?.let { rating ->
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Star,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Text(
                                                            text = String.format(Locale.US, "%.1f", rating),
                                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                                val metaLine = buildList {
                                                    current.entity.status?.let {
                                                        add(it.lowercase(Locale.ROOT).replaceFirstChar { c -> c.uppercase() })
                                                    }
                                                    current.entity.releaseYear?.let { add(it.toString()) }
                                                }.joinToString(" · ")
                                                if (metaLine.isNotBlank()) {
                                                    Text(
                                                        text = metaLine,
                                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (current.isAvailableInLibrary) {
                                        ReefinQuickActionsBar(
                                            actions = listOf(
                                                ReefinActionSpec(
                                                    icon = if (current.entity.isInLibrary) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                    label = "Reading List",
                                                    active = current.entity.isInLibrary,
                                                    onClick = { viewModel.toggleLibrary(seriesKey) }
                                                ),
                                                ReefinActionSpec(
                                                    icon = if (current.entity.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    label = "Favorite",
                                                    active = current.entity.isFavorite,
                                                    onClick = { viewModel.toggleFavorite(seriesKey) }
                                                ),
                                                ReefinActionSpec(
                                                    icon = if (current.entity.userRating != null) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                                    label = current.entity.userRating?.let { "Rated $it/10" } ?: "Rate",
                                                    active = current.entity.userRating != null,
                                                    onClick = { showRatingDialog = true }
                                                ),
                                                ReefinActionSpec(
                                                    icon = Icons.Rounded.Download,
                                                    label = if (current.downloadedCount > 0) "Offline (${current.downloadedCount})" else "Download",
                                                    active = current.downloadedCount > 0,
                                                    onClick = { showDownloadSheet = true }
                                                )
                                            )
                                        )
                                    }
                                }
                            }

                            if (current.providerRatings.isNotEmpty() || current.entity.userRating != null) {
                                item(key = "ratings_row") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    ) {
                                        current.entity.userRating?.let { myScore ->
                                            item(key = "my_score") {
                                                BrandTonalPillButton(
                                                    label = "You $myScore/10",
                                                    brandColor = MaterialTheme.colorScheme.primary,
                                                    onClick = { showRatingDialog = true },
                                                    fallbackIcon = Icons.Rounded.Star,
                                                    fallbackTint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        items(current.providerRatings, key = { it.provider }) { r ->
                                            val spec = providerVisualSpec(r.provider)
                                            BrandTonalPillButton(
                                                label = r.scoreText,
                                                brandColor = spec.brandColor,
                                                iconRes = spec.iconRes,
                                                fallbackIcon = Icons.Rounded.Star,
                                                fallbackTint = spec.accentTextColor,
                                                enabled = !r.pageUrl.isNullOrBlank(),
                                                contentDescription = "${spec.displayName} ${r.scoreText}",
                                                onClick = {
                                                    r.pageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                                        runCatching { uriHandler.openUri(url) }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            current.entity.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                                item(key = "overview") {
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 16.dp)
                                    ) {
                                        EpisodicOverviewBox(text = overview, maxCollapsedLines = 3)
                                    }
                                }
                            }

                            if (allTags.isNotEmpty()) {
                                item(key = "tags_section") {
                                    ReadingExpandableTagsSection(
                                        tags = allTags,
                                        expanded = tagsExpanded,
                                        onToggleExpanded = { tagsExpanded = !tagsExpanded },
                                        onTagClick = { tag ->
                                            viewModel.requestSearchTag(tag)
                                            onSearchTag(tag)
                                        },
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    )
                                }
                            }

                            if (!current.isAvailableInLibrary) {
                                item(key = "not_available_yet") {
                                    Column(
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val countPrefix = current.entity.chaptersCount?.let { "$it Chapters · " }.orEmpty()
                                        Text(
                                            text = "${countPrefix}Not available yet",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            shape = AbsoluteSmoothCornerShape(22.dp, 60),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                            modifier = Modifier.fillMaxWidth()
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
                                                    text = "This title isn't in your library yet. Refresh library to check again.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                FilledTonalButton(
                                                    onClick = { viewModel.refreshSeriesMetadata(seriesKey) },
                                                    enabled = !isRefreshingMetadata,
                                                    shape = CircleShape
                                                ) {
                                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Refresh Library")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                item(key = "chapters_header") {
                                    Column(
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val statusText = if (displayChapters.missingCount > 0) {
                                                val n = displayChapters.missingCount
                                                "$n missing chapter${if (n == 1) "" else "s"}"
                                            } else {
                                                nextChapter?.let { "Next ${it.compactCodeLabel}" } ?: "Completed"
                                            }
                                            Text(
                                                text = "${current.totalChaptersCount} Chapters · $statusText",
                                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = if (displayChapters.missingCount > 0) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground
                                                }
                                            )
                                        }

                                        val filters = ChapterFilter.entries
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                                        ) {
                                            filters.forEachIndexed { index, filter ->
                                                val selected = chapterFilter == filter
                                                ToggleButton(
                                                    checked = selected,
                                                    onCheckedChange = { chapterFilter = filter },
                                                    shapes = when (index) {
                                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                                        filters.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                                    },
                                                    colors = ToggleButtonDefaults.colors(
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(40.dp)
                                                ) {
                                                    Text(
                                                        text = filter.label,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (orderedRows.isEmpty()) {
                                    item(key = "chapters_empty") {
                                        Surface(
                                            shape = AbsoluteSmoothCornerShape(22.dp, 60),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(22.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .background(MaterialTheme.colorScheme.primaryContainer, ShapeCache.expressiveHero),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                                Text(
                                                    text = "No chapters in ${chapterFilter.label}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (chapterFilter != ChapterFilter.ALL) {
                                                    FilledTonalButton(
                                                        onClick = { chapterFilter = ChapterFilter.ALL },
                                                        shape = CircleShape
                                                    ) {
                                                        Text("Show All Chapters")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = orderedRows,
                                        key = { _, entry -> entry.stableKey },
                                        contentType = { _, entry ->
                                            when (entry) {
                                                is ReadingChapterListEntry.Available -> "reading_chapter"
                                                is ReadingChapterListEntry.Missing -> "missing_chapter"
                                            }
                                        }
                                    ) { idx, entry ->
                                        val rowMod = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = if (idx < orderedRows.lastIndex) 2.dp else 0.dp)
                                        when (entry) {
                                            is ReadingChapterListEntry.Available -> {
                                                val chapter = entry.item
                                                ReadingChapterRow(
                                                    chapter = chapter,
                                                    index = idx,
                                                    totalCount = orderedRows.size,
                                                    isDownloading = chapter.entity.chapterKey in downloadingChapters,
                                                    onClick = { onOpenChapterReader(seriesKey, chapter.entity.chapterKey) },
                                                    onToggleRead = {
                                                        val nextRead = !(chapter.progress?.isRead ?: false)
                                                        viewModel.markChapterRead(seriesKey, chapter.entity.chapterKey, nextRead)
                                                    },
                                                    onDownloadClick = {
                                                        if (chapter.isDownloaded) viewModel.removeDownload(chapter.entity.chapterKey)
                                                        else viewModel.downloadChapter(chapter.entity.chapterKey)
                                                    },
                                                    modifier = rowMod
                                                )
                                            }

                                            is ReadingChapterListEntry.Missing -> {
                                                MissingReadingChapterRow(
                                                    chapter = entry,
                                                    index = idx,
                                                    totalCount = orderedRows.size,
                                                    onClick = {
                                                        scope.launch {
                                                            snackbarHostState.currentSnackbarData?.dismiss()
                                                            snackbarHostState.showSnackbar("Chapter ${entry.compactCodeLabel} is missing / not available yet")
                                                        }
                                                    },
                                                    modifier = rowMod
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    EpisodicDetailTopBar(
                        onBackClick = onBackClick,
                        onChangeArtworkClick = if (current.isAvailableInLibrary) ({ showArtworkSheet = true }) else null,
                        scrimAlpha = if (pullFraction > 0f) 0f else (scrollUpPx / 180f).coerceIn(0f, 1f)
                    )

                    if (current.isAvailableInLibrary && nextChapter != null) {
                        val fabLabel = if (current.latestProgress != null) {
                            "Resume ${nextChapter.compactCodeLabel}"
                        } else {
                            "Start ${nextChapter.compactCodeLabel}"
                        }
                        val fabExpanded by remember {
                            derivedStateOf {
                                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 220
                            }
                        }
                        ExtendedFloatingActionButton(
                            onClick = { onOpenChapterReader(seriesKey, nextChapter.entity.chapterKey) },
                            expanded = fabExpanded,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = fabLabel
                                )
                            },
                            text = {
                                Text(
                                    text = fabLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 16.dp, bottom = 16.dp)
                        )
                    }
                }

                if (showRatingDialog && series != null) {
                    RatingPickerDialog(
                        currentRating = series?.entity?.userRating ?: 8,
                        onSelectRating = { score ->
                            showRatingDialog = false
                            viewModel.setUserRating(seriesKey, score)
                        },
                        onClearRating = {
                            showRatingDialog = false
                            viewModel.setUserRating(seriesKey, null)
                        },
                        onDismiss = { showRatingDialog = false }
                    )
                }

                if (showArtworkSheet && series != null) {
                    ReadingArtworkPickerSheet(
                        series = series!!,
                        onSelectArtwork = { kind, url ->
                            viewModel.updateSeriesArtwork(seriesKey, kind, url)
                        },
                        onDismiss = { showArtworkSheet = false }
                    )
                }

                if (showDownloadSheet && series != null) {
                    KomikkuDownloadSheet(
                        downloadedCount = series!!.downloadedCount,
                        unreadCount = (series!!.totalChaptersCount - series!!.readChaptersCount).coerceAtLeast(0),
                        onDownloadCount = { count ->
                            showDownloadSheet = false
                            viewModel.downloadUnreadBatch(seriesKey, limit = count)
                        },
                        onRemoveDownloads = {
                            showDownloadSheet = false
                            viewModel.removeSeriesDownloads(seriesKey)
                        },
                        onDismiss = { showDownloadSheet = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingExpandableTagsSection(
    tags: List<Pair<String, Boolean>>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        if (!expanded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(tags, key = { it.first }) { (label, highlighted) ->
                        MetadataTagChip(
                            label = label,
                            highlighted = highlighted,
                            onClick = { onTagClick(label) }
                        )
                    }
                }
                if (tags.size > 3) {
                    Surface(
                        onClick = onToggleExpanded,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Show all tags",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                tags.forEach { (label, highlighted) ->
                    MetadataTagChip(
                        label = label,
                        highlighted = highlighted,
                        onClick = { onTagClick(label) }
                    )
                }
                Surface(
                    onClick = onToggleExpanded,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Less",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandLess,
                            contentDescription = "Collapse tags",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingChapterRow(
    chapter: ReadingChapterItem,
    index: Int,
    totalCount: Int,
    isDownloading: Boolean,
    onClick: () -> Unit,
    onToggleRead: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRead = chapter.progress?.isRead == true
    val prog = chapter.progress
    val alpha = if (isRead) 0.52f else 1f
    val subtitleParts = remember(
        chapter.entity.releaseGroup,
        chapter.entity.colorMode,
        prog?.isRead,
        prog?.currentPage,
        prog?.totalPages
    ) {
        buildList {
            chapter.entity.releaseGroup?.takeIf { it.isNotBlank() }?.let(::add)
            chapter.entity.colorMode?.let { add(if (it == "bnw") "B&W" else "Color") }
            if (prog != null && !prog.isRead && prog.totalPages > 0) {
                add("Page ${prog.currentPage + 1}/${prog.totalPages}")
            }
        }.joinToString(" · ")
    }

    val containerBg = when {
        prog != null && !prog.isRead -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        isRead -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val rowShape = ListItemDefaults.segmentedShapes(index = index, count = totalCount).shape

    Surface(
        shape = rowShape,
        color = containerBg,
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onToggleRead
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = chapter.compactRowTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = if (isRead) FontWeight.Normal else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleParts.isNotBlank()) {
                    Text(
                        text = subtitleParts,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (prog != null && !prog.isRead && prog.totalPages > 0) {
                    val frac = ((prog.currentPage + 1).toFloat() / prog.totalPages.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                    )
                }
            }

            IconButton(onClick = onDownloadClick, modifier = Modifier.size(44.dp)) {
                when {
                    isDownloading -> LoadingIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    chapter.isDownloaded -> Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove offline",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download offline",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingReadingChapterRow(
    chapter: ReadingChapterListEntry.Missing,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowShape = ListItemDefaults.segmentedShapes(index = index, count = totalCount).shape
    Surface(
        onClick = onClick,
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = chapter.compactRowTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Missing chapter · Not available yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Missing chapter",
                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MetadataTagChip(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun KomikkuDownloadSheet(
    downloadedCount: Int,
    unreadCount: Int,
    onDownloadCount: (Int) -> Unit,
    onRemoveDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    val downloadOptions = remember(unreadCount) {
        buildList {
            add("Next 1 chapter" to 1)
            add("Next 5 chapters" to 5)
            add("Next 10 chapters" to 10)
            add("Next 25 chapters" to 25)
            if (unreadCount > 0) {
                add("All unread ($unreadCount)" to Int.MAX_VALUE)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Download Chapters",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val totalRows = downloadOptions.size + if (downloadedCount > 0) 1 else 0
                downloadOptions.forEachIndexed { idx, (label, limit) ->
                    SegmentedListItem(
                        onClick = { onDownloadCount(limit) },
                        shapes = ListItemDefaults.segmentedShapes(index = idx, count = totalRows),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        content = { Text(label, fontWeight = FontWeight.Medium) }
                    )
                }
                if (downloadedCount > 0) {
                    SegmentedListItem(
                        onClick = onRemoveDownloads,
                        shapes = ListItemDefaults.segmentedShapes(
                            index = downloadOptions.size,
                            count = totalRows
                        ),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                        ),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        content = {
                            Text(
                                text = "Remove all downloaded ($downloadedCount)",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingArtworkPickerSheet(
    series: ReadingSeriesUiModel,
    onSelectArtwork: (MediaArtworkKind, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val availableKinds = remember { listOf(MediaArtworkKind.POSTER, MediaArtworkKind.BANNER) }
    var activeKind by remember { mutableStateOf(MediaArtworkKind.POSTER) }
    var customUrl by remember(activeKind) { mutableStateOf("") }

    val currentUrlForKind = when (activeKind) {
        MediaArtworkKind.POSTER, MediaArtworkKind.THUMB, MediaArtworkKind.LOGO -> series.entity.coverUrl
        MediaArtworkKind.BANNER, MediaArtworkKind.BACKDROP -> series.entity.bannerUrl
    }

    val candidates = remember(series.artworkOptions, series.entity.coverUrl, series.entity.bannerUrl, activeKind) {
        buildList<MediaArtworkOption> {
            series.artworkOptions.filter { it.kind == activeKind }.forEach { opt ->
                if (none { it.url == opt.url }) add(opt)
            }
            if (activeKind == MediaArtworkKind.BANNER) {
                series.artworkOptions.filter { it.kind == MediaArtworkKind.BACKDROP }.forEach { alt ->
                    if (none { it.url == alt.url }) add(alt.copy(kind = MediaArtworkKind.BANNER))
                }
            }
            currentUrlForKind?.takeIf { u -> none { it.url == u } }?.let { url ->
                add(MediaArtworkOption(activeKind, "Current", url))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Customize Artwork",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableKinds.forEach { kind ->
                    val selected = activeKind == kind
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { activeKind = kind },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text(kind.displayLabel)
                    }
                }
            }

            if (candidates.isEmpty()) {
                Text(
                    text = "No fetched ${activeKind.displayLabel.lowercase()} candidates yet. Paste a custom URL below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val aspect = if (activeKind == MediaArtworkKind.POSTER) 0.67f else 2.4f
                val itemWidth = if (activeKind == MediaArtworkKind.POSTER) 118.dp else 220.dp
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(candidates, key = { "${it.source}:${it.url}" }) { option ->
                        val selected = option.url == currentUrlForKind
                        Surface(
                            onClick = { onSelectArtwork(activeKind, option.url) },
                            shape = AbsoluteSmoothCornerShape(14.dp, 60),
                            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.width(itemWidth)
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(option.url).crossfade(true).build(),
                                        contentDescription = option.source,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = if (selected) "${option.source} · Active" else option.source,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("Custom ${activeKind.displayLabel} URL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSelectArtwork(activeKind, customUrl)
                        customUrl = ""
                    },
                    enabled = customUrl.isNotBlank()
                ) {
                    Text("Apply")
                }
            }
        }
    }
}

@Composable
private fun RatingPickerDialog(
    currentRating: Int,
    onSelectRating: (Int) -> Unit,
    onClearRating: () -> Unit,
    onDismiss: () -> Unit
) {
    var scoreFloat by remember { mutableFloatStateOf(currentRating.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate Series", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${scoreFloat.roundToInt()} / 10",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = scoreFloat,
                    onValueChange = { scoreFloat = it },
                    valueRange = 1f..10f,
                    steps = 8
                )
                Text(
                    text = "Saved to your connected trackers (AniList, MAL, Kitsu, MangaUpdates, Shikimori, Bangumi & MangaDex).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = { onSelectRating(scoreFloat.roundToInt()) }, shape = CircleShape) {
                Text("Save Score")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClearRating) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
