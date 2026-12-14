@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.icons.rememberSymbolPlaceholderPainter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountOverviewDialog(
    telegramUser: TelegramSessionUser?,
    botTitle: String?,
    botUsername: String?,
    botAvatarPath: String?,
    connectedTrackerLabels: List<String>,
    versionName: String,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val avatarPath = remember(telegramUser?.avatarPath) {
        telegramUser?.avatarPath?.takeIf { it.isNotBlank() }
    }
    val resolvedBotAvatarPath = remember(botAvatarPath) {
        botAvatarPath?.takeIf { it.isNotBlank() }
    }
    val hasBotInfo = !botTitle.isNullOrBlank() || !botUsername.isNullOrBlank()
    val hasSecondarySegment = hasBotInfo || connectedTrackerLabels.isNotEmpty()

    val formattedPhone = remember(telegramUser?.phoneNumber) {
        telegramUser?.phoneNumber
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { raw -> if (raw.startsWith("+")) raw else "+$raw" }
    }
    val handleLabel = telegramUser?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }

    val segmentCount = if (hasSecondarySegment) 2 else 1
    val heroShape = ListItemDefaults.segmentedShapes(index = 0, count = segmentCount).shape
    val secondaryShape = ListItemDefaults.segmentedShapes(index = 1, count = 2).shape
    val settingsButtonHeight = ButtonDefaults.MediumContainerHeight

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(28.dp),
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        IconButton(
                            onClick = onDismiss,
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Close,
                                contentDescription = "Close",
                                tint = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = heroShape,
                            color = colorScheme.surfaceContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                val heroAvatarShape = MaterialShapes.Cookie9Sided.toShape()
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(heroAvatarShape)
                                        .background(
                                            if (telegramUser != null) colorScheme.primaryContainer
                                            else colorScheme.surfaceContainerHighest
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = colorScheme.onSurface.copy(alpha = 0.12f),
                                            shape = heroAvatarShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarPath != null) {
                                        val fallbackPainter = rememberSymbolPlaceholderPainter(
                                            symbol = MaterialSymbols.Person,
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            iconTint = colorScheme.onSurfaceVariant,
                                            iconSize = 30.dp
                                        )
                                        AsyncImage(
                                            model = avatarPath,
                                            contentDescription = telegramUser?.displayName ?: "Profile picture",
                                            placeholder = fallbackPainter,
                                            error = fallbackPainter,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(heroAvatarShape)
                                        )
                                    } else {
                                        val initial = telegramUser?.displayName?.trim()?.firstOrNull()?.uppercaseChar()?.toString()
                                        if (!initial.isNullOrBlank()) {
                                            Text(
                                                text = initial,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = colorScheme.onPrimaryContainer
                                            )
                                        } else {
                                            SymbolIcon(
                                                symbol = MaterialSymbols.Person,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant,
                                                size = 30.dp
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = telegramUser?.displayName ?: "Not signed in",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val secondaryLine = listOfNotNull(handleLabel, formattedPhone)
                                        .joinToString(" · ")
                                        .ifBlank {
                                            if (telegramUser != null) {
                                                "ID ${telegramUser.id}"
                                            } else {
                                                "Sign in via Accounts in Settings"
                                            }
                                        }
                                    Text(
                                        text = secondaryLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (telegramUser != null && (handleLabel != null || formattedPhone != null)) {
                                        Text(
                                            text = "ID ${telegramUser.id}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }
                        }

                        if (hasSecondarySegment) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = secondaryShape,
                                color = colorScheme.surfaceContainer
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (hasBotInfo) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (resolvedBotAvatarPath != null) Color.Transparent
                                                        else colorScheme.primary.copy(alpha = 0.12f)
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = colorScheme.onSurface.copy(alpha = 0.10f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (resolvedBotAvatarPath != null) {
                                                    val botFallbackPainter = rememberSymbolPlaceholderPainter(
                                                        symbol = MaterialSymbols.SmartToy,
                                                        containerColor = colorScheme.primary.copy(alpha = 0.12f),
                                                        iconTint = colorScheme.primary,
                                                        iconSize = 18.dp
                                                    )
                                                    AsyncImage(
                                                        model = resolvedBotAvatarPath,
                                                        contentDescription = botTitle ?: botUsername ?: "Bot avatar",
                                                        placeholder = botFallbackPainter,
                                                        error = botFallbackPainter,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    SymbolIcon(
                                                        symbol = MaterialSymbols.SmartToy,
                                                        contentDescription = null,
                                                        tint = colorScheme.primary,
                                                        size = 18.dp
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = botTitle?.takeIf { it.isNotBlank() } ?: "Connected bot",
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                botUsername?.takeIf { it.isNotBlank() }?.let { handle ->
                                                    val displayHandle = if (handle.startsWith("@")) handle else "@$handle"
                                                    Text(
                                                        text = displayHandle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (connectedTrackerLabels.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            connectedTrackerLabels.forEach { label ->
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colorScheme.surfaceContainerHigh
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = settingsButtonHeight),
                        shapes = ButtonDefaults.shapesFor(settingsButtonHeight),
                        contentPadding = ButtonDefaults.contentPaddingFor(
                            buttonHeight = settingsButtonHeight,
                            hasStartIcon = true
                        )
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Settings,
                            contentDescription = null,
                            size = ButtonDefaults.iconSizeFor(settingsButtonHeight)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(settingsButtonHeight)))
                        Text(
                            text = "Settings",
                            style = ButtonDefaults.textStyleFor(settingsButtonHeight)
                        )
                    }

                    Text(
                        text = "Multibox · v$versionName",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 2.dp)
                    )
                }
            }
        }
    }
}
