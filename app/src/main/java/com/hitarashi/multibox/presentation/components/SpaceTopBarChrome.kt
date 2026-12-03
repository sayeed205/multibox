@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.presentation.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.presentation.viewmodel.AccountOverviewViewModel
import java.io.File

private fun AppExperience.topBarLabelAndIcon(): Pair<String, ImageVector> = when (this) {
    AppExperience.MUSIC -> "Music" to Icons.Rounded.MusicNote
    AppExperience.MOVIES -> "Movies" to Icons.Rounded.Movie
    AppExperience.SHOWS -> "Series" to Icons.Rounded.Tv
    AppExperience.ANIME -> "Anime" to Icons.Rounded.AutoAwesome
    AppExperience.READINGS -> "Readings" to Icons.AutoMirrored.Rounded.MenuBook
}

private val SpaceOrder = listOf(
    AppExperience.MUSIC,
    AppExperience.MOVIES,
    AppExperience.SHOWS,
    AppExperience.ANIME,
    AppExperience.READINGS
)

/**
 * Shared top chrome across all Multibox experiences (Music, Movies, Series, Anime, Readings):
 * an M3E space-switcher pill on the left and the Telegram account avatar button on the right,
 * backing both the M3E space switcher bottom sheet and [AccountOverviewDialog].
 */
@Composable
fun MultiboxSpaceTopBar(
    experience: AppExperience,
    onSwitchExperience: (AppExperience) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 1f,
    solidBackgroundAlpha: Float = 0f,
    accountViewModel: AccountOverviewViewModel = hiltViewModel()
) {
    val accountState by accountViewModel.uiState.collectAsStateWithLifecycle()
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
    val (label, icon) = experience.topBarLabelAndIcon()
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
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Switch space",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        val avatarFile = remember(telegramUser?.avatarPath) {
            telegramUser?.avatarPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
        }
        val avatarInitial = telegramUser?.displayName?.trim()?.firstOrNull()?.uppercaseChar()?.toString()

        if (avatarFile != null) {
            Surface(
                onClick = onAccountClick,
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = pillColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
            ) {
                AsyncImage(
                    model = avatarFile,
                    contentDescription = telegramUser?.displayName ?: "Account",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        } else {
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
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Account",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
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
                val (title, icon) = target.topBarLabelAndIcon()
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
                        Icon(
                            imageVector = icon,
                            contentDescription = null
                        )
                    },
                    trailingContent = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected"
                            )
                        }
                    } else null,
                    content = {
                        Text(
                            text = title,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }
    }
}
