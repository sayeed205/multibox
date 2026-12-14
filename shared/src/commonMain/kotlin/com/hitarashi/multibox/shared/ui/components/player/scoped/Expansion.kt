package com.hitarashi.multibox.shared.ui.components.player.scoped

internal fun Float.expansion(): Float = coerceIn(0f, 1f)
internal fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
