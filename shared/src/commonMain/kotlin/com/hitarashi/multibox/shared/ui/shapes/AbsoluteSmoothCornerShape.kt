package com.hitarashi.multibox.shared.ui.shapes

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure Compose Multiplatform implementation of Figma-style smooth continuous corners (squircle)
 * matching `racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape`.
 */
class AbsoluteSmoothCornerShape(
    private val cornerRadiusTL: Dp = 0.dp,
    private val smoothnessAsPercentTL: Int = 60,
    private val cornerRadiusTR: Dp = 0.dp,
    private val smoothnessAsPercentTR: Int = 60,
    private val cornerRadiusBL: Dp = 0.dp,
    private val smoothnessAsPercentBL: Int = 60,
    private val cornerRadiusBR: Dp = 0.dp,
    private val smoothnessAsPercentBR: Int = 60,
) : Shape {

    constructor(
        cornerRadius: Dp,
        smoothnessAsPercent: Int = 60
    ) : this(
        cornerRadiusTL = cornerRadius,
        smoothnessAsPercentTL = smoothnessAsPercent,
        cornerRadiusTR = cornerRadius,
        smoothnessAsPercentTR = smoothnessAsPercent,
        cornerRadiusBL = cornerRadius,
        smoothnessAsPercentBL = smoothnessAsPercent,
        cornerRadiusBR = cornerRadius,
        smoothnessAsPercentBR = smoothnessAsPercent
    )

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect.Zero)
        }
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val tl = with(density) { (if (isRtl) cornerRadiusTR else cornerRadiusTL).toPx() }.coerceAtLeast(0f)
        val tr = with(density) { (if (isRtl) cornerRadiusTL else cornerRadiusTR).toPx() }.coerceAtLeast(0f)
        val br = with(density) { (if (isRtl) cornerRadiusBL else cornerRadiusBR).toPx() }.coerceAtLeast(0f)
        val bl = with(density) { (if (isRtl) cornerRadiusBR else cornerRadiusBL).toPx() }.coerceAtLeast(0f)

        val sTL = (if (isRtl) smoothnessAsPercentTR else smoothnessAsPercentTL).coerceAtLeast(0)
        val sTR = (if (isRtl) smoothnessAsPercentTL else smoothnessAsPercentTR).coerceAtLeast(0)
        val sBR = (if (isRtl) smoothnessAsPercentBL else smoothnessAsPercentBR).coerceAtLeast(0)
        val sBL = (if (isRtl) smoothnessAsPercentBR else smoothnessAsPercentBL).coerceAtLeast(0)

        if (tl + tr + br + bl == 0f) {
            return Outline.Rectangle(size.toRect())
        }
        if (sTL + sTR + sBR + sBL == 0) {
            return Outline.Rounded(
                RoundRect(
                    rect = size.toRect(),
                    topLeft = CornerRadius(tl),
                    topRight = CornerRadius(tr),
                    bottomRight = CornerRadius(br),
                    bottomLeft = CornerRadius(bl)
                )
            )
        }

        val maxStartDist = min(size.height, size.width) / 2f
        val cornerMap = HashMap<String, SmoothCorner>(4)
        fun corner(r: Float, s: Int): SmoothCorner =
            cornerMap.getOrPut("$r-$s") { SmoothCorner(r, s, maxStartDist) }

        val topLeft = corner(tl, sTL)
        val topRight = corner(tr, sTR)
        val bottomRight = corner(br, sBR)
        val bottomLeft = corner(bl, sBL)

        val w = size.width
        val h = size.height

        val path = Path().apply {
            // Top-left corner
            moveTo(topLeft.anchorPoint1.dClosest, topLeft.anchorPoint1.dFurthest)
            cubicTo(
                topLeft.controlPoint1.dClosest, topLeft.controlPoint1.dFurthest,
                topLeft.controlPoint2.dClosest, topLeft.controlPoint2.dFurthest,
                topLeft.anchorPoint2.dClosest, topLeft.anchorPoint2.dFurthest
            )
            arcToRad(
                rect = Rect(0f, 0f, topLeft.arcSection.radius * 2f, topLeft.arcSection.radius * 2f),
                startAngleRadians = degToRad(180.0) + topLeft.arcSection.arcStartAngle,
                sweepAngleRadians = topLeft.arcSection.arcSweepAngle,
                forceMoveTo = false
            )
            cubicTo(
                topLeft.controlPoint2.dFurthest, topLeft.controlPoint2.dClosest,
                topLeft.controlPoint1.dFurthest, topLeft.controlPoint1.dClosest,
                topLeft.anchorPoint1.dFurthest, topLeft.anchorPoint1.dClosest
            )

            // Top-right corner
            lineTo(w - topRight.anchorPoint1.dFurthest, topRight.anchorPoint1.dClosest)
            cubicTo(
                w - topRight.controlPoint1.dFurthest, topRight.controlPoint1.dClosest,
                w - topRight.controlPoint2.dFurthest, topRight.controlPoint2.dClosest,
                w - topRight.anchorPoint2.dFurthest, topRight.anchorPoint2.dClosest
            )
            arcToRad(
                rect = Rect(w - topRight.arcSection.radius * 2f, 0f, w, topRight.arcSection.radius * 2f),
                startAngleRadians = degToRad(270.0) + topRight.arcSection.arcStartAngle,
                sweepAngleRadians = topRight.arcSection.arcSweepAngle,
                forceMoveTo = false
            )
            cubicTo(
                w - topRight.controlPoint2.dClosest, topRight.controlPoint2.dFurthest,
                w - topRight.controlPoint1.dClosest, topRight.controlPoint1.dFurthest,
                w - topRight.anchorPoint1.dClosest, topRight.anchorPoint1.dFurthest
            )

            // Bottom-right corner
            lineTo(w - bottomRight.anchorPoint1.dClosest, h - bottomRight.anchorPoint1.dFurthest)
            cubicTo(
                w - bottomRight.controlPoint1.dClosest, h - bottomRight.controlPoint1.dFurthest,
                w - bottomRight.controlPoint2.dClosest, h - bottomRight.controlPoint2.dFurthest,
                w - bottomRight.anchorPoint2.dClosest, h - bottomRight.anchorPoint2.dFurthest
            )
            arcToRad(
                rect = Rect(
                    w - bottomRight.arcSection.radius * 2f,
                    h - bottomRight.arcSection.radius * 2f,
                    w,
                    h
                ),
                startAngleRadians = bottomRight.arcSection.arcStartAngle,
                sweepAngleRadians = bottomRight.arcSection.arcSweepAngle,
                forceMoveTo = false
            )
            cubicTo(
                w - bottomRight.controlPoint2.dFurthest, h - bottomRight.controlPoint2.dClosest,
                w - bottomRight.controlPoint1.dFurthest, h - bottomRight.controlPoint1.dClosest,
                w - bottomRight.anchorPoint1.dFurthest, h - bottomRight.anchorPoint1.dClosest
            )

            // Bottom-left corner
            lineTo(bottomLeft.anchorPoint1.dFurthest, h - bottomLeft.anchorPoint1.dClosest)
            cubicTo(
                bottomLeft.controlPoint1.dFurthest, h - bottomLeft.controlPoint1.dClosest,
                bottomLeft.controlPoint2.dFurthest, h - bottomLeft.controlPoint2.dClosest,
                bottomLeft.anchorPoint2.dFurthest, h - bottomLeft.anchorPoint2.dClosest
            )
            arcToRad(
                rect = Rect(0f, h - bottomLeft.arcSection.radius * 2f, bottomLeft.arcSection.radius * 2f, h),
                startAngleRadians = degToRad(90.0) + bottomLeft.arcSection.arcStartAngle,
                sweepAngleRadians = bottomLeft.arcSection.arcSweepAngle,
                forceMoveTo = false
            )
            cubicTo(
                bottomLeft.controlPoint2.dClosest, h - bottomLeft.controlPoint2.dFurthest,
                bottomLeft.controlPoint1.dClosest, h - bottomLeft.controlPoint1.dFurthest,
                bottomLeft.anchorPoint1.dClosest, h - bottomLeft.anchorPoint1.dFurthest
            )

            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AbsoluteSmoothCornerShape) return false
        return cornerRadiusTL == other.cornerRadiusTL &&
            smoothnessAsPercentTL == other.smoothnessAsPercentTL &&
            cornerRadiusTR == other.cornerRadiusTR &&
            smoothnessAsPercentTR == other.smoothnessAsPercentTR &&
            cornerRadiusBL == other.cornerRadiusBL &&
            smoothnessAsPercentBL == other.smoothnessAsPercentBL &&
            cornerRadiusBR == other.cornerRadiusBR &&
            smoothnessAsPercentBR == other.smoothnessAsPercentBR
    }

    override fun hashCode(): Int {
        var result = cornerRadiusTL.hashCode()
        result = 31 * result + smoothnessAsPercentTL
        result = 31 * result + cornerRadiusTR.hashCode()
        result = 31 * result + smoothnessAsPercentTR
        result = 31 * result + cornerRadiusBL.hashCode()
        result = 31 * result + smoothnessAsPercentBL
        result = 31 * result + cornerRadiusBR.hashCode()
        result = 31 * result + smoothnessAsPercentBR
        return result
    }
}

