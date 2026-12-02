@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.presentation.components.ConnectedToggleButtonRow
import com.hitarashi.multibox.presentation.components.ExpressivePullToRefreshBox
import com.hitarashi.multibox.presentation.viewmodel.PersonDetailViewModel
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import kotlinx.collections.immutable.toImmutableList
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.time.LocalDate
import java.time.Period
import java.util.Locale

private enum class AllCreditsTab(val label: String) {
    ALL("All"),
    ACTING("Acting"),
    CREW("Crew")
}

@Composable
fun PersonDetailScreen(
    onBackClick: () -> Unit,
    onOpenTitle: (titleKey: String) -> Unit,
    viewModel: PersonDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val personSchemePair by viewModel.personColorScheme.collectAsStateWithLifecycle()
    val isDarkTheme = LocalMultiboxDarkTheme.current
    val baseScheme = MaterialTheme.colorScheme
    val dynamicScheme = remember(personSchemePair, isDarkTheme, baseScheme) {
        personSchemePair?.let { if (isDarkTheme) it.dark else it.light } ?: baseScheme
    }

    MaterialTheme(colorScheme = dynamicScheme) {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val isDark = LocalMultiboxDarkTheme.current
        val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)
        val profile = uiState.profile

        val listState = rememberLazyListState()
        val pullToRefreshState = rememberPullToRefreshState()
        val pullFraction = pullToRefreshState.distanceFraction.coerceAtLeast(0f)
        val heroScrollUpPx by remember {
            derivedStateOf {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    Float.MAX_VALUE
                }
            }
        }
        val surfaceBg = MaterialTheme.colorScheme.surface
        val heroPullScrimBrush = remember(surfaceBg) {
            episodicHeroPullRevealBrush(surfaceBg)
        }

        var showAllCredits by remember { mutableStateOf(false) }
        var selectedCreditsTab by remember { mutableStateOf(AllCreditsTab.ALL) }

        val displayedOtherCredits = remember(
            uiState.otherActingCredits,
            uiState.otherCrewCredits,
            selectedCreditsTab
        ) {
            when (selectedCreditsTab) {
                AllCreditsTab.ALL -> uiState.otherActingCredits + uiState.otherCrewCredits
                AllCreditsTab.ACTING -> uiState.otherActingCredits
                AllCreditsTab.CREW -> uiState.otherCrewCredits
            }
        }
        val totalOtherCount = uiState.otherActingCredits.size + uiState.otherCrewCredits.size

        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface
        ) { innerPadding ->
            ExpressivePullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refresh() },
                respectStatusBarInset = true,
                backdropColor = Color.Transparent,
                backdropBrush = heroPullScrimBrush,
                state = pullToRefreshState,
                pinnedBackdrop = { offsetPx, pullFrac ->
                    EpisodicPinnedHeroBackdrop(
                        artworkUrl = profile?.fanartUrl ?: uiState.previewHeadshotUrl,
                        baseHeight = 220.dp,
                        pullOffsetPx = offsetPx,
                        pullFraction = pullFrac,
                        scrollUpPx = heroScrollUpPx
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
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
                        item(key = "person_hero_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(top = 64.dp, start = 16.dp, end = 16.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(112.dp)
                                        .aspectRatio(0.75f)
                                        .clip(AbsoluteSmoothCornerShape(18.dp, 60))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(18.dp, 60)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val portraitUrl = uiState.previewHeadshotUrl
                                    var imgFailed by remember(portraitUrl) { mutableStateOf(false) }
                                    if (!portraitUrl.isNullOrBlank() && !imgFailed) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(portraitUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = uiState.displayName,
                                            contentScale = ContentScale.Crop,
                                            onError = { imgFailed = true },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    profile?.knownForDepartment?.let { dept ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = dept,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = uiState.displayName,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val birthLine = remember(profile?.birthday, profile?.deathday) {
                                        formatLifeDates(profile?.birthday, profile?.deathday)
                                    }
                                    if (birthLine != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Cake,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = birthLine,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    profile?.birthplace?.takeIf { it.isNotBlank() }?.let { place ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Place,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = place,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val bio = profile?.biography?.takeIf { it.isNotBlank() }
                        val externalLinks = buildPersonLinks(profile)
                        if (bio != null || externalLinks.isNotEmpty()) {
                            item(key = "person_bio_and_links") {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (bio != null) {
                                        EpisodicOverviewBox(text = bio, maxCollapsedLines = 4)
                                    }
                                    if (externalLinks.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            externalLinks.forEach { (label, url) ->
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { runCatching { uriHandler.openUri(url) } }
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isLoading && profile == null) {
                            item(key = "person_loading") {
                                PersonProfileSkeleton(
                                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
                                )
                            }
                        } else if (uiState.errorMessage != null && profile == null) {
                            item(key = "person_error") {
                                Card(
                                    shape = AbsoluteSmoothCornerShape(18.dp, 60),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = uiState.errorMessage!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        } else {
                            item(key = "person_library_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "In Your Library",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = uiState.inLibraryCredits.size.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            if (uiState.inLibraryCredits.isEmpty()) {
                                item(key = "person_library_empty") {
                                    Surface(
                                        shape = AbsoluteSmoothCornerShape(18.dp, 60),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        Text(
                                            text = "No matching shows, movies, or anime are currently in your library.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            } else {
                                item(key = "person_library_segmented_group") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        uiState.inLibraryCredits.forEachIndexed { index, entry ->
                                            PersonLibraryCreditRow(
                                                entry = entry,
                                                index = index,
                                                totalCount = uiState.inLibraryCredits.size,
                                                onClick = {
                                                    entry.matchedLibraryTitleKey?.let(onOpenTitle)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (totalOtherCount > 0) {
                                item(key = "person_all_credits_toggle") {
                                    Surface(
                                        shape = AbsoluteSmoothCornerShape(18.dp, 60),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clip(AbsoluteSmoothCornerShape(18.dp, 60))
                                            .clickable { showAllCredits = !showAllCredits }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "All Credits",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "$totalOtherCount additional ${if (totalOtherCount == 1) "credit" else "credits"}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(
                                                imageVector = if (showAllCredits) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = if (showAllCredits) "Collapse" else "Expand",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                item(key = "person_all_credits_body") {
                                    AnimatedVisibility(
                                        visible = showAllCredits,
                                        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
                                    ) {
                                        Column(
                                            modifier = Modifier.animateContentSize(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            val availableTabs = remember(
                                                totalOtherCount,
                                                uiState.otherActingCredits.size,
                                                uiState.otherCrewCredits.size
                                            ) {
                                                AllCreditsTab.entries.filter { tab ->
                                                    when (tab) {
                                                        AllCreditsTab.ALL -> true
                                                        AllCreditsTab.ACTING -> uiState.otherActingCredits.isNotEmpty()
                                                        AllCreditsTab.CREW -> uiState.otherCrewCredits.isNotEmpty()
                                                    }
                                                }
                                            }
                                            val tabLabels = remember(
                                                availableTabs,
                                                totalOtherCount,
                                                uiState.otherActingCredits.size,
                                                uiState.otherCrewCredits.size
                                            ) {
                                                availableTabs.map { tab ->
                                                    val count = when (tab) {
                                                        AllCreditsTab.ALL -> totalOtherCount
                                                        AllCreditsTab.ACTING -> uiState.otherActingCredits.size
                                                        AllCreditsTab.CREW -> uiState.otherCrewCredits.size
                                                    }
                                                    "${tab.label} ($count)"
                                                }.toImmutableList()
                                            }
                                            if (availableTabs.size > 1) {
                                                ConnectedToggleButtonRow(
                                                    labels = tabLabels,
                                                    selectedIndex = availableTabs.indexOf(selectedCreditsTab).coerceAtLeast(0),
                                                    onSelect = { idx ->
                                                        availableTabs.getOrNull(idx)?.let { selectedCreditsTab = it }
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp)
                                                )
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                displayedOtherCredits.forEachIndexed { index, entry ->
                                                    PersonLibraryCreditRow(
                                                        entry = entry,
                                                        index = index,
                                                        totalCount = displayedOtherCredits.size,
                                                        onClick = if (entry.isInLibrary) {
                                                            { entry.matchedLibraryTitleKey?.let(onOpenTitle) }
                                                        } else {
                                                            null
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

                    EpisodicDetailTopBar(
                        onBackClick = onBackClick,
                        scrimAlpha = (1f - (pullFraction / 0.25f)).coerceIn(0f, 1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonLibraryCreditRow(
    entry: PersonCreditEntry,
    index: Int,
    totalCount: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalMultiboxDarkTheme.current
    val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)
    val inLib = entry.isInLibrary
    val segmentedShapes = ListItemDefaults.segmentedShapes(index = index, count = totalCount)
    val segmentedColors = ListItemDefaults.segmentedColors(
        containerColor = if (inLib) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    )

    val leadingThumb: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(0.67f)
                .clip(AbsoluteSmoothCornerShape(10.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(10.dp, 60)),
            contentAlignment = Alignment.Center
        ) {
            val poster = entry.posterUrl ?: entry.backdropUrl
            var failed by remember(poster) { mutableStateOf(false) }
            if (!poster.isNullOrBlank() && !failed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(poster)
                        .crossfade(true)
                        .build(),
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val typeIcon = when (entry.mediaType) {
                    VideoMediaType.MOVIE -> Icons.Rounded.Movie
                    VideoMediaType.ANIME -> Icons.Rounded.AutoAwesome
                    VideoMediaType.SHOW -> Icons.Rounded.Tv
                }
                Icon(
                    imageVector = typeIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    val supportingContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val roleText = if (entry.isCrew) entry.roleOrJob else "as ${entry.roleOrJob}"
            Text(
                text = roleText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (inLib) FontWeight.Medium else FontWeight.Normal,
                color = if (inLib) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val typeBadge = when (entry.matchedLibraryMediaType?.let(VideoMediaType::fromWire) ?: entry.mediaType) {
                    VideoMediaType.MOVIE -> "Movie"
                    VideoMediaType.ANIME -> "Anime"
                    VideoMediaType.SHOW -> "Series"
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = typeBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                entry.releaseYear?.let { yr ->
                    Text(
                        text = yr.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                entry.episodeCount?.takeIf { it > 0 }?.let { eps ->
                    Text(
                        text = "$eps ${if (eps == 1) "ep" else "eps"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                entry.rating?.takeIf { it > 0f }?.let { rating ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", rating),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    val trailingChevron: (@Composable () -> Unit)? = if (onClick != null) {
        {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open ${entry.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    } else null

    val headline: @Composable () -> Unit = {
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = segmentedShapes,
            colors = segmentedColors,
            leadingContent = leadingThumb,
            supportingContent = supportingContent,
            trailingContent = trailingChevron,
            modifier = modifier.fillMaxWidth(),
            content = headline
        )
    } else {
        SegmentedListItem(
            shapes = segmentedShapes,
            colors = segmentedColors,
            leadingContent = leadingThumb,
            supportingContent = supportingContent,
            modifier = modifier.fillMaxWidth(),
            content = headline
        )
    }
}

private fun formatLifeDates(birthdayRaw: String?, deathdayRaw: String?): String? {
    val cleanBirth = birthdayRaw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val birthDate = runCatching { LocalDate.parse(cleanBirth) }.getOrNull() ?: return cleanBirth
    val formattedBirth = formatEpisodicDate(cleanBirth) ?: cleanBirth
    val endDate = deathdayRaw?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: LocalDate.now()
    val age = Period.between(birthDate, endDate).years.takeIf { it in 0..130 }
    return if (deathdayRaw != null && !deathdayRaw.isBlank()) {
        val formattedDeath = formatEpisodicDate(deathdayRaw) ?: deathdayRaw
        if (age != null) "$formattedBirth – $formattedDeath (aged $age)" else "$formattedBirth – $formattedDeath"
    } else {
        if (age != null) "$formattedBirth (age $age)" else formattedBirth
    }
}

private fun buildPersonLinks(
    profile: com.hitarashi.multibox.core.model.media.PersonProfile?
): List<Pair<String, String>> {
    if (profile == null) return emptyList()
    return buildList {
        val imdb = profile.ids.imdb?.takeIf { it.isNotBlank() } ?: profile.socialIds["imdb"]
        if (!imdb.isNullOrBlank()) {
            add("IMDb" to "https://www.imdb.com/name/$imdb/")
        }
        profile.ids.tmdb?.takeIf { it.isNotBlank() }?.let { tmdb ->
            add("TMDb" to "https://www.themoviedb.org/person/$tmdb")
        }
        profile.ids.traktSlug?.takeIf { it.isNotBlank() }?.let { slug ->
            add("Trakt" to "https://trakt.tv/people/$slug")
        }
        profile.socialIds["anilist"]?.takeIf { it.startsWith("http") }?.let { url ->
            add("AniList" to url)
        }
        profile.socialIds["instagram"]?.takeIf { it.isNotBlank() }?.let { handle ->
            val clean = handle.trimStart('@')
            add("Instagram" to "https://www.instagram.com/$clean/")
        }
        profile.homepageUrl?.takeIf { it.startsWith("http") }?.let { home ->
            add("Website" to home)
        }
    }.distinctBy { it.first }
}
