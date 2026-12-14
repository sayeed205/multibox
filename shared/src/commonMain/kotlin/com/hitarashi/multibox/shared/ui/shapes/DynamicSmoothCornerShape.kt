package com.hitarashi.multibox.shared.ui.shapes

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import kotlin.math.abs

fun DynamicSmoothCornerShape(
    useSmoothCorners: Boolean,
    topRadius: Dp,
    bottomRadius: Dp = topRadius,
    smoothnessPercent: Int = 60
): Shape = if (useSmoothCorners) {
    AbsoluteSmoothCornerShape(
        cornerRadiusTL = topRadius,
        smoothnessAsPercentTL = smoothnessPercent,
        cornerRadiusTR = topRadius,
        smoothnessAsPercentTR = smoothnessPercent,
        cornerRadiusBL = bottomRadius,
        smoothnessAsPercentBL = smoothnessPercent,
        cornerRadiusBR = bottomRadius,
        smoothnessAsPercentBR = smoothnessPercent
    )
} else {
    RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius
    )
}

/**
 * Caches a [Shape] instance across animation frames when (topPx, bottomPx, smooth) move less
 * than 0.5px so graphicsLayer clips don't reallocate outlines every frame.
 */
class NavBarShapeCache {
    private var lastTopPx: Float = Float.NaN
    private var lastBottomPx: Float = Float.NaN
    private var lastSmooth: Boolean = true
    private var cached: Shape = RectangleShape

    fun get(
        density: Density,
        topPx: Float,
        bottomPx: Float,
        smooth: Boolean
    ): Shape {
        if (smooth == lastSmooth &&
            !lastTopPx.isNaN() &&
            abs(topPx - lastTopPx) < 0.5f &&
            abs(bottomPx - lastBottomPx) < 0.5f
        ) {
            return cached
        }
        lastTopPx = topPx
        lastBottomPx = bottomPx
        lastSmooth = smooth
        cached = with(density) {
            DynamicSmoothCornerShape(
                useSmoothCorners = smooth,
                topRadius = topPx.toDp(),
                bottomRadius = bottomPx.toDp()
            )
        }
        return cached
    }
}
