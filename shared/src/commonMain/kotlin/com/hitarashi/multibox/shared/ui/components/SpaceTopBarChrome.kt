@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.shared.presentation.viewmodel.AccountOverviewViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.icons.rememberSymbolPlaceholderPainter
import com.hitarashi.multibox.shared.ui.platform.rememberSetupPlatformController
import org.koin.compose.viewmodel.koinViewModel

private fun AppExperience.topBarLabelAndSymbol(): Pair<String, MaterialSymbol> = when (this) {
    AppExperience.MUSIC -> "Music" to MaterialSymbols.MusicNote
    AppExperience.MOVIES -> "Movies" to MaterialSymbols.Movie
    AppExperience.SHOWS -> "Shows" to MaterialSymbols.Tv
    AppExperience.ANIME -> "Anime" to MaterialSymbols.AutoAwesome
    AppExperience.READINGS -> "Readings" to MaterialSymbols.MenuBook
}

private val SpaceOrder = listOf(
    AppExperience.MUSIC,
    AppExperience.MOVIES,
    AppExperience.SHOWS,
    AppExperience.ANIME,
    AppExperience.READINGS
)

@Composable
fun MultiboxSpaceTopBar(
    experience: AppExperience,
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 1f,
    solidBackgroundAlpha: Float = 0f,
    accountViewModel: AccountOverviewViewModel = koinViewModel()
) {
    val accountState by accountViewModel.uiState.collectAsStateWithLifecycle()
    val platformController = rememberSetupPlatformController(onPermissionStateUpdated = {})
    var showSpaceSheet by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    SpaceTopBarRow(
        experience = experience,
        telegramUser = accountState.telegramUser,
        onSpacePillClick = { showSpaceSheet = true },
        onAccountClick = { showAccountDialog = true },
        scrimAlpha = scrimAlpha,
        solidBackgroundAlpha = solidBackgroundAlpha,
        modifier = modifier
    )

    if (showSpaceSheet) {
        SpaceSwitcherModalBottomSheet(
            activeExperience = experience,
            onSelectExperience = { target ->
                showSpaceSheet = false
                accountViewModel.switchExperience(target)
                onSwitchExperience(target)
            },
            onDismiss = { showSpaceSheet = false }
        )
    }

    if (showAccountDialog) {
        AccountOverviewDialog(
            telegramUser = accountState.telegramUser,
            botTitle = accountState.botTitle,
            botUsername = accountState.botUsername,
            botAvatarPath = accountState.botAvatarPath,
            connectedTrackerLabels = accountState.connectedTrackerLabels,
            versionName = platformController.appVersionName,
            onDismiss = { showAccountDialog = false },
            onOpenSettings = onOpenSettings
        )
    }
}

@Composable
private fun SpaceTopBarRow(
    experience: AppExperience,
    telegramUser: TelegramSessionUser?,
    onSpacePillClick: () -> Unit,
    onAccountClick: () -> Unit,
    scrimAlpha: Float,
    solidBackgroundAlpha: Float,
    modifier: Modifier = Modifier
) {
    val (label, symbol) = experience.topBarLabelAndSymbol()
    val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
    val bgColor = MaterialTheme.colorScheme.background
    val clampedScrim = scrimAlpha.coerceIn(0f, 1f)
    val clampedSolid = solidBackgroundAlpha.coerceIn(0f, 1f)

    val backgroundModifier = if (clampedSolid > 0f) {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = clampedSolid))
    } else {
        Modifier.background(
            Brush.verticalGradient(
                0.0f to bgColor.copy(alpha = 0.72f * clampedScrim),
                0.7f to bgColor.copy(alpha = 0.35f * clampedScrim),
                1.0f to Color.Transparent
            )
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(backgroundModifier)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onSpacePillClick,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.height(44.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = pillColor,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            SymbolIcon(
                symbol = symbol,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(4.dp))
            SymbolIcon(
                symbol = MaterialSymbols.KeyboardArrowDown,
                contentDescription = "Switch space",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 18.dp
            )
        }

        val avatarPath = remember(telegramUser?.avatarPath) {
            telegramUser?.avatarPath?.takeIf { it.isNotBlank() }
        }
        val avatarInitial = remember(telegramUser?.displayName) {
            telegramUser?.displayName?.trim()?.firstOrNull()?.uppercaseChar()?.toString()
        }
        val fallbackAvatarButton: @Composable () -> Unit = {
            FilledTonalIconButton(
                onClick = onAccountClick,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (telegramUser != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        pillColor
                    },
                    contentColor = if (telegramUser != null) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!avatarInitial.isNullOrBlank()) {
                        Text(
                            text = avatarInitial,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        SymbolIcon(
                            symbol = MaterialSymbols.Person,
                            contentDescription = "Account",
                            size = 20.dp
                        )
                    }
                }
            }
        }

        if (avatarPath != null) {
            Surface(
                onClick = onAccountClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(44.dp)
            ) {
                val fallbackPainter = rememberSymbolPlaceholderPainter(
                    symbol = MaterialSymbols.Person,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSize = 20.dp
                )
                AsyncImage(
                    model = avatarPath,
                    contentDescription = "Account",
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        } else {
            fallbackAvatarButton()
        }
    }
}

@Composable
private fun SpaceSwitcherModalBottomSheet(
    activeExperience: AppExperience,
    onSelectExperience: (AppExperience) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Switch Space",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
            )
            SpaceOrder.forEachIndexed { index, target ->
                val (title, symbol) = target.topBarLabelAndSymbol()
                val selected = target == activeExperience
                SegmentedListItem(
                    selected = selected,
                    onClick = { onSelectExperience(target) },
                    shapes = ListItemDefaults.segmentedShapes(index = index, count = SpaceOrder.size),
                    colors = ListItemDefaults.segmentedColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTrailingContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    leadingContent = {
                        SymbolIcon(symbol = symbol, contentDescription = null)
                    },
                    trailingContent = if (selected) {
                        {
                            SymbolIcon(symbol = MaterialSymbols.Check, contentDescription = null, size = 18.dp)
                        }
                    } else {
                        null
                    },
                    content = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
