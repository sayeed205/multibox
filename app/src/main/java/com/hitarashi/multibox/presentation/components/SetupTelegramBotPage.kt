package com.hitarashi.multibox.presentation.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.telegram.TelegramBotBinding
import com.hitarashi.multibox.ui.theme.RoundedSans
import com.hitarashi.multibox.utils.tactilePressScale
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@Composable
fun SetupTelegramBotPage(
    botState: TelegramBotSetupUiState,
    currentUser: TelegramSessionUser?,
    bottomBarPadding: Dp = 128.dp,
    onSearchQueryChanged: (String) -> Unit,
    onSearchAndConnect: () -> Unit,
    onConnectBot: (TelegramBotSummary) -> Unit,
    onRetryConnect: () -> Unit,
    onRefreshKnownBots: () -> Unit,
    onStartSwitchBot: () -> Unit,
    onCancelSwitchBot: () -> Unit,
    onDisconnectBot: () -> Unit
) {
    val isConnectedMode = botState.isConfigured && !botState.isSwitchingBot && !botState.isConnecting

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = bottomBarPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = AbsoluteSmoothCornerShape(18.dp, 60),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isConnectedMode) Icons.Rounded.CheckCircle else Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isConnectedMode) "Bot connected" else "Connect your Multibox bot",
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isConnectedMode) {
                            "Your channels are organized under \"Multibox\" and muted in Telegram. Continue or switch bots anytime."
                        } else {
                            "Pick your private bot from chats or search by @username. Multibox handles invites, folder setup, and muting automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TelegramBotPickerContent(
                botState = botState,
                currentUser = currentUser,
                onSearchQueryChanged = onSearchQueryChanged,
                onSearchAndConnect = onSearchAndConnect,
                onConnectBot = onConnectBot,
                onRetryConnect = onRetryConnect,
                onRefreshKnownBots = onRefreshKnownBots,
                onStartSwitchBot = onStartSwitchBot,
                onCancelSwitchBot = onCancelSwitchBot,
                onDisconnectBot = onDisconnectBot
            )
        }
    }
}

