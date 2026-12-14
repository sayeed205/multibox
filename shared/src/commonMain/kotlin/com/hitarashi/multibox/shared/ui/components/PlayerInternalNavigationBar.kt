package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.preferences.NavBarStyle
import com.hitarashi.multibox.shared.ui.components.player.MiniPlayerBottomSpacer
import com.hitarashi.multibox.shared.ui.components.player.scoped.CustomNavigationBarItem
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.MiniPlayerHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

data class MultiboxNavDestination(
    val id: String,
    val label: String,
    val symbol: MaterialSymbol
)

internal val NavBarContentHeight = 90.dp
internal val NavBarCompactContentHeight = 64.dp
internal val NavBarContentHeightFullWidth = NavBarContentHeight
private val MainScreenBottomGradientExtraHeight = MiniPlayerHeight + MiniPlayerBottomSpacer + 8.dp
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

internal fun resolveNavBarContentHeight(compactMode: Boolean): Dp =
    if (compactMode) NavBarCompactContentHeight else NavBarContentHeight

internal fun resolveMainScreenBottomGradientHeight(
    compactMode: Boolean,
    useNavigationRail: Boolean = false
): Dp =
    if (useNavigationRail) {
        MiniPlayerHeight + MiniPlayerBottomSpacer + 24.dp
    } else {
        resolveNavBarContentHeight(compactMode) + MainScreenBottomGradientExtraHeight
    }

internal fun resolveNavBarSurfaceHeight(
    navBarStyle: String,
    systemNavBarInset: Dp,
    compactMode: Boolean
): Dp {
    val contentHeight = resolveNavBarContentHeight(compactMode)
    return if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        contentHeight + systemNavBarInset
    } else {
        contentHeight
    }
}

fun resolveNavBarOccupiedHeight(
    systemNavBarInset: Dp,
    compactMode: Boolean = false,
    useNavigationRail: Boolean = false
): Dp = if (useNavigationRail) 0.dp else resolveNavBarContentHeight(compactMode) + systemNavBarInset

@Composable
private fun PlayerInternalNavigationItemsRow(
    destinations: List<MultiboxNavDestination>,
    selectedDestinationId: String?,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp,
    searchDestinationId: String,
    onSearchIconDoubleTap: () -> Unit
) {
    val navBarInsetPadding = sanitizeNavigationBarBottomInset(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    )
    val innerRowPadding = (navBarInsetPadding - bottomBarPadding).coerceAtLeast(0.dp)
    val latestSelectedId by rememberUpdatedState(selectedDestinationId)
    val latestOnSelectDestination by rememberUpdatedState(onSelectDestination)
    val latestOnSearchIconDoubleTap by rememberUpdatedState(onSearchIconDoubleTap)
    val latestNavigationEnabled by rememberUpdatedState(selectedDestinationId != null)

    val rowModifier = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        modifier
            .fillMaxWidth()
            .padding(top = 0.dp, bottom = innerRowPadding, start = 12.dp, end = 12.dp)
    } else {
        modifier
            .padding(start = 10.dp, end = 10.dp, bottom = innerRowPadding)
            .fillMaxWidth()
    }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val scope = rememberCoroutineScope()
        var lastSearchTapMark by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
        destinations.forEach { item ->
            val isSelected = selectedDestinationId != null && selectedDestinationId == item.id
            val selectedColor = MaterialTheme.colorScheme.primary
            val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
            val indicatorColorFromTheme = MaterialTheme.colorScheme.secondaryContainer
            val label = item.label

            val iconLambda: @Composable () -> Unit = remember(item.symbol, label) {
                {
                    SymbolIcon(
                        symbol = item.symbol,
                        contentDescription = label,
                        filled = false
                    )
                }
            }
            val selectedIconLambda: @Composable () -> Unit = remember(item.symbol, label) {
                {
                    SymbolIcon(
                        symbol = item.symbol,
                        contentDescription = label,
                        filled = true
                    )
                }
            }
            val labelLambda: (@Composable () -> Unit)? = if (compactMode) {
                null
            } else {
                remember(label) {
                    { Text(label) }
                }
            }
            val onClickLambda: () -> Unit = remember(item.id, searchDestinationId, scope) {
                click@{
                    if (!latestNavigationEnabled) {
                        lastSearchTapMark = null
                        return@click
                    }

                    val itemId = item.id
                    val isSearchTab = itemId == searchDestinationId
                    val isAlreadySelected = latestSelectedId == itemId

                    if (isSearchTab) {
                        val now = TimeSource.Monotonic.markNow()
                        val prev = lastSearchTapMark
                        val isDoubleTap = prev != null && prev.elapsedNow().inWholeMilliseconds <= 350L
                        lastSearchTapMark = now

                        if (!isAlreadySelected) {
                            latestOnSelectDestination(itemId)
                        }

                        if (isDoubleTap) {
                            lastSearchTapMark = null
                            if (isAlreadySelected) {
                                latestOnSearchIconDoubleTap()
                            } else {
                                scope.launch {
                                    delay(160L)
                                    latestOnSearchIconDoubleTap()
                                }
                            }
                        }
                    } else if (!isAlreadySelected) {
                        lastSearchTapMark = null
                        latestOnSelectDestination(itemId)
                    } else {
                        lastSearchTapMark = null
                    }
                }
            }
            CustomNavigationBarItem(
                modifier = Modifier.weight(1f),
                selected = isSelected,
                onClick = onClickLambda,
                enabled = selectedDestinationId != null,
                compactMode = compactMode,
                icon = iconLambda,
                selectedIcon = selectedIconLambda,
                label = labelLambda,
                contentDescription = label,
                alwaysShowLabel = true,
                selectedIconColor = selectedColor,
                unselectedIconColor = unselectedColor,
                selectedTextColor = selectedColor,
                unselectedTextColor = unselectedColor,
                indicatorColor = indicatorColorFromTheme
            )
        }
    }
}

@Composable
fun PlayerInternalNavigationBar(
    destinations: List<MultiboxNavDestination>,
    selectedDestinationId: String?,
    onSelectDestination: (String) -> Unit,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp = 0.dp,
    searchDestinationId: String = "search",
    onSearchIconDoubleTap: () -> Unit = {}
) {
    PlayerInternalNavigationItemsRow(
        destinations = destinations,
        selectedDestinationId = selectedDestinationId,
        onSelectDestination = onSelectDestination,
        navBarStyle = navBarStyle,
        compactMode = compactMode,
        bottomBarPadding = bottomBarPadding,
        searchDestinationId = searchDestinationId,
        onSearchIconDoubleTap = onSearchIconDoubleTap,
        modifier = modifier
    )
}
