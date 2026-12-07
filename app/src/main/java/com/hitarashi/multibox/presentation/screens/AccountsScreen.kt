@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.data.video.ActiveDeviceAuthSession
import com.hitarashi.multibox.presentation.viewmodel.VideoTrackerAccountUiModel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import com.hitarashi.multibox.presentation.components.rememberModalSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Button
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.clients.ListenBrainzProfileStats
import com.hitarashi.multibox.core.clients.TrackerAuthMethod
import com.hitarashi.multibox.presentation.components.CollapsibleCommonTopBar
import com.hitarashi.multibox.presentation.components.MiniPlayerHeight
import com.hitarashi.multibox.presentation.components.TelegramBackfillStatusBanner
import com.hitarashi.multibox.presentation.components.TelegramBotPickerContent
import com.hitarashi.multibox.presentation.components.TelegramBotSetupUiState
import com.hitarashi.multibox.presentation.viewmodel.AccountsViewModel
import com.hitarashi.multibox.presentation.viewmodel.ExternalAccountUiModel
import com.hitarashi.multibox.presentation.viewmodel.ExternalServiceAccount
import com.hitarashi.multibox.presentation.viewmodel.ListenBrainzConnectState
import com.hitarashi.multibox.presentation.viewmodel.ListenBrainzStatsUiState
import com.hitarashi.multibox.presentation.viewmodel.ListenBrainzUiModel
import com.hitarashi.multibox.presentation.viewmodel.ServiceCategory
import com.hitarashi.multibox.presentation.viewmodel.TrackerSignInState
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    onBackClick: () -> Unit,
    onOpenTelegramCatalog: () -> Unit = {},
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val botSetupState by viewModel.botSetupState.collectAsStateWithLifecycle()
    val listenBrainzConnectState by viewModel.listenBrainzConnectState.collectAsStateWithLifecycle()
    val trackerSignInState by viewModel.trackerSignInState.collectAsStateWithLifecycle()
    var showListenBrainzDialog by remember { mutableStateOf(false) }
    var showSimklAuthChoice by remember { mutableStateOf(false) }
    var showBotManagerSheet by remember { mutableStateOf(false) }
    var credentialSheetService by remember { mutableStateOf<ExternalServiceAccount?>(null) }

    LaunchedEffect(listenBrainzConnectState) {
        if (listenBrainzConnectState == ListenBrainzConnectState.Success) {
            showListenBrainzDialog = false
            viewModel.resetListenBrainzConnectState()
        }
    }

    LaunchedEffect(trackerSignInState) {
        if (trackerSignInState == TrackerSignInState.Success) {
            credentialSheetService = null
            viewModel.resetTrackerSignInState()
        }
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 180.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction =
            1f - (
                (topBarHeight.value - minTopBarHeightPx) /
                    (maxTopBarHeightPx - minTopBarHeightPx)
                ).coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown &&
                    (
                        lazyListState.firstVisibleItemIndex > 0 ||
                            lazyListState.firstVisibleItemScrollOffset > 0
                        )
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand =
                lazyListState.firstVisibleItemIndex == 0 &&
                    lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    val onConnectService: (ExternalServiceAccount) -> Unit = { service ->
        when (service) {
            ExternalServiceAccount.LISTENBRAINZ -> showListenBrainzDialog = true
            ExternalServiceAccount.SIMKL -> showSimklAuthChoice = true
            ExternalServiceAccount.MDBLIST -> viewModel.startDeviceCodeAuth(service)
            else -> {
                val provider = service.toTrackerProvider()
                val authMethod = provider?.capabilities?.primaryAuthMethod
                when {
                    authMethod == TrackerAuthMethod.PASSWORD || authMethod == TrackerAuthMethod.CREDENTIALS_OAUTH -> {
                        viewModel.resetTrackerSignInState()
                        credentialSheetService = service
                    }
                    viewModel.hasBuildTimeBrowserOAuth(service) -> {
                        viewModel.requestTrackerAuthorizeUrl(service) { authUrl ->
                            safeStartActivity(
                                context = context,
                                intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl))
                            )
                        }
                    }
                    else -> {
                        viewModel.resetTrackerSignInState()
                        credentialSheetService = service
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.nestedScroll(nestedScrollConnection).fillMaxSize()) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TelegramCatalogSummaryCard(
                    isConnected = uiState.isTelegramConnected,
                    accountLabel = uiState.telegramAccountLabel,
                    botSetupState = botSetupState,
                    cachedTracksCount = uiState.cachedAppleTracksCount,
                    cachedVariantsCount = uiState.cachedTelegramVariantsCount,
                    liveProfileMusicEnabled = uiState.telegramLiveProfileMusicEnabled,
                    onLiveProfileMusicChange = viewModel::setTelegramLiveProfileMusicEnabled,
                    onManageBot = {
                        viewModel.loadKnownBots()
                        showBotManagerSheet = true
                    },
                    onOpenCatalog = onOpenTelegramCatalog
                )
            }

            item(key = "telegram_backfill_banner") {
                TelegramBackfillStatusBanner()
            }

            if (uiState.connectedAccounts.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.presentation_batch_b_accounts_linked_services),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }

                items(
                    items = uiState.connectedAccounts,
                    key = { it.service.name }
                ) { account ->
                    ConnectedAccountCard(
                        account = account,
                        onManage = {
                            openService(
                                context = context,
                                service = account.service
                            )
                        },
                        onLogout = { viewModel.logout(account.service) },
                        painter = null,
                        extraContent = when (account.service) {
                            ExternalServiceAccount.LISTENBRAINZ -> {
                                {
                                    uiState.listenBrainz?.let { listenBrainz ->
                                        ListenBrainzCardExtras(
                                            model = listenBrainz,
                                            onToggleLocal = viewModel::setListenBrainzScrobbleLocal,
                                            onReconnect = { showListenBrainzDialog = true }
                                        )
                                    }
                                }
                            }
                            else -> {
                                {
                                    uiState.videoTrackers[account.service]?.let { model ->
                                        VideoTrackerCardExtras(
                                            model = model,
                                            onSyncHistory = { viewModel.syncTrackerHistory(account.service) },
                                            onToggleScrobble = { viewModel.setTrackerScrobbleEnabled(model.provider, it) },
                                            onTogglePushWatched = { viewModel.setTrackerPushWatchedEnabled(model.provider, it) },
                                            onToggleTwoWayPull = { viewModel.setTrackerTwoWayWatchedPull(model.provider, it) },
                                            onToggleWatchlistSync = { viewModel.setTrackerWatchlistSyncEnabled(model.provider, it) },
                                            onToggleRatingSync = { viewModel.setTrackerRatingSyncEnabled(model.provider, it) }
                                        )
                                    }
                                }
                            }
                        }
                    )
                }

                if (uiState.disconnectedServices.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.accounts_available_services),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }
                    item {
                        AvailableServicesCard(
                            disconnectedServices = uiState.disconnectedServices,
                            onConnect = onConnectService
                        )
                    }
                }
            } else {
                item {
                    EmptyAccountsCard(
                        disconnectedServices = uiState.disconnectedServices,
                        onConnect = onConnectService
                    )
                }
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(R.string.settings_accounts_row_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBackClick,
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp
        )

        if (showListenBrainzDialog) {
            ListenBrainzTokenDialog(
                connectState = listenBrainzConnectState,
                initialServerUrl = uiState.listenBrainz?.serverUrl,
                onConnect = viewModel::connectListenBrainz,
                onDismiss = {
                    showListenBrainzDialog = false
                    viewModel.resetListenBrainzConnectState()
                }
            )
        }

        if (showSimklAuthChoice) {
            AlertDialog(
                onDismissRequest = { showSimklAuthChoice = false },
                title = { Text("Connect Simkl") },
                text = {
                    Text("Sign in directly in your browser (PKCE) or use a PIN code on simkl.com/pin (ideal for TVs & shared devices).")
                },
                confirmButton = {
                    FilledTonalButton(
                        onClick = {
                            showSimklAuthChoice = false
                            viewModel.requestTrackerAuthorizeUrl(ExternalServiceAccount.SIMKL) { authUrl ->
                                safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                            }
                        }
                    ) {
                        Text("Browser Sign-In")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showSimklAuthChoice = false
                            viewModel.startDeviceCodeAuth(ExternalServiceAccount.SIMKL)
                        }
                    ) {
                        Text("Use Device PIN")
                    }
                }
            )
        }

        uiState.deviceAuthSession?.let { activeSession ->
            DeviceCodeAuthDialog(
                activeSession = activeSession,
                onOpenUrl = { url ->
                    safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                },
                onRetry = {
                    viewModel.startDeviceCodeAuth(ExternalServiceAccount.fromProvider(activeSession.provider))
                },
                onDismiss = viewModel::cancelDeviceCodeAuth
            )
        }

        credentialSheetService?.let { targetService ->
            TrackerCredentialsSheet(
                service = targetService,
                signInState = trackerSignInState,
                onSignInPassword = { user, pass, cid, csec ->
                    viewModel.signInTrackerWithPassword(targetService, user, pass, cid, csec)
                },
                onLaunchOAuth = { cid, csec ->
                    viewModel.requestTrackerAuthorizeUrl(targetService, cid, csec) { authUrl ->
                        safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                    }
                },
                onSubmitManualToken = { token, cid, csec ->
                    viewModel.completeManualTrackerToken(targetService, token, cid, csec)
                },
                onDismiss = {
                    credentialSheetService = null
                    viewModel.resetTrackerSignInState()
                }
            )
        }

        if (showBotManagerSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBotManagerSheet = false },
                sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Multibox Telegram Bot",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TelegramBotPickerContent(
                        botState = botSetupState,
                        currentUser = uiState.telegramUser,
                        onSearchQueryChanged = viewModel::onBotSearchQueryChanged,
                        onSearchAndConnect = viewModel::searchAndConnectBot,
                        onConnectBot = viewModel::connectBot,
                        onRetryConnect = viewModel::retryLastBot,
                        onRefreshKnownBots = viewModel::loadKnownBots,
                        onStartSwitchBot = viewModel::startSwitchBot,
                        onCancelSwitchBot = viewModel::cancelSwitchBot,
                        onDisconnectBot = viewModel::disconnectBot
                    )
                }
            }
        }
    }
}

