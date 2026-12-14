package com.hitarashi.multibox.shared.ui.components.player.scoped

internal fun sheetHorizontalPaddingPx(paddingPx: Float): Int = paddingPx.toInt().coerceAtLeast(0)

internal fun measuresPlayerContentAtFullWidth(expansionFraction: Float): Boolean =
    expansionFraction > 0f

internal fun playerContentWidthPx(
    cardInnerWidthPx: Int,
    startPaddingPx: Int,
    endPaddingPx: Int,
    expansionFraction: Float
): Int = if (measuresPlayerContentAtFullWidth(expansionFraction)) {
    cardInnerWidthPx + startPaddingPx.coerceAtLeast(0) + endPaddingPx.coerceAtLeast(0)
} else {
    cardInnerWidthPx
}

internal fun playerContentOffsetXPx(startPaddingPx: Int, expansionFraction: Float): Int =
    if (measuresPlayerContentAtFullWidth(expansionFraction)) -startPaddingPx.coerceAtLeast(0) else 0

internal fun miniPlayerLayerWidthPx(
    playerContentWidthPx: Int,
    startPaddingPx: Int,
    endPaddingPx: Int,
    expansionFraction: Float
): Int = if (measuresPlayerContentAtFullWidth(expansionFraction)) {
    (playerContentWidthPx - startPaddingPx.coerceAtLeast(0) - endPaddingPx.coerceAtLeast(0))
        .coerceAtLeast(0)
} else {
    playerContentWidthPx
}

internal fun miniPlayerLayerOffsetXPx(startPaddingPx: Int, expansionFraction: Float): Int =
    if (measuresPlayerContentAtFullWidth(expansionFraction)) startPaddingPx.coerceAtLeast(0) else 0
