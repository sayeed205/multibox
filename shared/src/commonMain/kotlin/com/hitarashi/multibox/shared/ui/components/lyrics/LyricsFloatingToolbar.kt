package com.hitarashi.multibox.shared.ui.components.lyrics

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.hitarashi.multibox.shared.ui.components.ToggleSegmentButton
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.presentation_batch_g_lyrics_cd_options
import multibox.shared.generated.resources.presentation_batch_g_lyrics_mode_static
import multibox.shared.generated.resources.presentation_batch_g_lyrics_mode_synced
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsFloatingToolbar(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    showSyncedLyrics: Boolean?,
    onShowSyncedLyricsChange: (Boolean) -> Unit,
    hasSyncedLyrics: Boolean,
    onMoreClick: () -> Unit,
    backgroundColor: Color,
    onBackgroundColor: Color,
    accentColor: Color,
    onAccentColor: Color,
    backProgressProvider: () -> Float = { 0f }
) {
    if (showSyncedLyrics == null) return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val backInteractionSource = remember { MutableInteractionSource() }
        val isBackPressed by backInteractionSource.collectIsPressedAsState()

        val backPressScale by animateFloatAsState(
            targetValue = if (isBackPressed) 0.82f else 1f,
            animationSpec = spring(
                stiffness = Spring.StiffnessMedium,
                dampingRatio = Spring.DampingRatioMediumBouncy
            ),
            label = "backPressScale"
        )

        IconButton(
            modifier = Modifier.graphicsLayer {
                val gestureScale = lerp(1f, 0.7f, backProgressProvider())
                val combined = backPressScale * gestureScale
                scaleX = combined
                scaleY = combined
            },
            interactionSource = backInteractionSource,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = backgroundColor,
                contentColor = onBackgroundColor
            ),
            onClick = onNavigateBack
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.ArrowBack,
                contentDescription = stringResource(Res.string.auth_cd_back),
                tint = onBackgroundColor
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToggleSegmentButton(
                modifier = Modifier.weight(1f).height(50.dp),
                active = showSyncedLyrics,
                enabled = hasSyncedLyrics,
                activeColor = accentColor,
                inactiveColor = backgroundColor,
                activeContentColor = onAccentColor,
                inactiveContentColor = onBackgroundColor,
                activeCornerRadius = 50.dp,
                onClick = { onShowSyncedLyricsChange(true) },
                text = stringResource(Res.string.presentation_batch_g_lyrics_mode_synced),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            ToggleSegmentButton(
                modifier = Modifier.weight(1f).height(50.dp),
                active = !showSyncedLyrics,
                enabled = true,
                activeColor = accentColor,
                inactiveColor = backgroundColor,
                activeContentColor = onAccentColor,
                inactiveContentColor = onBackgroundColor,
                activeCornerRadius = 50.dp,
                onClick = { onShowSyncedLyricsChange(false) },
                text = stringResource(Res.string.presentation_batch_g_lyrics_mode_static),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        IconButton(
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = backgroundColor,
                contentColor = onBackgroundColor
            ),
            onClick = onMoreClick
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.MoreVert,
                contentDescription = stringResource(Res.string.presentation_batch_g_lyrics_cd_options),
                tint = onBackgroundColor
            )
        }
    }
}
