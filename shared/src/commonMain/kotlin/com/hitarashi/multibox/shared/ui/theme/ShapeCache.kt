package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape

/**
 * Converts a Material 3 Expressive [RoundedPolygon] into a Compose [Shape] outside composition,
 * fitting its bounds uniformly into any target size.
 */
class MaterialPolygonShape(polygon: RoundedPolygon) : Shape {
    private val basePath: Path = Path().apply {
        val cubics = polygon.cubics
        if (cubics.isNotEmpty()) {
            moveTo(cubics[0].anchor0X, cubics[0].anchor0Y)
            for (cubic in cubics) {
                cubicTo(
                    cubic.control0X,
                    cubic.control0Y,
                    cubic.control1X,
                    cubic.control1Y,
                    cubic.anchor1X,
                    cubic.anchor1Y
                )
            }
            close()
        }
    }
    private val bounds = basePath.getBounds()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val scaledPath = Path().apply { addPath(basePath) }
        val sourceWidth = bounds.width
        val sourceHeight = bounds.height
        if (sourceWidth > 0f && sourceHeight > 0f) {
            val scale = minOf(size.width / sourceWidth, size.height / sourceHeight)
            val tx = (size.width - sourceWidth * scale) / 2f
            val ty = (size.height - sourceHeight * scale) / 2f
            val matrix = Matrix().apply {
                translate(x = -bounds.left * scale + tx, y = -bounds.top * scale + ty)
                scale(x = scale, y = scale)
            }
            scaledPath.transform(matrix)
        }
        return Outline.Generic(scaledPath)
    }
}

fun RoundedPolygon.asComposeShape(): Shape = MaterialPolygonShape(this)

/**
 * Cached singleton instances of frequently used expressive shapes so list items and cards do not
 * rebuild bezier/polygon paths on every composition.
 */
object ShapeCache {
    val smooth8 = AbsoluteSmoothCornerShape(cornerRadius = 8.dp, smoothnessAsPercent = 60)
    val smooth10 = AbsoluteSmoothCornerShape(cornerRadius = 10.dp, smoothnessAsPercent = 60)
    val smooth12 = AbsoluteSmoothCornerShape(cornerRadius = 12.dp, smoothnessAsPercent = 60)
    val smooth14 = AbsoluteSmoothCornerShape(cornerRadius = 14.dp, smoothnessAsPercent = 60)
    val smooth16 = AbsoluteSmoothCornerShape(cornerRadius = 16.dp, smoothnessAsPercent = 60)
    val smooth20 = AbsoluteSmoothCornerShape(cornerRadius = 20.dp, smoothnessAsPercent = 60)
    val smooth24 = AbsoluteSmoothCornerShape(cornerRadius = 24.dp, smoothnessAsPercent = 60)
    val smooth28 = AbsoluteSmoothCornerShape(cornerRadius = 28.dp, smoothnessAsPercent = 60)
    val smooth32 = AbsoluteSmoothCornerShape(cornerRadius = 32.dp, smoothnessAsPercent = 60)
    val smoothPill = AbsoluteSmoothCornerShape(cornerRadius = 50.dp, smoothnessAsPercent = 60)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val expressiveAvatar: Shape = MaterialShapes.Cookie9Sided.asComposeShape()

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val expressiveClover: Shape = MaterialShapes.Clover8Leaf.asComposeShape()

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val expressiveHero: Shape = MaterialShapes.SoftBurst.asComposeShape()
}
