@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalTextApi::class
)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.presentation.recap.RecapEntry
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.LocalUseSystemFont
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.gflex_variable
import multibox.shared.generated.resources.recap_card_subtitle
import multibox.shared.generated.resources.recap_card_subtitle_so_far
import multibox.shared.generated.resources.recap_card_title
import multibox.shared.generated.resources.recap_card_title_so_far
import multibox.shared.generated.resources.recap_home_card_dismiss
import multibox.shared.generated.resources.recap_home_card_open
import multibox.shared.generated.resources.recap_home_card_subtitle
import multibox.shared.generated.resources.recap_home_card_title
import multibox.shared.generated.resources.recap_intro_kicker
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Composable
private fun rememberRecapFlexFont(
    weight: Int,
    width: Float
): FontFamily {
    if (LocalUseSystemFont.current) {
        return FontFamily.Default
    }
    val font = Font(
        resource = Res.font.gflex_variable,
        weight = FontWeight(weight.coerceIn(100, 1000)),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight),
            FontVariation.width(width),
            FontVariation.Setting("ROND", 100f),
            FontVariation.Setting("XTRA", 520f),
            FontVariation.Setting("YOPQ", 90f),
            FontVariation.Setting("YTLC", 505f)
        )
    )
    return remember(font) { FontFamily(font) }
}

@Composable
private fun RecapBackdropShape(
    shape: Shape,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "recap_backdrop")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "recap_backdrop_rotation"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
            .clip(shape)
            .background(color)
    )
}

/** Seasonal Home card announcing the recap of [entry]'s year until dismissed. */
@Composable
fun RecapHomeCard(
    entry: RecapEntry,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = MaterialTheme.colorScheme.primary
    val content = MaterialTheme.colorScheme.onPrimary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(AbsoluteSmoothCornerShape(28.dp, 60))
            .background(container)
            .clickable(onClick = onOpen)
    ) {
        RecapBackdropShape(
            shape = MaterialShapes.Cookie12Sided.toShape(),
            color = content.copy(alpha = 0.12f),
            size = 220.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 70.dp, y = 70.dp)
        )
        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 20.dp)
        ) {
            Text(
                text = stringResource(Res.string.recap_intro_kicker),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = rememberRecapFlexFont(weight = 660, width = 110f),
                color = content.copy(alpha = 0.82f),
                modifier = Modifier.padding(end = 40.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(Res.string.recap_home_card_title, entry.year),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = rememberRecapFlexFont(weight = 840, width = 116f),
                color = content,
                modifier = Modifier.padding(end = 40.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(Res.string.recap_home_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = content.copy(alpha = 0.86f)
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.AutoAwesome,
                    contentDescription = null,
                    size = 18.dp
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(Res.string.recap_home_card_open))
            }
        }
        IconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.iconButtonColors(contentColor = content),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.Close,
                contentDescription = stringResource(Res.string.recap_home_card_dismiss)
            )
        }
    }
}

@Composable
fun RecapStatsCard(
    entries: ImmutableList<RecapEntry>,
    onOpen: (year: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = entries.firstOrNull() ?: return
    val secondary = entries.getOrNull(1)
    val container = MaterialTheme.colorScheme.primaryContainer
    val content = MaterialTheme.colorScheme.onPrimaryContainer

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(AbsoluteSmoothCornerShape(28.dp, 60))
            .background(container)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(primary.year) }
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (secondary == null) 16.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(ShapeCache.expressiveHero)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(
                        if (primary.isSoFar) Res.string.recap_card_title_so_far else Res.string.recap_card_title,
                        primary.year
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = rememberRecapFlexFont(weight = 760, width = 114f),
                    color = content,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (primary.isSoFar) Res.string.recap_card_subtitle_so_far else Res.string.recap_card_subtitle
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.8f)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        if (secondary != null) {
            androidx.compose.material3.TextButton(
                onClick = { onOpen(secondary.year) },
                colors = ButtonDefaults.textButtonColors(contentColor = content),
                modifier = Modifier.padding(start = 74.dp, bottom = 8.dp)
            ) {
                Text(
                    text = stringResource(
                        if (secondary.isSoFar) Res.string.recap_card_title_so_far else Res.string.recap_card_title,
                        secondary.year
                    )
                )
                Spacer(Modifier.size(6.dp))
                SymbolIcon(
                    symbol = MaterialSymbols.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
