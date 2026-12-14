@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size as GeometrySize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import coil3.size.Size
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_g_list_cd_more_for_title
import multibox.shared.generated.resources.presentation_batch_g_list_cd_selected
import org.jetbrains.compose.resources.stringResource

@Immutable
private data class EnhancedSongAnimationTarget(
    val isHighlighted: Boolean = false,
    val isSelected: Boolean = false
)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private class HighlightMorphShape(
    private val base: CornerBasedShape,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: GeometrySize,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val full = size.minDimension / 2f
        fun corner(cornerSize: CornerSize): CornerSize =
            CornerSize(lerpFloat(cornerSize.toPx(size, density), full, progress))
        return base.copy(
            topStart = corner(base.topStart),
            topEnd = corner(base.topEnd),
            bottomEnd = corner(base.bottomEnd),
            bottomStart = corner(base.bottomStart),
        ).createOutline(size, layoutDirection, density)
    }
}

@Composable
fun EnhancedSongListItem(
    song: Song,
    isPlaying: Boolean,
    isCurrentSong: Boolean = false,
    isLoading: Boolean = false,
    showAlbumArt: Boolean = true,
    albumArtSize: Dp = 50.dp,
    customShape: Shape? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    selectionIndex: Int? = null,
    containerColorOverride: Color? = null,
    showMoreOptionsButton: Boolean = true,
    onLongPress: () -> Unit = {},
    onSwipeToQueue: (() -> Unit)? = null,
    onMoreOptionsClick: (Song) -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val albumArtTargetSizePx = remember(albumArtSize, density) {
        with(density) { albumArtSize.roundToPx().coerceIn(64, 256) }
    }
    val isHighlighted = isCurrentSong && !isLoading
    val transition = updateTransition(
        targetState = EnhancedSongAnimationTarget(
            isHighlighted = isHighlighted,
            isSelected = isSelected
        ),
        label = "EnhancedSongItemTransition"
    )

    val highlightProgress by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 360) },
        label = "highlightProgress"
    ) { state ->
        if (state.isHighlighted) 1f else 0f
    }
    val selectionVisualProgress by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 220) },
        label = "selectionVisualProgress"
    ) { state ->
        if (state.isSelected) 1f else 0f
    }
    val selectionScaleProgress by transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        },
        label = "selectionScaleProgress"
    ) { state ->
        if (state.isSelected) 1f else 0f
    }

    val animatedCornerRadius = lerpDp(24.dp, 50.dp, highlightProgress)
    val animatedAlbumCornerRadius = lerpDp(10.dp, 50.dp, highlightProgress)
    val selectionScale = lerpFloat(1f, 0.98f, selectionScaleProgress)
    val selectionBorderWidth = lerpDp(0.dp, 2.5.dp, selectionVisualProgress)

    val surfaceShape = remember(animatedCornerRadius, customShape, highlightProgress) {
        when {
            customShape == null -> RoundedCornerShape(animatedCornerRadius)
            customShape is CornerBasedShape && highlightProgress > 0f ->
                HighlightMorphShape(customShape, highlightProgress)
            customShape is CornerBasedShape -> customShape
            isHighlighted -> RoundedCornerShape(animatedCornerRadius)
            else -> customShape
        }
    }
    val albumShape = remember(animatedAlbumCornerRadius) {
        RoundedCornerShape(animatedAlbumCornerRadius)
    }

    val colors = MaterialTheme.colorScheme
    val baseContainerColor = containerColorOverride ?: colors.surfaceContainerLow
    val playbackContainerColor = lerpColor(baseContainerColor, colors.primaryContainer, highlightProgress)
    val containerColor = lerpColor(playbackContainerColor, colors.secondaryContainer, selectionVisualProgress)

    val baseContentColor = colors.onSurface
    val playbackContentColor = lerpColor(baseContentColor, colors.onPrimaryContainer, highlightProgress)
    val contentColor = lerpColor(playbackContentColor, colors.onSecondaryContainer, selectionVisualProgress)

    val selectionBorderColor = lerpColor(colors.primary.copy(alpha = 0f), colors.primary, selectionVisualProgress)
    val mvContainerColor = lerpColor(colors.onSurface, colors.primaryContainer, highlightProgress)
    val mvContentColor = lerpColor(colors.surfaceContainerHigh, colors.onPrimaryContainer, highlightProgress)
    val selectionOverlayColor = lerpColor(
        Color.Transparent,
        colors.primary.copy(alpha = 0.7f),
        selectionVisualProgress
    )
    val selectionOverlayContentColor = lerpColor(
        Color.Transparent,
        colors.onPrimary,
        selectionVisualProgress
    )
    val showSelectionDecoration = selectionVisualProgress > 0.001f

    if (isLoading) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(surfaceShape),
            shape = surfaceShape,
            color = containerColorOverride ?: colors.surfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showAlbumArt) {
                    ShimmerBox(
                        modifier = Modifier
                            .size(albumArtSize)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (showAlbumArt) 0.dp else 4.dp)
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.5f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.3f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                ShimmerBox(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                )
            }
        }
    } else {
        SwipeToQueueBox(
            onSwipe = onSwipeToQueue?.takeUnless { isSelectionMode },
            modifier = modifier
        ) { rowModifier ->
            Surface(
                modifier = rowModifier
                    .fillMaxWidth()
                    .scale(selectionScale)
                    .clip(surfaceShape)
                    .then(
                        if (showSelectionDecoration) {
                            Modifier.border(
                                width = selectionBorderWidth,
                                color = selectionBorderColor,
                                shape = surfaceShape
                            )
                        } else {
                            Modifier
                        }
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        if (isSelectionMode) selected = isSelected
                        onClick {
                            if (isSelectionMode) onLongPress() else onClick()
                            true
                        }
                        onLongClick {
                            onLongPress()
                            true
                        }
                    }
                    .pointerInput(isSelectionMode) {
                        detectTapGestures(
                            onTap = { if (isSelectionMode) onLongPress() else onClick() },
                            onLongPress = { onLongPress() }
                        )
                    },
                shape = surfaceShape,
                color = containerColor,
                contentColor = contentColor,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showAlbumArt) {
                        Box(
                            modifier = Modifier
                                .size(albumArtSize)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            SmartImage(
                                model = song.albumArtUriString,
                                contentDescription = null,
                                shape = albumShape,
                                targetSize = Size(albumArtTargetSizePx, albumArtTargetSizePx),
                                modifier = Modifier.fillMaxSize()
                            )

                            if (showSelectionDecoration) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            color = selectionOverlayColor,
                                            shape = albumShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selectionIndex != null && selectionIndex >= 0) {
                                        Text(
                                            text = selectionIndex.toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = selectionOverlayContentColor
                                        )
                                    } else {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.CheckCircle,
                                            contentDescription = stringResource(Res.string.presentation_batch_g_list_cd_selected),
                                            tint = selectionOverlayContentColor,
                                            size = 28.dp
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                    } else {
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        if (isHighlighted && !isSelectionMode) {
                            AutoScrollingText(
                                text = song.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                gradientEdgeColor = containerColor,
                            )
                        } else {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                color = contentColor,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        ArtistLineWithOfflineBadge(
                            text = song.displayArtist,
                            isDownloaded = song.isOfflineDownloaded,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor.copy(alpha = 0.7f),
                            badgeTint = if (isCurrentSong || isSelected) contentColor else MaterialTheme.colorScheme.primary
                        )
                    }

                    val showPlayingIndicator = isCurrentSong && !isSelectionMode
                    val showTrailingAction = showMoreOptionsButton && !isSelectionMode

                    if (showPlayingIndicator) {
                        PlayingEqIcon(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(width = 18.dp, height = 16.dp),
                            color = contentColor,
                            isPlaying = isPlaying
                        )
                    }

                    if (showPlayingIndicator || showTrailingAction) {
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    if (showTrailingAction) {
                        FilledIconButton(
                            onClick = { onMoreOptionsClick(song) },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = mvContentColor,
                                contentColor = mvContainerColor
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .padding(end = 4.dp)
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.MoreVert,
                                contentDescription = stringResource(
                                    Res.string.presentation_batch_g_list_cd_more_for_title,
                                    song.title
                                ),
                                size = 24.dp
                            )
                        }
                    }
                }
            }
        }
    }
}