@Composable
private fun TelegramCatalogSummaryCard(
    isConnected: Boolean,
    accountLabel: String?,
    botSetupState: TelegramBotSetupUiState,
    cachedTracksCount: Int,
    cachedVariantsCount: Int,
    liveProfileMusicEnabled: Boolean,
    onLiveProfileMusicChange: (Boolean) -> Unit,
    onManageBot: () -> Unit,
    onOpenCatalog: () -> Unit
) {
    Card(
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = AbsoluteSmoothCornerShape(14.dp, 60),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Multibox Bot & Channels",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val botSubtitle = botSetupState.binding?.let { b ->
                        val handle = b.bot.username?.let { "@$it" } ?: b.bot.title
                        val types = b.channels.map { it.purpose.displayLabel }.distinct().joinToString(" • ")
                        "$handle • $types"
                    }
                    Text(
                        text = when {
                            botSubtitle != null -> botSubtitle
                            isConnected -> accountLabel?.let { "Connected as $it • Bot pending" } ?: "Telegram active • Bot pending"
                            else -> "Sign in to link Music, Movies & Readings channels"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatTile(
                    title = "Channels",
                    value = (botSetupState.binding?.channels?.size ?: 0).toString(),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "Synced Songs",
                    value = cachedTracksCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onManageBot,
                    enabled = isConnected,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (botSetupState.binding != null) "Manage Bot" else "Connect Bot")
                }

                FilledTonalButton(
                    onClick = onOpenCatalog,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Music Sync")
                }
            }

            if (isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show playing song on Telegram profile",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sync active Telegram tracks while playing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = liveProfileMusicEnabled,
                        onCheckedChange = onLiveProfileMusicChange
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(18.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ConnectedAccountCard(
    account: ExternalAccountUiModel,
    onManage: () -> Unit,
    onLogout: () -> Unit,
    painter: androidx.compose.ui.graphics.painter.Painter? = null,
    extraContent: (@Composable () -> Unit)? = null
) {
    val statusConnected = stringResource(R.string.presentation_batch_b_accounts_status_connected)
    val openService = stringResource(R.string.presentation_batch_b_accounts_open_service)
    val loggingOut = stringResource(R.string.presentation_batch_b_accounts_logging_out)
    val logOut = stringResource(R.string.cd_logout)
    val palette = servicePalette(account.service)
    val cardShape = AbsoluteSmoothCornerShape(28.dp, 60)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
) {
    Surface(
        shape = AbsoluteSmoothCornerShape(16.dp, 60),
        color = palette.iconContainer
    ) {
        if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = palette.iconTint,
                modifier = Modifier
                    .padding(10.dp)
                    .size(20.dp)
            )
        } else {
            ServiceIcon(
                service = account.service,
                tint = palette.iconTint,
                modifier = Modifier
                    .padding(10.dp)
                    .size(20.dp)
            )
        }
    }

    Spacer(Modifier.size(12.dp))

    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = account.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = account.accountLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }

    Surface(
        shape = AbsoluteSmoothCornerShape(12.dp, 60),
        color = palette.statusContainer
    ) {
        Text(
            text = statusConnected,
            style = MaterialTheme.typography.labelMedium,
            color = palette.statusTint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

            Surface(
                shape = AbsoluteSmoothCornerShape(14.dp, 60),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = palette.statusTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = account.syncedContentLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            extraContent?.invoke()

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))

            FilledTonalButton(
                onClick = onManage,
                enabled = !account.isLoggingOut,
                shape = AbsoluteSmoothCornerShape(18.dp, 60),
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.primaryActionContainer,
                    contentColor = palette.primaryActionTint,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = openService,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onLogout,
                enabled = !account.isLoggingOut,
                shape = AbsoluteSmoothCornerShape(18.dp, 60),
                border = BorderStroke(1.dp, palette.primaryActionTint.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (account.isLoggingOut) {
                    LoadingIndicator(
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (account.isLoggingOut) loggingOut else logOut,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EmptyAccountsCard(
    disconnectedServices: ImmutableList<ExternalServiceAccount>,
    onConnect: (ExternalServiceAccount) -> Unit
) {
    val noLinkedTitle = stringResource(R.string.presentation_batch_b_accounts_no_linked_title)
    val noLinkedBody = stringResource(R.string.presentation_batch_b_accounts_no_linked_body)
    Card(
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = noLinkedTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = noLinkedBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            disconnectedServices.forEach { service ->
                ConnectServiceButton(service = service, onConnect = onConnect)
            }
        }
    }
}

private data class ServicePalette(
    val iconContainer: Color,
    val iconTint: Color,
    val statusContainer: Color,
    val statusTint: Color,
    val primaryActionContainer: Color,
    val primaryActionTint: Color
)

@Composable
private fun servicePalette(service: ExternalServiceAccount): ServicePalette {
    return when (service) {
        ExternalServiceAccount.LISTENBRAINZ -> ServicePalette(
            iconContainer = Color(0xFFEB743B),
            iconTint = Color.White,
            statusContainer = Color(0xFFFFE8DC),
            statusTint = Color(0xFFA84A17),
            primaryActionContainer = Color(0xFFFFE3D3),
            primaryActionTint = Color(0xFFA84A17)
        )
        ExternalServiceAccount.TRAKT -> ServicePalette(
            iconContainer = Color(0xFFED1C24),
            iconTint = Color.White,
            statusContainer = Color(0xFFFFDAD8),
            statusTint = Color(0xFF93000B),
            primaryActionContainer = Color(0xFFFFDAD8),
            primaryActionTint = Color(0xFF93000B)
        )
        ExternalServiceAccount.SIMKL -> ServicePalette(
            iconContainer = Color(0xFF1F2329),
            iconTint = Color.White,
            statusContainer = Color(0xFFE0E5EC),
            statusTint = Color(0xFF1F2329),
            primaryActionContainer = Color(0xFFE0E5EC),
            primaryActionTint = Color(0xFF1F2329)
        )
        ExternalServiceAccount.MDBLIST -> ServicePalette(
            iconContainer = Color(0xFF4084C8),
            iconTint = Color.White,
            statusContainer = Color(0xFFD6E9FF),
            statusTint = Color(0xFF154273),
            primaryActionContainer = Color(0xFFD6E9FF),
            primaryActionTint = Color(0xFF154273)
        )
        ExternalServiceAccount.ANILIST -> ServicePalette(
            iconContainer = Color(0xFF02A9FF),
            iconTint = Color.White,
            statusContainer = Color(0xFFD8F3FF),
            statusTint = Color(0xFF005689),
            primaryActionContainer = Color(0xFFD8F3FF),
            primaryActionTint = Color(0xFF005689)
        )
        ExternalServiceAccount.MAL -> ServicePalette(
            iconContainer = Color(0xFF2E51A2),
            iconTint = Color.White,
            statusContainer = Color(0xFFDDE4FF),
            statusTint = Color(0xFF1A3472),
            primaryActionContainer = Color(0xFFDDE4FF),
            primaryActionTint = Color(0xFF1A3472)
        )
        ExternalServiceAccount.KITSU -> ServicePalette(
            iconContainer = Color(0xFFF75239),
            iconTint = Color.White,
            statusContainer = Color(0xFFFFE0DA),
            statusTint = Color(0xFF8C1D0D),
            primaryActionContainer = Color(0xFFFFE0DA),
            primaryActionTint = Color(0xFF8C1D0D)
        )
        ExternalServiceAccount.MANGAUPDATES -> ServicePalette(
            iconContainer = Color(0xFF4E6B88),
            iconTint = Color.White,
            statusContainer = Color(0xFFE1EAF2),
            statusTint = Color(0xFF213A52),
            primaryActionContainer = Color(0xFFE1EAF2),
            primaryActionTint = Color(0xFF213A52)
        )
        ExternalServiceAccount.SHIKIMORI -> ServicePalette(
            iconContainer = Color(0xFF2A2D34),
            iconTint = Color.White,
            statusContainer = Color(0xFFE5E7EB),
            statusTint = Color(0xFF22252C),
            primaryActionContainer = Color(0xFFE5E7EB),
            primaryActionTint = Color(0xFF22252C)
        )
        ExternalServiceAccount.BANGUMI -> ServicePalette(
            iconContainer = Color(0xFFF09199),
            iconTint = Color.White,
            statusContainer = Color(0xFFFFECEE),
            statusTint = Color(0xFF8F2D36),
            primaryActionContainer = Color(0xFFFFECEE),
            primaryActionTint = Color(0xFF8F2D36)
        )
        ExternalServiceAccount.MANGADEX -> ServicePalette(
            iconContainer = Color(0xFFFF6740),
            iconTint = Color.White,
            statusContainer = Color(0xFFFFE4DC),
            statusTint = Color(0xFF9C2F12),
            primaryActionContainer = Color(0xFFFFE4DC),
            primaryActionTint = Color(0xFF9C2F12)
        )
    }
}

private fun accountIcon(service: ExternalServiceAccount): ImageVector {
    return when (service) {
        ExternalServiceAccount.LISTENBRAINZ -> Icons.Rounded.GraphicEq
        ExternalServiceAccount.TRAKT,
        ExternalServiceAccount.SIMKL,
        ExternalServiceAccount.MDBLIST -> Icons.Rounded.Movie
        ExternalServiceAccount.MANGAUPDATES -> Icons.AutoMirrored.Rounded.MenuBook
        ExternalServiceAccount.MANGADEX -> Icons.Rounded.AutoStories
        else -> Icons.AutoMirrored.Rounded.MenuBook
    }
}

private fun providerDrawableRes(service: ExternalServiceAccount): Int? = when (service) {
    ExternalServiceAccount.TRAKT -> R.drawable.ic_provider_trakt
    ExternalServiceAccount.SIMKL -> R.drawable.ic_provider_simkl
    ExternalServiceAccount.MDBLIST -> R.drawable.ic_provider_mdblist
    ExternalServiceAccount.ANILIST -> R.drawable.ic_provider_anilist
    ExternalServiceAccount.MAL -> R.drawable.ic_provider_mal
    ExternalServiceAccount.KITSU -> R.drawable.ic_provider_kitsu
    ExternalServiceAccount.SHIKIMORI -> R.drawable.ic_provider_shikimori
    ExternalServiceAccount.BANGUMI -> R.drawable.ic_provider_bangumi
    ExternalServiceAccount.LISTENBRAINZ,
    ExternalServiceAccount.MANGAUPDATES,
    ExternalServiceAccount.MANGADEX -> null
}

@Composable
private fun ServiceIcon(service: ExternalServiceAccount, tint: Color, modifier: Modifier = Modifier) {
    val resId = providerDrawableRes(service)
    if (resId != null) {
        androidx.compose.foundation.Image(
            painter = painterResource(resId),
            contentDescription = null,
            modifier = modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
        )
    } else {
        Icon(
            imageVector = accountIcon(service),
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
    }
}

@Composable
private fun serviceDisplayName(service: ExternalServiceAccount): String {
    return when (service) {
        ExternalServiceAccount.LISTENBRAINZ -> stringResource(R.string.accounts_listenbrainz_title)
        else -> service.trackerProvider?.displayName ?: service.name
    }
}

private fun openService(
    context: Context,
    service: ExternalServiceAccount
) {
    val url = service.trackerProvider?.websiteUrl ?: "https://listenbrainz.org"
    safeStartActivity(
        context = context,
        intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    )
}

private fun safeStartActivity(
    context: Context,
    intent: Intent
) {
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, context.getString(R.string.accounts_unable_open_screen), Toast.LENGTH_SHORT).show()
        }
}

@Composable
private fun AvailableServicesCard(
    disconnectedServices: ImmutableList<ExternalServiceAccount>,
    onConnect: (ExternalServiceAccount) -> Unit
) {
    Card(
        shape = AbsoluteSmoothCornerShape(28.dp, 60),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val grouped = ServiceCategory.entries.mapNotNull { category ->
                val list = disconnectedServices.filter { it.category == category }
                if (list.isEmpty()) null else category to list
            }
            grouped.forEachIndexed { idx, (category, services) ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                    services.forEach { service ->
                        ConnectServiceButton(service = service, onConnect = onConnect)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectServiceButton(
    service: ExternalServiceAccount,
    onConnect: (ExternalServiceAccount) -> Unit
) {
    val connectTemplate = stringResource(R.string.presentation_batch_b_accounts_connect_service)
    val scopeBadge = when {
        service == ExternalServiceAccount.LISTENBRAINZ -> "Token"
        service.trackerProvider?.capabilities?.supportsVideo == true &&
            service.trackerProvider.capabilities.supportsReadings -> "Anime & Readings"
        service.trackerProvider?.capabilities?.supportsReadings == true -> "Readings"
        else -> "Movies & TV"
    }
    FilledTonalButton(
        onClick = { onConnect(service) },
        shape = AbsoluteSmoothCornerShape(16.dp, 60),
        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                ServiceIcon(
                    service = service,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = connectTemplate.format(serviceDisplayName(service)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = AbsoluteSmoothCornerShape(8.dp, 60),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
            ) {
                Text(
                    text = scopeBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ListenBrainzCardExtras(
    model: ListenBrainzUiModel,
    onToggleLocal: (Boolean) -> Unit,
    onReconnect: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (model.statsState != ListenBrainzStatsUiState.Unavailable) {
            Crossfade(targetState = model.statsState, label = "listenBrainzStats") { state ->
                when (state) {
                    ListenBrainzStatsUiState.Loading -> ListenBrainzStatsSkeleton()
                    is ListenBrainzStatsUiState.Loaded -> ListenBrainzStatsContent(
                        stats = state.stats,
                        pendingCount = model.pendingCount
                    )
                    ListenBrainzStatsUiState.Unavailable -> {}
                }
            }
        }
        if (model.needsReauth) {
            Surface(
                shape = AbsoluteSmoothCornerShape(14.dp, 60),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = stringResource(R.string.accounts_listenbrainz_needs_reauth),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(onClick = onReconnect) {
                        Text(
                            text = stringResource(R.string.accounts_listenbrainz_reconnect),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        ScrobbleSourceToggleRow(
            label = stringResource(R.string.accounts_listenbrainz_scrobble_local),
            checked = model.scrobbleLocal,
            onCheckedChange = onToggleLocal
        )
        Text(
            text = stringResource(R.string.accounts_listenbrainz_toggle_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        model.serverUrl?.let { serverUrl ->
            Text(
                text = stringResource(R.string.accounts_listenbrainz_custom_server, serverUrl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VideoTrackerCardExtras(
    model: VideoTrackerAccountUiModel,
    onSyncHistory: () -> Unit,
    onToggleScrobble: (Boolean) -> Unit,
    onTogglePushWatched: (Boolean) -> Unit,
    onToggleTwoWayPull: (Boolean) -> Unit,
    onToggleWatchlistSync: (Boolean) -> Unit,
    onToggleRatingSync: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val caps = model.capabilities
        val prefs = model.preferences
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (caps.supportsVideo) {
                TrackerCapabilityBadge("Video")
            }
            if (caps.supportsReadings) {
                TrackerCapabilityBadge("Readings")
            }
            if (caps.supportsReadingVolumePush) {
                TrackerCapabilityBadge("Volumes")
            }
            if (caps.supportsRatingSync) {
                TrackerCapabilityBadge("Ratings")
            }
        }
        val scrobbleLabel = when {
            caps.supportsVideo && caps.supportsReadings -> "Auto-scrobble playback & readings"
            caps.supportsReadings -> "Auto-scrobble chapters read"
            else -> "Auto-scrobble playback"
        }
        val pushLabel = when {
            caps.supportsVideo && caps.supportsReadings -> "Push watched & read progress"
            caps.supportsReadings -> "Push chapters & volumes read"
            else -> "Push watched episodes & movies"
        }
        val pullLabel = when {
            caps.supportsReadings && !caps.supportsVideo -> "Two-way sync (pull reading list)"
            else -> "Two-way sync (pull history)"
        }
        val planLabel = when {
            caps.supportsReadings && !caps.supportsVideo -> "Sync plan to read"
            else -> "Sync watchlist / planned"
        }
        if (caps.supportsScrobble) {
            ScrobbleSourceToggleRow(
                label = scrobbleLabel,
                checked = prefs.scrobbleEnabled,
                onCheckedChange = onToggleScrobble
            )
        }
        if (caps.supportsWatchedPush) {
            ScrobbleSourceToggleRow(
                label = pushLabel,
                checked = prefs.pushWatchedEnabled,
                onCheckedChange = onTogglePushWatched
            )
        }
        if (caps.supportsTwoWayWatchedPull) {
            ScrobbleSourceToggleRow(
                label = pullLabel,
                checked = prefs.twoWayWatchedPull,
                onCheckedChange = onToggleTwoWayPull
            )
        }
        if (caps.supportsWatchlistSync) {
            ScrobbleSourceToggleRow(
                label = planLabel,
                checked = prefs.watchlistSyncEnabled,
                onCheckedChange = onToggleWatchlistSync
            )
        }
        if (caps.supportsRatingSync) {
            ScrobbleSourceToggleRow(
                label = "Sync personal ratings",
                checked = prefs.ratingSyncEnabled,
                onCheckedChange = onToggleRatingSync
            )
        }
        FilledTonalButton(
            onClick = onSyncHistory,
            enabled = !model.isSyncingHistory,
            shape = AbsoluteSmoothCornerShape(16.dp, 60),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (model.isSyncingHistory) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                if (model.isSyncingHistory) {
                    "Syncing ${model.provider.displayName}…"
                } else {
                    "Sync ${model.provider.displayName} Now"
                }
            )
        }
        model.statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeviceCodeAuthDialog(
    activeSession: ActiveDeviceAuthSession,
    onOpenUrl: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val session = activeSession.session
    val targetUrl = session.verificationUriComplete ?: session.verificationUri
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect ${activeSession.provider.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Open the verification page, sign in to ${activeSession.provider.displayName}, and confirm this code:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = AbsoluteSmoothCornerShape(14.dp, 60),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = session.userCode,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(session.userCode))
                                Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }
                    }
                }
                Text(
                    text = session.verificationUri,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (activeSession.errorMessage != null) {
                    Text(
                        text = activeSession.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (activeSession.isPolling) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Waiting for authorization…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (activeSession.errorMessage != null) {
                FilledTonalButton(onClick = onRetry) {
                    Text("Retry Code")
                }
            } else {
                FilledTonalButton(onClick = { onOpenUrl(targetUrl) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Page")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ListenBrainzStatsContent(
    stats: ListenBrainzProfileStats,
    pendingCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            stats.listenCount?.let { count ->
                StatTile(
                    title = stringResource(R.string.accounts_listenbrainz_stat_listens),
                    value = NumberFormat.getIntegerInstance().format(count),
                    modifier = Modifier.weight(1f)
                )
            }
            StatTile(
                title = stringResource(R.string.accounts_listenbrainz_stat_queued),
                value = pendingCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }
        if (stats.playingNowAvailable) {
            ListenBrainzNowPlayingRow(
                track = stats.nowPlayingTrack,
                artist = stats.nowPlayingArtist
            )
        }
    }
}

@Composable
private fun ListenBrainzStatsSkeleton() {
    val shimmer = rememberInfiniteTransition(label = "lbSkeleton")
    val progress = shimmer.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "lbSkeletonSweep"
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SkeletonBlock(
                progress = progress,
                shape = AbsoluteSmoothCornerShape(18.dp, 60),
                modifier = Modifier.weight(1f).height(70.dp)
            )
            SkeletonBlock(
                progress = progress,
                shape = AbsoluteSmoothCornerShape(18.dp, 60),
                modifier = Modifier.weight(1f).height(70.dp)
            )
        }
        SkeletonBlock(
            progress = progress,
            shape = AbsoluteSmoothCornerShape(14.dp, 60),
            modifier = Modifier.fillMaxWidth().height(44.dp)
        )
    }
}

@Composable
private fun SkeletonBlock(
    progress: State<Float>,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val baseColor = MaterialTheme.colorScheme.surfaceContainerLow
    val highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(baseColor)
                val sweepCenter = size.width * (progress.value * 2f - 0.5f)
                val sweepRadius = size.width * 0.35f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        start = Offset(sweepCenter - sweepRadius, 0f),
                        end = Offset(sweepCenter + sweepRadius, size.height)
                    )
                )
            }
    )
}

@Composable
private fun ListenBrainzNowPlayingRow(
    track: String?,
    artist: String?
) {
    val isPlaying = track != null
    val containerColor = if (isPlaying) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isPlaying) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = AbsoluteSmoothCornerShape(14.dp, 60),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconModifier = if (isPlaying) {
                val pulse = rememberInfiniteTransition(label = "scrobblePulse")
                val pulseAlpha by pulse.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                    label = "scrobblePulseAlpha"
                )
                Modifier.size(16.dp).graphicsLayer { alpha = pulseAlpha }
            } else {
                Modifier.size(16.dp)
            }
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = contentColor,
                modifier = iconModifier
            )
            Spacer(modifier = Modifier.size(8.dp))
            if (isPlaying) {
                Column {
                    Text(
                        text = stringResource(R.string.accounts_listenbrainz_now_playing_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor
                    )
                    Text(
                        text = if (artist.isNullOrBlank()) {
                            track.orEmpty()
                        } else {
                            stringResource(
                                R.string.accounts_listenbrainz_now_playing_format,
                                track.orEmpty(),
                                artist
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.accounts_listenbrainz_now_playing_idle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun ScrobbleSourceToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ListenBrainzTokenDialog(
    connectState: ListenBrainzConnectState,
    initialServerUrl: String?,
    onConnect: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var token by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf(initialServerUrl.orEmpty()) }
    val failedState = connectState as? ListenBrainzConnectState.Failed

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accounts_listenbrainz_token_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.accounts_listenbrainz_token_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(stringResource(R.string.accounts_listenbrainz_token_hint)) },
                    singleLine = true,
                    isError = failedState != null && !failedState.invalidUrl,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(stringResource(R.string.accounts_listenbrainz_server_hint)) },
                    supportingText = {
                        Text(stringResource(R.string.accounts_listenbrainz_server_supporting))
                    },
                    singleLine = true,
                    isError = failedState?.invalidUrl == true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                if (failedState != null) {
                    Text(
                        text = stringResource(
                            if (failedState.invalidUrl) {
                                R.string.accounts_listenbrainz_invalid_url
                            } else {
                                R.string.accounts_listenbrainz_connect_failed
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                TextButton(
                    onClick = {
                        safeStartActivity(
                            context = context,
                            intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://listenbrainz.org/settings/"))
                        )
                    }
                ) {
                    Text(stringResource(R.string.accounts_listenbrainz_get_token))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConnect(token, serverUrl) },
                enabled = token.isNotBlank() && connectState != ListenBrainzConnectState.Connecting
            ) {
                if (connectState == ListenBrainzConnectState.Connecting) {
                    LoadingIndicator(modifier = Modifier.size(16.dp))
                } else {
                    Text(stringResource(R.string.accounts_listenbrainz_connect))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun TrackerCapabilityBadge(label: String) {
    Surface(
        shape = AbsoluteSmoothCornerShape(10.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackerCredentialsSheet(
    service: ExternalServiceAccount,
    signInState: TrackerSignInState,
    onSignInPassword: (username: String, password: String, clientId: String, clientSecret: String) -> Unit,
    onLaunchOAuth: (clientId: String, clientSecret: String) -> Unit,
    onSubmitManualToken: (tokenOrCallback: String, clientId: String, clientSecret: String) -> Unit,
    onDismiss: () -> Unit
) {
    val provider = service.toTrackerProvider() ?: return
    val authMethod = provider.capabilities.primaryAuthMethod
    val isSubmitting = signInState == TrackerSignInState.Submitting
    val errorText = (signInState as? TrackerSignInState.Failed)?.message

    var username by remember(service) { mutableStateOf("") }
    var password by remember(service) { mutableStateOf("") }
    var clientId by remember(service) { mutableStateOf("") }
    var clientSecret by remember(service) { mutableStateOf("") }
    var manualToken by remember(service) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val palette = servicePalette(service)
                Surface(
                    shape = AbsoluteSmoothCornerShape(14.dp, 60),
                    color = palette.iconContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ServiceIcon(
                            service = service,
                            tint = palette.iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect ${provider.displayName}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (authMethod) {
                            TrackerAuthMethod.PASSWORD -> "Sign in with your ${provider.displayName} account credentials"
                            TrackerAuthMethod.CREDENTIALS_OAUTH -> "Sign in with your MangaDex account & Personal API Client"
                            else -> "Authorize via browser OAuth or paste your access token / callback URL"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (authMethod == TrackerAuthMethod.PASSWORD || authMethod == TrackerAuthMethod.CREDENTIALS_OAUTH) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = {
                        Text(if (service == ExternalServiceAccount.KITSU) "Email or Username" else "Username")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (authMethod == TrackerAuthMethod.CREDENTIALS_OAUTH) {
                    OutlinedTextField(
                        value = clientId,
                        onValueChange = { clientId = it },
                        label = { Text("Personal Client ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = clientSecret,
                        onValueChange = { clientSecret = it },
                        label = { Text("Personal Client Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("OAuth Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (service == ExternalServiceAccount.SHIKIMORI || service == ExternalServiceAccount.BANGUMI) {
                    OutlinedTextField(
                        value = clientSecret,
                        onValueChange = { clientSecret = it },
                        label = { Text("OAuth Client Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedButton(
                    onClick = { onLaunchOAuth(clientId.trim(), clientSecret.trim()) },
                    enabled = clientId.isNotBlank() && !isSubmitting,
                    shape = AbsoluteSmoothCornerShape(16.dp, 60),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Authorize in Browser")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                OutlinedTextField(
                    value = manualToken,
                    onValueChange = { manualToken = it },
                    label = { Text("Access Token or Redirect URI") },
                    supportingText = { Text("Paste the redirected multibox:// URI or access token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = AbsoluteSmoothCornerShape(16.dp, 60),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                val canSubmit = when (authMethod) {
                    TrackerAuthMethod.PASSWORD -> username.isNotBlank() && password.isNotBlank()
                    TrackerAuthMethod.CREDENTIALS_OAUTH ->
                        username.isNotBlank() && password.isNotBlank() && clientId.isNotBlank() && clientSecret.isNotBlank()
                    else -> manualToken.isNotBlank()
                }
                Button(
                    onClick = {
                        when (authMethod) {
                            TrackerAuthMethod.PASSWORD,
                            TrackerAuthMethod.CREDENTIALS_OAUTH ->
                                onSignInPassword(username, password, clientId, clientSecret)
                            else -> onSubmitManualToken(manualToken, clientId, clientSecret)
                        }
                    },
                    enabled = canSubmit && !isSubmitting,
                    shape = AbsoluteSmoothCornerShape(16.dp, 60),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Sign In")
                    }
                }
            }
        }
    }
}
