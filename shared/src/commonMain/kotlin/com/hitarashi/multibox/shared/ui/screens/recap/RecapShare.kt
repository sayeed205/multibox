package com.hitarashi.multibox.presentation.recap

import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.hitarashi.multibox.shared.ui.platform.PlatformAppBridge
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.recap_share_chooser_title
import multibox.shared.generated.resources.recap_share_text
import org.jetbrains.compose.resources.getString

internal suspend fun shareRecapImage(
    bridge: PlatformAppBridge,
    layer: GraphicsLayer,
    year: Int
): Boolean {
    val text = getString(Res.string.recap_share_text, year)
    val chooserTitle = getString(Res.string.recap_share_chooser_title)
    return bridge.shareGraphicsLayerImage(
        layer = layer,
        fileName = "recap_$year.png",
        text = text,
        chooserTitle = chooserTitle
    )
}
