package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.icons.rememberSymbolPlaceholderPainter

val SmartImageCompactListTargetSize = Size(96, 96)
val SmartImageListTargetSize = Size(128, 128)
private val DefaultSmartImageSize = Size(300, 300)

@Composable
fun SmartImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderSymbol: MaterialSymbol = MaterialSymbols.MusicNote,
    shape: Shape = RectangleShape,
    contentScale: ContentScale = ContentScale.Crop,
    crossfadeDurationMillis: Int = 300,
    useDiskCache: Boolean = true,
    useMemoryCache: Boolean = true,
    targetSize: Size = DefaultSmartImageSize,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f,
    placeholderModel: Any? = null,
    placeHolderBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onState: ((AsyncImagePainter.State) -> Unit)? = null
) {
    val platformContext = LocalPlatformContext.current
    val clippedModifier = modifier.clip(shape)

    if (model == null || (model is String && model.isBlank())) {
        SmartImagePlaceholder(
            modifier = clippedModifier,
            symbol = placeholderSymbol,
            contentDescription = contentDescription,
            containerColor = placeHolderBackgroundColor,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            alpha = alpha
        )
        return
    }

    when (model) {
        is ImageVector -> {
            Image(
                imageVector = model,
                contentDescription = contentDescription,
                modifier = clippedModifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            return
        }
        is Painter -> {
            Image(
                painter = model,
                contentDescription = contentDescription,
                modifier = clippedModifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            return
        }
        is ImageBitmap -> {
            Image(
                bitmap = model,
                contentDescription = contentDescription,
                modifier = clippedModifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            return
        }
    }

    val safeWidth = if (targetSize.width is coil3.size.Dimension.Pixels) targetSize.width else DefaultSmartImageSize.width
    val safeHeight = if (targetSize.height is coil3.size.Dimension.Pixels) targetSize.height else DefaultSmartImageSize.height
    val resolvedTarget = remember(safeWidth, safeHeight) { Size(safeWidth, safeHeight) }

    val request = remember(
        platformContext,
        model,
        crossfadeDurationMillis,
        useDiskCache,
        useMemoryCache,
        resolvedTarget
    ) {
        if (model is ImageRequest) {
            model
        } else {
            ImageRequest.Builder(platformContext)
                .data(model)
                .crossfade(crossfadeDurationMillis)
                .diskCachePolicy(if (useDiskCache) CachePolicy.ENABLED else CachePolicy.DISABLED)
                .memoryCachePolicy(if (useMemoryCache) CachePolicy.ENABLED else CachePolicy.DISABLED)
                .size(resolvedTarget)
                .build()
        }
    }

    val placeholderPainter = rememberSymbolPlaceholderPainter(
        symbol = placeholderSymbol,
        containerColor = placeHolderBackgroundColor,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        iconSize = 24.dp
    )

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        placeholder = placeholderPainter,
        error = placeholderPainter,
        onLoading = onState,
        onSuccess = onState,
        onError = onState,
        modifier = clippedModifier,
        contentScale = contentScale,
        colorFilter = colorFilter,
        alpha = alpha
    )
}

@Composable
private fun SmartImagePlaceholder(
    modifier: Modifier,
    symbol: MaterialSymbol,
    contentDescription: String?,
    containerColor: Color,
    iconColor: Color,
    alpha: Float,
) {
    Box(
        modifier = modifier
            .alpha(alpha)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        SymbolIcon(
            symbol = symbol,
            contentDescription = contentDescription,
            tint = iconColor,
            size = 28.dp
        )
    }
}
