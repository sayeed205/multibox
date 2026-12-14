package com.hitarashi.multibox.shared.ui.shapes

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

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