private enum class BotContentPhase {
    CONNECTING,
    CONNECTED,
    PICKER
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun TelegramBotPickerContent(
    botState: TelegramBotSetupUiState,
    currentUser: TelegramSessionUser?,
    onSearchQueryChanged: (String) -> Unit,
    onSearchAndConnect: () -> Unit,
    onConnectBot: (TelegramBotSummary) -> Unit,
    onRetryConnect: () -> Unit,
    onRefreshKnownBots: () -> Unit,
    onStartSwitchBot: () -> Unit = {},
    onCancelSwitchBot: () -> Unit = {},
    onDisconnectBot: () -> Unit = {}
) {
    val context = LocalContext.current

    val phase = when {
        botState.isConnecting -> BotContentPhase.CONNECTING
        botState.isConfigured && !botState.isSwitchingBot -> BotContentPhase.CONNECTED
        else -> BotContentPhase.PICKER
    }

    AnimatedContent(
        targetState = phase,
        transitionSpec = {
            (fadeIn() + scaleIn(initialScale = 0.98f)) togetherWith fadeOut()
        },
        label = "TelegramBotPhase"
    ) { activePhase ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (activePhase) {
                BotContentPhase.CONNECTING -> {
                    HandshakeProgressCard(
                        bot = botState.activeBot,
                        currentStep = botState.currentStep ?: BotHandshakeStep.CONTACTING
                    )
                }

                BotContentPhase.CONNECTED -> {
                    val binding = botState.binding
                    if (binding != null) {
                        ConnectedBotSummaryCard(
                            binding = binding,
                            isBusy = botState.isConnecting,
                            onResync = { onConnectBot(binding.bot) },
                            onSwitchBot = onStartSwitchBot,
                            onDisconnect = onDisconnectBot
                        )
                    }
                    botState.inlineMessage?.let { msg ->
                        InlineNoticeBanner(msg)
                    }
                }

                BotContentPhase.PICKER -> {
                    if (botState.isSwitchingBot && botState.binding != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Choose a different bot",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(onClick = onCancelSwitchBot) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Keep ${botState.binding.bot.title}")
                            }
                        }
                    }

                    botState.unauthorizedFeedback?.let { authError ->
                        UnauthorizedRecoveryCard(
                            userId = authError.userId ?: currentUser?.id,
                            username = authError.username ?: currentUser?.username,
                            isConnecting = botState.isConnecting,
                            context = context,
                            onRetryConnect = onRetryConnect
                        )
                    }

                    botState.inlineMessage?.let { msg ->
                        InlineNoticeBanner(msg)
                    }

                    UsernameConnectCard(
                        query = botState.searchQuery,
                        isConnecting = botState.isConnecting,
                        onQueryChanged = onSearchQueryChanged,
                        onSubmit = onSearchAndConnect
                    )

                    KnownBotsListCard(
                        bots = botState.knownBots,
                        boundBotId = botState.binding?.bot?.botUserId,
                        isLoading = botState.isLoadingBots,
                        isConnecting = botState.isConnecting,
                        onRefresh = onRefreshKnownBots,
                        onConnectBot = onConnectBot
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HandshakeProgressCard(
    bot: TelegramBotSummary?,
    currentStep: BotHandshakeStep
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bot != null) {
                Text(
                    text = bot.username?.let { "Connecting to @$it" } ?: "Connecting to ${bot.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "BotHandshakeStep"
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = step.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedBotSummaryCard(
    binding: TelegramBotBinding,
    isBusy: Boolean,
    onResync: () -> Unit,
    onSwitchBot: () -> Unit,
    onDisconnect: () -> Unit
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = binding.bot.title.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = binding.bot.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    binding.bot.username?.let { handle ->
                        Text(
                            text = "@$handle",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onResync,
                    enabled = !isBusy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.tactilePressScale()
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Re-sync", style = MaterialTheme.typography.labelLarge)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusChip(icon = Icons.Rounded.FolderShared, label = "Multibox folder")
                StatusChip(icon = Icons.Rounded.NotificationsOff, label = "Muted in Telegram")
                binding.channels.forEach { ch ->
                    val badge = ch.purpose.displayLabel
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "$badge: ${ch.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSwitchBot,
                    enabled = !isBusy,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .tactilePressScale()
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Connect different", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = !isBusy,
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.tactilePressScale()
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Disconnect")
                }
            }
        }
    }
}

@Composable
private fun UnauthorizedRecoveryCard(
    userId: Long?,
    username: String?,
    isConnecting: Boolean,
    context: Context,
    onRetryConnect: () -> Unit
) {
    val displayHandle = username?.let { "@$it" }
    Surface(
        shape = AbsoluteSmoothCornerShape(22.dp, 60),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Approval required",
                style = MaterialTheme.typography.titleSmall,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = "Ask your Multibox admin to run /allow with your Telegram ID or username, then tap Retry.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (userId != null || displayHandle != null) {
                val identityLine = listOfNotNull(
                    userId?.let { "ID: $it" },
                    displayHandle
                ).joinToString("  •  ")
                Text(
                    text = identityLine,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (userId != null) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Telegram ID", userId.toString()))
                            Toast.makeText(context, "Copied ID $userId", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        modifier = Modifier.tactilePressScale()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy ID")
                    }
                }
                Button(
                    onClick = onRetryConnect,
                    enabled = !isConnecting,
                    shape = CircleShape,
                    modifier = Modifier.tactilePressScale()
                ) {
                    Text("Retry Connect")
                }
            }
        }
    }
}

@Composable
private fun InlineNoticeBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun UsernameConnectCard(
    query: String,
    isConnecting: Boolean,
    onQueryChanged: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Connect by @username",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    singleLine = true,
                    enabled = !isConnecting,
                    placeholder = { Text("your_multibox_bot") },
                    leadingIcon = {
                        Icon(Icons.Rounded.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onSubmit,
                    enabled = !isConnecting && query.isNotBlank(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    modifier = Modifier.tactilePressScale()
                ) {
                    Text("Connect", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun KnownBotsListCard(
    bots: List<TelegramBotSummary>,
    boundBotId: Long?,
    isLoading: Boolean,
    isConnecting: Boolean,
    onRefresh: () -> Unit,
    onConnectBot: (TelegramBotSummary) -> Unit
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Bots in your chats",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (bots.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "${bots.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading && !isConnecting,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh bots", modifier = Modifier.size(18.dp))
                }
            }

            if (bots.isEmpty()) {
                Text(
                    text = if (isLoading) {
                        "Scanning Telegram chats for bots…"
                    } else {
                        "No bots found in your recent chats. Enter your bot's username above."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = bots,
                        key = { it.botUserId }
                    ) { bot ->
                        val isBound = boundBotId == bot.botUserId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = bot.title.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bot.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    bot.username?.let { handle ->
                                        Text(
                                            text = "@$handle",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onConnectBot(bot) },
                                    enabled = !isConnecting,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.tactilePressScale()
                                ) {
                                    Text(if (isBound) "Connected" else "Connect")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
