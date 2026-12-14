package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_g_selection_all
import multibox.shared.generated.resources.presentation_batch_g_selection_cd_more
import multibox.shared.generated.resources.presentation_batch_g_selection_deselect
import org.jetbrains.compose.resources.stringResource

private val ButtonHeight = 44.dp
private val SegmentedOuterCornerRadius = 26.dp
private val SegmentedInnerCornerRadius = 8.dp
private val SegmentGap = 3.dp

@Composable
fun SelectionActionRow(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onDeselect: () -> Unit,
    onOptionsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val leftSegmentShape = AbsoluteSmoothCornerShape(
        cornerRadiusTL = SegmentedOuterCornerRadius,
        cornerRadiusBL = SegmentedOuterCornerRadius,
        cornerRadiusTR = SegmentedInnerCornerRadius,
        cornerRadiusBR = SegmentedInnerCornerRadius,
        smoothnessAsPercentTL = 60,
        smoothnessAsPercentBL = 60,
        smoothnessAsPercentTR = 60,
        smoothnessAsPercentBR = 60
    )
    val rightSegmentShape = AbsoluteSmoothCornerShape(
        cornerRadiusTL = SegmentedInnerCornerRadius,
        cornerRadiusBL = SegmentedInnerCornerRadius,
        cornerRadiusTR = SegmentedOuterCornerRadius,
        cornerRadiusBR = SegmentedOuterCornerRadius,
        smoothnessAsPercentTL = 60,
        smoothnessAsPercentBL = 60,
        smoothnessAsPercentTR = 60,
        smoothnessAsPercentBR = 60
    )
    val optionsShape = AbsoluteSmoothCornerShape(
        cornerRadius = SegmentedOuterCornerRadius,
        smoothnessAsPercent = 60
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SegmentGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onSelectAll,
                shape = leftSegmentShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(ButtonHeight)
            ) {
                SymbolIcon(symbol = MaterialSymbols.SelectAll, contentDescription = null, size = 18.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.presentation_batch_g_selection_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    fontFamily = RoundedSans
                )
            }

            FilledTonalButton(
                onClick = onDeselect,
                shape = rightSegmentShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(ButtonHeight)
            ) {
                SymbolIcon(symbol = MaterialSymbols.Deselect, contentDescription = null, size = 18.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.presentation_batch_g_selection_deselect),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    fontFamily = RoundedSans
                )
            }
        }

        FilledTonalButton(
            onClick = onOptionsClick,
            shape = optionsShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.height(ButtonHeight).width(36.dp)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.MoreVert,
                contentDescription = stringResource(Res.string.presentation_batch_g_selection_cd_more),
                size = 20.dp
            )
        }
    }
}

@Composable
fun SelectionCountPill(
    selectedCount: Int,
    modifier: Modifier = Modifier
) {
    val pillShape = AbsoluteSmoothCornerShape(
        cornerRadius = 20.dp,
        smoothnessAsPercent = 60
    )

    AnimatedVisibility(
        visible = selectedCount > 0,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        ) + fadeIn() + scaleIn(initialScale = 0.8f),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut() + scaleOut(targetScale = 0.8f),
        modifier = modifier
    ) {
        Surface(
            shape = pillShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp,
            tonalElevation = 2.dp,
            modifier = Modifier.padding(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    size = 18.dp,
                    filled = true
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = selectedCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = RoundedSans,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
