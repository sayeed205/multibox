package com.hitarashi.multibox.shared.ui.components

import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode

class BlurEffectCache {
    private var lastRadiusPx: Float = Float.NaN
    private var cached: RenderEffect? = null

    fun get(radiusPx: Float): RenderEffect? {
        if (radiusPx <= 0f) {
            lastRadiusPx = 0f
            cached = null
            return null
        }
        if (radiusPx != lastRadiusPx) {
            lastRadiusPx = radiusPx
            cached = BlurEffect(
                radiusX = radiusPx,
                radiusY = radiusPx,
                edgeTreatment = TileMode.Clamp
            )
        }
        return cached
    }
}
