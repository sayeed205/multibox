@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Push-down Material 3 Expressive pull-to-refresh container.
 *
 * Instead of floating a circular badge over content, pulling down translates the entire wrapped
 * screen/pane downward to open a dedicated header band above all content and reveals a bare,
 * shape-morphing M3E [LoadingIndicator], then springs cleanly back when refresh completes.
 */
@Composable
fun ExpressivePullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    respectStatusBarInset: Boolean = false,
    revealHeight: Dp = 76.dp,
    threshold: Dp = 80.dp,
    minRefreshDurationMs: Long = 450L,
    backdropColor: Color = MaterialTheme.colorScheme.background,
    backdropBrush: Brush? = null,
    indicatorColor: Color = MaterialTheme.colorScheme.primary,
    state: PullToRefreshState = rememberPullToRefreshState(),
    pinnedBackdrop: (@Composable BoxScope.(pullOffsetPx: Float, pullFraction: Float) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isMinDwellActive by remember { mutableStateOf(false) }
    var refreshStartedAtMs by remember { mutableLongStateOf(0L) }
    val latestIsRefreshing by rememberUpdatedState(isRefreshing)

    val effectiveRefreshing = isRefreshing || isMinDwellActive

    val handleRefresh: () -> Unit = remember(onRefresh, minRefreshDurationMs) {
        {
            if (!effectiveRefreshing) {
                refreshStartedAtMs = System.currentTimeMillis()
                isMinDwellActive = true
                onRefresh()
                if (minRefreshDurationMs > 0L) {
                    scope.launch {
                        delay(minRefreshDurationMs)
                        isMinDwellActive = false
                    }
                } else {
                    isMinDwellActive = false
                }
            }
        }
    }

    // If caller switches isRefreshing back off only after min dwell ends, clean dwell cleanly.
    LaunchedEffect(latestIsRefreshing) {
        if (latestIsRefreshing && refreshStartedAtMs == 0L) {
            refreshStartedAtMs = System.currentTimeMillis()
        } else if (!latestIsRefreshing && !isMinDwellActive) {
            refreshStartedAtMs = 0L
        }
    }

    // Trigger subtle tactile feedback once when crossing the pull release threshold.
    LaunchedEffect(state) {
        var wasOver = false
        snapshotFlow { state.distanceFraction >= 1f }
            .distinctUntilChanged()
            .collect { isOver ->
                if (isOver && !wasOver && !effectiveRefreshing) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                wasOver = isOver
            }
    }

    val statusBarTopDp = if (respectStatusBarInset) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    } else {
        0.dp
    }
    val targetRevealPx = with(density) { (revealHeight + statusBarTopDp).toPx() }
    val pullFraction = state.distanceFraction.coerceAtLeast(0f)
    val easedFraction = if (pullFraction <= 1f) {
        pullFraction
    } else {
        1f + ((pullFraction - 1f) * 0.35f).coerceAtMost(0.45f)
    }
    val offsetPx = (targetRevealPx * easedFraction).coerceAtLeast(0f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .pullToRefresh(
                isRefreshing = effectiveRefreshing,
                state = state,
                enabled = enabled,
                threshold = threshold,
                onRefresh = handleRefresh
            )
    ) {
        // 0. Optional pinned hero backdrop anchored at the top edge behind pushed foreground UI.
        pinnedBackdrop?.invoke(this, offsetPx, pullFraction)

        // 1. Pushed-down screen content (translates cleanly downward; zero overlap).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = offsetPx },
            content = content
        )

        // 2. Top reveal slot opening above all pushed UI as the screen pulls down.
        if (offsetPx > 1f) {
            val revealAlpha = (pullFraction / 0.35f).coerceIn(0f, 1f)
            val revealScale = 0.45f + 0.55f * pullFraction.coerceIn(0f, 1f)
            val offsetDp = with(density) { offsetPx.toDp() }
            if (backdropBrush != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(offsetDp + 28.dp)
                        .graphicsLayer { alpha = revealAlpha }
                        .background(backdropBrush)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(offsetDp)
                    .then(if (backdropBrush == null) Modifier.background(backdropColor) else Modifier)
                    .clipToBounds()
                    .then(if (respectStatusBarInset) Modifier.statusBarsPadding() else Modifier),
                contentAlignment = Alignment.Center
            ) {
                val indicatorModifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        alpha = revealAlpha
                        scaleX = revealScale
                        scaleY = revealScale
                    }
                if (effectiveRefreshing) {
                    LoadingIndicator(
                        modifier = indicatorModifier,
                        color = indicatorColor
                    )
                } else {
                    LoadingIndicator(
                        progress = { pullFraction.coerceIn(0f, 1f) },
                        modifier = indicatorModifier,
                        color = indicatorColor
                    )
                }
            }
        }
    }
}