private data class PointRelativeToVertex(
    val dClosest: Float,
    val dFurthest: Float
)

private data class SmoothCornerArc(
    val radius: Float,
    val arcStartAngle: Float,
    val arcSweepAngle: Float
)

private class SmoothCorner(
    cornerRadius: Float,
    smoothnessAsPercent: Int,
    maximumCurveStartDistanceFromVertex: Float
) {
    private val radius = min(cornerRadius, maximumCurveStartDistanceFromVertex)
    private val smoothness = smoothnessAsPercent / 100f
    private val curveStartDistance = min(maximumCurveStartDistanceFromVertex, (1f + smoothness) * radius)
    private val halfMax = maximumCurveStartDistanceFromVertex / 2f
    private val shouldCurveInterpolate = radius <= halfMax
    private val interpolationMultiplier = if (halfMax > 0f) (radius - halfMax) / halfMax else 1f

    private val angleAlpha: Float = if (shouldCurveInterpolate) {
        degToRad(45.0 * smoothness)
    } else {
        degToRad(45.0 * smoothness * (1f - interpolationMultiplier))
    }

    private val angleBeta: Float = if (shouldCurveInterpolate) {
        degToRad(90.0 * (1f - smoothness))
    } else {
        degToRad(90.0 * (1f - smoothness * (1f - interpolationMultiplier)))
    }

    private val angleTheta: Float = (degToRad(90.0) - angleBeta) / 2f
    private val distanceE = radius * tan(angleTheta / 2f)
    private val distanceC = distanceE * cos(angleAlpha)
    private val distanceD = distanceD(distanceC, angleAlpha)
    private val distanceK = sin(angleBeta / 2f) * radius
    private val distanceL = distanceK * sqrt(2.0).toFloat()
    private val distanceB = (curveStartDistance - distanceL - (1f + tan(angleAlpha)) * distanceC) / 3f
    private val distanceA = 2f * distanceB

    val anchorPoint1 = PointRelativeToVertex(0f, min(curveStartDistance, maximumCurveStartDistanceFromVertex))
    val controlPoint1 = PointRelativeToVertex(0f, anchorPoint1.dFurthest - distanceA)
    val controlPoint2 = PointRelativeToVertex(0f, controlPoint1.dFurthest - distanceB)
    val anchorPoint2 = PointRelativeToVertex(distanceD, controlPoint2.dFurthest - distanceC)
    val arcSection = SmoothCornerArc(radius = radius, arcStartAngle = angleTheta, arcSweepAngle = angleBeta)
}

private fun distanceD(distanceC: Float, angleAlpha: Float): Float = distanceC * tan(angleAlpha)

private fun degToRad(deg: Double): Float = (deg * (PI / 180.0)).toFloat()
