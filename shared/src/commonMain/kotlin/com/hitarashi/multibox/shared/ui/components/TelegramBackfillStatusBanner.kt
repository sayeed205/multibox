package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.telegram.TelegramBackfillPhase
import com.hitarashi.multibox.data.telegram.TelegramBackfillProgress
import com.hitarashi.multibox.data.telegram.TelegramBackfillScope
import com.hitarashi.multibox.shared.presentation.viewmodel.TelegramBackfillViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TelegramBackfillStatusBanner(
    modifier: Modifier = Modifier,
    scope: TelegramBackfillScope = TelegramBackfillScope.ALL,
    viewModel: TelegramBackfillViewModel = koinViewModel()
) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    TelegramBackfillStatusBannerContent(
        progress = progress,
        onTogglePauseResume = viewModel::togglePauseResume,
        scope = scope,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TelegramBackfillStatusBannerContent(
    progress: TelegramBackfillProgress,
    onTogglePauseResume: () -> Unit,
    modifier: Modifier = Modifier,
    scope: TelegramBackfillScope = TelegramBackfillScope.ALL
) {
    AnimatedVisibility(
        visible = progress.isBannerVisibleFor(scope),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        var expanded by rememberSaveable { mutableStateOf(false) }

        Card(
            shape = AbsoluteSmoothCornerShape(20.dp, 60),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
            ),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        size = 20.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = progress.statusHeadline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = progress.statusSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(onClick = onTogglePauseResume) {
                        val pausedOrError = progress.isPaused || progress.phase == TelegramBackfillPhase.ERROR
                        SymbolIcon(
                            symbol = if (pausedOrError) MaterialSymbols.PlayArrow else MaterialSymbols.Pause,
                            contentDescription = null,
                            size = 16.dp,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Text(
                            text = if (pausedOrError) "Resume" else "Pause",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    SymbolIcon(
                        symbol = if (expanded) MaterialSymbols.ExpandLess else MaterialSymbols.ExpandMore,
                        contentDescription = if (expanded) "Collapse details" else "Expand details",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        size = 20.dp
                    )
                }

                when {
                    progress.phase == TelegramBackfillPhase.ENRICHING && progress.pendingHydrationTotal > 0 -> {
                        val frac = (progress.hydratedCount.toFloat() / progress.pendingHydrationTotal.toFloat())
                            .coerceIn(0f, 1f)
                        LinearWavyProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    progress.phase == TelegramBackfillPhase.SCANNING && progress.totalChannels > 0 -> {
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                AnimatedVisibility(visible = expanded && progress.channelDetails.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        progress.channelDetails.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${item.title} (${item.purposeLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${item.scannedMessages} msgs",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                                    )
                                    if (item.completed) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.CheckCircle,
                                            contentDescription = "Complete",
                                            tint = MaterialTheme.colorScheme.primary,
                                            size = 14.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
