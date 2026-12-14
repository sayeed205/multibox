package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.icons.rememberSymbolPlaceholderPainter

/**
 * Multiplatform artwork surface backed by Coil 3 (`AsyncImage`) with Material 3 Expressive
 * container styling and Material Symbols fallback glyphs when artwork is missing or loading.
 */
@Composable
fun MultiboxArtwork(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    placeholderSymbol: MaterialSymbol = MaterialSymbols.MusicNote,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentScale: ContentScale = ContentScale.Crop
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (model == null || (model is String && model.isBlank())) {
            SymbolIcon(
                symbol = placeholderSymbol,
                contentDescription = contentDescription,
                tint = contentTint,
                modifier = Modifier.size(28.dp)
            )
        } else {
            val loadingPainter = rememberSymbolPlaceholderPainter(
                symbol = placeholderSymbol,
                containerColor = containerColor,
                iconTint = contentTint.copy(alpha = 0.6f),
                iconSize = 24.dp
            )
            val errorPainter = rememberSymbolPlaceholderPainter(
                symbol = placeholderSymbol,
                containerColor = containerColor,
                iconTint = contentTint,
                iconSize = 26.dp
            )
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                placeholder = loadingPainter,
                error = errorPainter,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
