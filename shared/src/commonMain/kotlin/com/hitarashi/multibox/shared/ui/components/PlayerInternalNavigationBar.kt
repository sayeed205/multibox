package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon

data class MultiboxNavDestination(
    val id: String,
    val label: String,
    val symbol: MaterialSymbol
)

internal val FloatingNavBarHeight = 64.dp
private val FloatingNavItemHeight = 48.dp
internal val FloatingNavBarShadow = 6.dp
internal val FloatingNavBarVerticalPadding = 8.dp
internal val FloatingNavBarOccupiedContentHeight =
    FloatingNavBarHeight + FloatingNavBarVerticalPadding * 2
internal val MaxNavigationBarBottomInset = 96.dp

internal fun sanitizeNavigationBarBottomInset(systemNavBarInset: Dp): Dp {
    if (!systemNavBarInset.value.isFinite()) return 0.dp
    return systemNavBarInset.coerceIn(0.dp, MaxNavigationBarBottomInset)
}

internal fun calculatePlayerSheetCollapsedTargetY(
    containerHeightPx: Float,
    collapsedContentHeightPx: Float,
    bottomMarginPx: Float,
    bottomSpacerPx: Float
): Float {
    val safeContainerHeightPx = containerHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeCollapsedContentHeightPx = collapsedContentHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomMarginPx = bottomMarginPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomSpacerPx = bottomSpacerPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val maxTargetY = (safeContainerHeightPx - safeCollapsedContentHeightPx).coerceAtLeast(0f)

    return (safeContainerHeightPx - safeCollapsedContentHeightPx - safeBottomMarginPx - safeBottomSpacerPx)
        .coerceIn(0f, maxTargetY)
}

fun resolveNavBarOccupiedHeight(
    systemNavBarInset: Dp,
    compactMode: Boolean = false,
    useNavigationRail: Boolean = false
): Dp = if (useNavigationRail) 0.dp else FloatingNavBarOccupiedContentHeight + systemNavBarInset

/**
 * Metrolist-style floating pill bottom navigation: primary destinations live inside a left
 * circular-ended capsule while Search sits in an independent circular action button on the right.
 */
@Composable
fun FloatingNavigationBar(
    destinations: List<MultiboxNavDestination>,
    selectedDestinationId: String?,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier,
    searchDestinationId: String = "search",
    onSearchIconDoubleTap: () -> Unit = {}
) {
    val pillItems = remember(destinations, searchDestinationId) {
        destinations.filter { it.id != searchDestinationId }
    }
    val searchItem = remember(destinations, searchDestinationId) {
        destinations.firstOrNull { it.id == searchDestinationId }
    }
    val navigationEnabled = selectedDestinationId != null

    Row(
        modifier = modifier
            .wrapContentWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = FloatingNavBarVerticalPadding,
                bottom = FloatingNavBarVerticalPadding
            ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .wrapContentWidth()
                .height(FloatingNavBarHeight),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = FloatingNavBarShadow
        ) {
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pillItems.forEach { item ->
                    val isSelected = navigationEnabled && item.id == selectedDestinationId
                    FloatingNavigationItem(
                        item = item,
                        selected = isSelected,
                        onClick = {
                            if (navigationEnabled && !isSelected) {
                                onSelectDestination(item.id)
                            }
                        }
                    )
                }
            }
        }

        if (searchItem != null) {
            val isSearchSelected = navigationEnabled && searchItem.id == selectedDestinationId
            val containerColor by animateColorAsState(
                targetValue = if (isSearchSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                label = "floatingSearchContainer"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSearchSelected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                label = "floatingSearchContent"
            )
            Surface(
                onClick = {
                    if (!navigationEnabled) return@Surface
                    if (!isSearchSelected) {
                        onSelectDestination(searchItem.id)
                    }
                    onSearchIconDoubleTap()
                },
                modifier = Modifier.size(FloatingNavBarHeight),
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                shadowElevation = FloatingNavBarShadow
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    SymbolIcon(
                        symbol = searchItem.symbol,
                        contentDescription = searchItem.label,
                        tint = contentColor,
                        filled = isSearchSelected
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavigationItem(
    item: MultiboxNavDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f)
        },
        label = "floatingItemIndicator"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "floatingItemContent"
    )

    Row(
        modifier = modifier
            .height(FloatingNavItemHeight)
            .clip(CircleShape)
            .background(indicatorColor)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple()
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn() + expandHorizontally(
                spring(dampingRatio = 0.9f, stiffness = 700f)
            ),
            exit = fadeOut() + shrinkHorizontally(
                spring(dampingRatio = 0.9f, stiffness = 700f)
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SymbolIcon(
                    symbol = item.symbol,
                    contentDescription = null,
                    tint = contentColor,
                    filled = true
                )
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            text = item.label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
