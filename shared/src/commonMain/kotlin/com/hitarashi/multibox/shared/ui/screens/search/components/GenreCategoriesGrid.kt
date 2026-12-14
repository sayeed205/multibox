@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.hitarashi.multibox.shared.ui.screens.search.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.hitarashi.multibox.data.model.Genre
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.GenreThemeUtils
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.browse_by_genre
import multibox.shared.generated.resources.cd_genre_illustration
import multibox.shared.generated.resources.cd_toggle_grid_list
import multibox.shared.generated.resources.no_genres_available
import multibox.shared.generated.resources.presentation_batch_g_cd_selected
import org.jetbrains.compose.resources.stringResource

@Composable
fun GenreCategoriesGrid(
    genres: ImmutableList<Genre>,
    onGenreClick: (Genre) -> Unit,
    playerViewModel: SharedPlayerViewModel,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    selectedGenreIds: Set<String> = emptySet(),
    onGenreLongPress: (Genre) -> Unit = {},
    onGenreSelectionToggle: (Genre) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null },
    showHeader: Boolean = true,
    showSongCount: Boolean = false,
    horizontalPadding: Dp = 18.dp,
    contentPadding: PaddingValues? = null,
    gridState: LazyGridState = rememberLazyGridState()
) {
    if (genres.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(Res.string.no_genres_available), style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    val isGridView by playerViewModel.isGenreGridView.collectAsStateWithLifecycle()
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isMediumWidth = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val isExpandedWidth = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val genreColumns = when {
        isGridView && isExpandedWidth -> 4
        isGridView && isMediumWidth -> 3
        isGridView -> 2
        isMediumWidth -> 2
        else -> 1
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(genreColumns),
        state = gridState,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPadding)
            .clip(
                AbsoluteSmoothCornerShape(
                    cornerRadiusTR = 24.dp,
                    smoothnessAsPercentTR = 70,
                    cornerRadiusTL = 24.dp,
                    smoothnessAsPercentTL = 70,
                    cornerRadiusBR = 0.dp,
                    smoothnessAsPercentBR = 70,
                    cornerRadiusBL = 0.dp,
                    smoothnessAsPercentBL = 70
                )
            ),
        contentPadding = contentPadding ?: PaddingValues(top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeader) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.browse_by_genre),
                        style = MaterialTheme.typography.titleLarge
                    )

                    val cornerAnim by animateFloatAsState(
                        targetValue = if (!isGridView) 12f else 50f,
                        label = "shapeAnimation"
                    )

                    FilledIconButton(
                        onClick = { playerViewModel.toggleGenreViewMode() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = RoundedCornerShape(cornerAnim.dp)
                    ) {
                        SymbolIcon(
                            symbol = if (isGridView) MaterialSymbols.ViewAgenda else MaterialSymbols.GridView,
                            contentDescription = stringResource(Res.string.cd_toggle_grid_list)
                        )
                    }
                }
            }
        }
        items(genres, key = { it.id }) { genre ->
            GenreCard(
                genre = genre,
                onClick = { onGenreClick(genre) },
                isGridView = isGridView,
                isSelectionMode = isSelectionMode,
                isSelected = genre.id in selectedGenreIds,
                selectionIndex = getSelectionIndex(genre.id),
                onLongPress = { onGenreLongPress(genre) },
                onSelectionToggle = { onGenreSelectionToggle(genre) },
                showSongCount = showSongCount
            )
        }
    }
}

@Composable
private fun GenreCard(
    genre: Genre,
    onClick: () -> Unit,
    isGridView: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    selectionIndex: Int?,
    onLongPress: () -> Unit,
    onSelectionToggle: () -> Unit,
    showSongCount: Boolean
) {
    val isDark = isSystemInDarkTheme()
    val themeColor = remember(genre, isDark) {
        GenreThemeUtils.getGenreThemeColor(
            genre = genre,
            isDark = isDark,
            fallbackGenreId = genre.id
        )
    }
    val backgroundColor = themeColor.container
    val onBackgroundColor = themeColor.onContainer

    val shape = RoundedCornerShape(20.dp)
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.98f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "genreCardSelectionScale"
    )
    val selectionBorderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "genreCardSelectionBorder"
    )

    val cardModifier = if (isGridView) {
        Modifier.aspectRatio(1.2f)
    } else {
        Modifier.fillMaxWidth().height(100.dp)
    }

    Card(
        modifier = cardModifier
            .scale(selectionScale)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = selectionBorderWidth,
                        color = MaterialTheme.colorScheme.primary,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .combinedClickable(
                onClick = if (isSelectionMode) onSelectionToggle else onClick,
                onLongClick = onLongPress
            ),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = backgroundColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(backgroundColor)
        ) {
            val titleStartPadding = 14.dp
            val titleEndPadding = if (isGridView) 14.dp else 96.dp
            val titlePresentation = GenreTypography.resolveTitlePresentationFast(
                genreId = genre.id,
                genreName = genre.name,
                isGridView = isGridView
            )

            Box(
                modifier = Modifier
                    .size(86.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = GenreIconProvider.getGenreSymbol(genre.name),
                    contentDescription = stringResource(Res.string.cd_genre_illustration),
                    tint = onBackgroundColor,
                    size = 78.dp,
                    filled = true,
                    modifier = Modifier.alpha(0.32f)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = titleStartPadding, top = 14.dp, end = titleEndPadding),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Text(
                    text = titlePresentation.text,
                    style = titlePresentation.style,
                    color = onBackgroundColor,
                    autoSize = titlePresentation.autoSize,
                    maxLines = titlePresentation.maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showSongCount && genre.songCount > 0) {
                    Text(
                        text = formatSongCount(genre.songCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = onBackgroundColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectionIndex != null && selectionIndex >= 0) {
                        Text(
                            text = selectionIndex.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        SymbolIcon(
                            symbol = MaterialSymbols.CheckCircle,
                            contentDescription = stringResource(Res.string.presentation_batch_g_cd_selected),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            size = 28.dp,
                            filled = true
                        )
                    }
                }
            }
        }
    }
}
