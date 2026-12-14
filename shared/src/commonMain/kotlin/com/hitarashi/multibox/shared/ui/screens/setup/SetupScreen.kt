package com.hitarashi.multibox.shared.ui.screens.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.presentation.viewmodel.SetupEvent
import com.hitarashi.multibox.presentation.viewmodel.SetupUiState
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupViewModel
import com.hitarashi.multibox.shared.ui.components.LottieColorOverride
import com.hitarashi.multibox.shared.ui.components.MultiboxLottieAnimation
import com.hitarashi.multibox.shared.ui.components.OptionSelectionSheet
import com.hitarashi.multibox.shared.ui.components.rememberOpenFilePickerLauncher
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.platform.SetupPlatformController
import com.hitarashi.multibox.shared.ui.platform.SetupPlatformPermissionsState
import com.hitarashi.multibox.shared.ui.platform.rememberLanguageOptionsMap
import com.hitarashi.multibox.shared.ui.platform.rememberSetupPlatformController
import com.hitarashi.multibox.shared.ui.platform.stringResource as languageStringResource
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.app_name
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.cd_finish
import multibox.shared.generated.resources.cd_next_step
import multibox.shared.generated.resources.setcat_app_language_label
import multibox.shared.generated.resources.setcat_toast_battery_settings_unavailable
import multibox.shared.generated.resources.setup_alarms_allow_cta
import multibox.shared.generated.resources.setup_alarms_allowed_cta
import multibox.shared.generated.resources.setup_alarms_schedule_subtitle
import multibox.shared.generated.resources.setup_alarms_schedule_title
import multibox.shared.generated.resources.setup_alarms_timer_subtitle
import multibox.shared.generated.resources.setup_alarms_timer_title
import multibox.shared.generated.resources.setup_all_set_body
import multibox.shared.generated.resources.setup_all_set_title
import multibox.shared.generated.resources.setup_backup_have_description
import multibox.shared.generated.resources.setup_backup_have_title
import multibox.shared.generated.resources.setup_backup_library_subtitle
import multibox.shared.generated.resources.setup_backup_library_title
import multibox.shared.generated.resources.setup_backup_prefs_subtitle
import multibox.shared.generated.resources.setup_backup_prefs_title
import multibox.shared.generated.resources.setup_battery_optimization_description
import multibox.shared.generated.resources.setup_battery_optimization_title
import multibox.shared.generated.resources.setup_battery_playback_subtitle
import multibox.shared.generated.resources.setup_battery_playback_title
import multibox.shared.generated.resources.setup_battery_sync_subtitle
import multibox.shared.generated.resources.setup_battery_sync_title
import multibox.shared.generated.resources.setup_battery_unrestricted_cta
import multibox.shared.generated.resources.setup_checking_backup
import multibox.shared.generated.resources.setup_disable_battery_optimization
import multibox.shared.generated.resources.setup_finish_footer
import multibox.shared.generated.resources.setup_finish_media_subtitle
import multibox.shared.generated.resources.setup_finish_media_title
import multibox.shared.generated.resources.setup_finish_telegram_connected
import multibox.shared.generated.resources.setup_finish_telegram_default
import multibox.shared.generated.resources.setup_finish_telegram_skipped
import multibox.shared.generated.resources.setup_finish_telegram_title
import multibox.shared.generated.resources.setup_import_backup
import multibox.shared.generated.resources.setup_inspecting_backup
import multibox.shared.generated.resources.setup_lets_go
import multibox.shared.generated.resources.setup_media_all_allowed
import multibox.shared.generated.resources.setup_media_allow_cta
import multibox.shared.generated.resources.setup_media_blocked_hint
import multibox.shared.generated.resources.setup_media_open_settings
import multibox.shared.generated.resources.setup_media_rationale_hint
import multibox.shared.generated.resources.setup_media_row_allow
import multibox.shared.generated.resources.setup_media_row_allowed
import multibox.shared.generated.resources.setup_media_video_subtitle
import multibox.shared.generated.resources.setup_media_video_title
import multibox.shared.generated.resources.setup_notif_allow_cta
import multibox.shared.generated.resources.setup_notif_blocked_hint
import multibox.shared.generated.resources.setup_notif_downloads_subtitle
import multibox.shared.generated.resources.setup_notif_downloads_title
import multibox.shared.generated.resources.setup_notif_enabled_cta
import multibox.shared.generated.resources.setup_notif_open_settings
import multibox.shared.generated.resources.setup_notif_playback_subtitle
import multibox.shared.generated.resources.setup_notif_playback_title
import multibox.shared.generated.resources.setup_notif_rationale_hint
import multibox.shared.generated.resources.setup_permission_alarms_description
import multibox.shared.generated.resources.setup_permission_alarms_title
import multibox.shared.generated.resources.setup_permission_media_description
import multibox.shared.generated.resources.setup_permission_media_title
import multibox.shared.generated.resources.setup_permission_notifications_description
import multibox.shared.generated.resources.setup_permission_notifications_title
import multibox.shared.generated.resources.setup_recommended
import multibox.shared.generated.resources.setup_restoring_backup
import multibox.shared.generated.resources.setup_step_format
import multibox.shared.generated.resources.setup_theme_dark_description
import multibox.shared.generated.resources.setup_theme_dark_title
import multibox.shared.generated.resources.setup_theme_follow_description
import multibox.shared.generated.resources.setup_theme_follow_title
import multibox.shared.generated.resources.setup_theme_footer
import multibox.shared.generated.resources.setup_theme_light_description
import multibox.shared.generated.resources.setup_theme_light_title
import multibox.shared.generated.resources.setup_theme_subtitle
import multibox.shared.generated.resources.setup_theme_title
import multibox.shared.generated.resources.setup_welcome_prefix
import multibox.shared.generated.resources.skip_for_now
import multibox.shared.generated.resources.skip_not_now
import multibox.shared.generated.resources.toast_connect_telegram_bot_first
import multibox.shared.generated.resources.toast_connect_telegram_first
import multibox.shared.generated.resources.toast_grant_all_permissions
import multibox.shared.generated.resources.toast_grant_permission_first
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SetupScreen(
    setupViewModel: SetupViewModel = koinViewModel(),
    onSetupComplete: () -> Unit
) {
    val platformController = rememberSetupPlatformController(
        onPermissionStateUpdated = { setupViewModel.checkPermissions() }
    )
    val platformState by platformController.state.collectAsStateWithLifecycle()
    val uiState by setupViewModel.uiState.collectAsStateWithLifecycle()

    var selectedBackupUri by remember { mutableStateOf<String?>(null) }
    val launchBackupPicker = rememberOpenFilePickerLauncher(mimeTypes = listOf("*/*")) { uri ->
        if (!uri.isNullOrBlank()) {
            selectedBackupUri = uri
            setupViewModel.inspectBackupFile(uri)
        }
    }

    LaunchedEffect(Unit) {
        setupViewModel.checkPermissions()
    }

    val pages = remember(
        platformState.isAndroidRuntime,
        platformState.hasNotificationsStep,
        platformState.hasAlarmsStep,
        platformState.hasBatteryOptimizationStep
    ) {
        buildSetupPages(platformState)
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val currentPage = pages[pagerState.currentPage.coerceIn(0, pages.lastIndex)]
    val isNextButtonEnabled = isPermissionGateSatisfied(currentPage, uiState, platformState)
    var previousPageIndex by remember { mutableIntStateOf(0) }

    val navigateToPage: (Int) -> Unit = { targetPage ->
        scope.launch {
            val boundedPage = targetPage.coerceIn(0, pages.lastIndex)
            if (boundedPage != pagerState.currentPage) {
                pagerState.animateScrollToPage(boundedPage)
            }
        }
    }

    val batteryOptimizationPageIndex = remember(pages) { pages.indexOf(SetupPage.BatteryOptimization) }
    val finishPageIndex = remember(pages) { pages.indexOf(SetupPage.Finish) }

    LaunchedEffect(setupViewModel, platformController, batteryOptimizationPageIndex, finishPageIndex) {
        setupViewModel.events.collectLatest { event ->
            when (event) {
                is SetupEvent.Message -> {
                    platformController.showToast(event.value)
                }
                is SetupEvent.RestoreCompleted -> {
                    platformController.showToast(event.message)
                    platformController.refreshPermissions()
                    val latestPlatformState = platformController.state.value
                    val targetPageIndex = when {
                        batteryOptimizationPageIndex >= 0 && !latestPlatformState.batteryOptimizationIgnored ->
                            batteryOptimizationPageIndex
                        finishPageIndex >= 0 -> finishPageIndex
                        else -> null
                    }
                    if (targetPageIndex != null) {
                        pagerState.animateScrollToPage(targetPageIndex)
                    } else {
                        onSetupComplete()
                    }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage > previousPageIndex) {
            val blockedPageIndex = firstBlockedForwardPageIndex(
                pages = pages,
                fromPageIndex = previousPageIndex,
                toPageIndex = pagerState.currentPage,
                uiState = uiState,
                platformState = platformState
            )
            if (blockedPageIndex != null) {
                platformController.refreshPermissions()
                setupViewModel.checkPermissions()
                pagerState.scrollToPage(blockedPageIndex)
                previousPageIndex = blockedPageIndex
                val messageRes = when (pages[blockedPageIndex]) {
                    SetupPage.TelegramAuth -> Res.string.toast_connect_telegram_first
                    SetupPage.TelegramBot -> Res.string.toast_connect_telegram_bot_first
                    else -> Res.string.toast_grant_permission_first
                }
                platformController.showToast(getString(messageRes))
                return@LaunchedEffect
            }
        }
        previousPageIndex = pagerState.currentPage

        if (pages[pagerState.currentPage] == SetupPage.TelegramBot) {
            setupViewModel.loadKnownTelegramBots()
        }
    }

    PlatformBackHandler(enabled = pagerState.currentPage > 0) {
        navigateToPage(pagerState.currentPage - 1)
    }

    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val measuredBottomBarPadding = with(LocalDensity.current) { bottomBarHeightPx.toDp() }
    val fallbackBottomBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 120.dp
    val bottomBarPadding = maxOf(measuredBottomBarPadding, fallbackBottomBarPadding)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val page = pages[pageIndex]
            val pageOffset = pagerState.currentPageOffsetFraction

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 1f - pageOffset.coerceIn(0f, 1f)
                        translationX = size.width * pageOffset
                    },
                contentAlignment = Alignment.Center
            ) {
                when (page) {
                    SetupPage.Welcome -> WelcomePage(
                        platformController = platformController,
                        bottomBarPadding = bottomBarPadding
                    )
                    SetupPage.MediaPermission -> MediaPermissionPage(
                        uiState = uiState,
                        platformController = platformController,
                        platformState = platformState,
                        bottomBarPadding = bottomBarPadding
                    )
                    SetupPage.NotificationsPermission -> NotificationsPermissionPage(
                        uiState = uiState,
                        platformController = platformController,
                        platformState = platformState,
                        bottomBarPadding = bottomBarPadding
                    )
                    SetupPage.TelegramAuth -> SetupTelegramAuthPage(
                        uiState = uiState,
                        defaultCountryIso = platformController.defaultCountryIso(),
                        bottomBarPadding = bottomBarPadding,
                        onApiIdChanged = setupViewModel::onTelegramApiIdChanged,
                        onApiHashChanged = setupViewModel::onTelegramApiHashChanged,
                        onSubmitApiCredentials = setupViewModel::submitTelegramApiCredentials,
                        onPhoneChanged = setupViewModel::onTelegramPhoneChanged,
                        onSubmitPhone = setupViewModel::submitTelegramPhoneNumber,
                        onCodeChanged = setupViewModel::onTelegramCodeChanged,
                        onSubmitCode = setupViewModel::submitTelegramCode,
                        onResendCode = setupViewModel::resendTelegramCode,
                        onPasswordChanged = setupViewModel::onTelegramPasswordChanged,
                        onSubmitPassword = setupViewModel::submitTelegramPassword,
                        onEditPhone = setupViewModel::enableTelegramPhoneEditMode,
                        onLogout = setupViewModel::logoutTelegram,
                        onRetryInit = setupViewModel::retryTelegramInitialization,
                        onDismissError = setupViewModel::clearTelegramError
                    )
                    SetupPage.TelegramBot -> SetupTelegramBotPage(
                        botState = uiState.telegramBot,
                        currentUser = uiState.telegramUser,
                        bottomBarPadding = bottomBarPadding,
                        onShowMessage = platformController::showToast,
                        onSearchQueryChanged = setupViewModel::onBotSearchQueryChanged,
                        onSearchAndConnect = setupViewModel::searchAndConnectTelegramBot,
                        onConnectBot = setupViewModel::connectTelegramBot,
                        onRetryConnect = setupViewModel::retryLastTelegramBot,
                        onRefreshKnownBots = setupViewModel::loadKnownTelegramBots,
                        onStartSwitchBot = setupViewModel::startSwitchTelegramBot,
                        onCancelSwitchBot = setupViewModel::cancelSwitchTelegramBot,
                        onDisconnectBot = setupViewModel::disconnectTelegramBot
                    )
                    SetupPage.BackupRestore -> BackupRestorePage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding,
                        onImportClicked = { launchBackupPicker() },
                        onSkip = {
                            setupViewModel.clearRestorePlan()
                            selectedBackupUri = null
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.ThemeSelection -> Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(bottom = bottomBarPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        ThemeSelectionPage(
                            uiState = uiState,
                            onModeSelected = setupViewModel::setAppThemeMode
                        )
                    }
                    SetupPage.AlarmsPermission -> AlarmsPermissionPage(
                        uiState = uiState,
                        platformController = platformController,
                        platformState = platformState,
                        bottomBarPadding = bottomBarPadding,
                        onSkip = {
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.BatteryOptimization -> BatteryOptimizationPage(
                        platformController = platformController,
                        platformState = platformState,
                        bottomBarPadding = bottomBarPadding,
                        onSkip = {
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.Finish -> FinishPage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding
                    )
                }
            }
        }

        SetupBottomBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { bottomBarHeightPx = it.height },
            pagerState = pagerState,
            isNextButtonEnabled = isNextButtonEnabled,
            isFinishButtonEnabled = uiState.allSetupGatesSatisfied && platformState.hasAllRequiredPermissions,
            onNextClicked = {
                val page = pages[pagerState.currentPage]
                if (isPermissionGateSatisfied(page, uiState, platformState)) {
                    navigateToPage(pagerState.currentPage + 1)
                } else {
                    platformController.refreshPermissions()
                    setupViewModel.checkPermissions()
                    scope.launch {
                        val messageRes = when (page) {
                            SetupPage.TelegramAuth -> Res.string.toast_connect_telegram_first
                            SetupPage.TelegramBot -> Res.string.toast_connect_telegram_bot_first
                            else -> Res.string.toast_grant_permission_first
                        }
                        platformController.showToast(getString(messageRes))
                    }
                }
            },
            onFinishClicked = {
                platformController.refreshPermissions()
                val latestPlatform = platformController.state.value
                when {
                    !latestPlatform.hasAllRequiredPermissions -> {
                        setupViewModel.checkPermissions()
                        scope.launch {
                            platformController.showToast(getString(Res.string.toast_grant_all_permissions))
                        }
                    }
                    !uiState.telegramAuthenticated -> {
                        scope.launch {
                            platformController.showToast(getString(Res.string.toast_connect_telegram_first))
                        }
                    }
                    !uiState.telegramBotConfigured -> {
                        scope.launch {
                            platformController.showToast(getString(Res.string.toast_connect_telegram_bot_first))
                        }
                    }
                    else -> {
                        setupViewModel.setSetupComplete()
                        onSetupComplete()
                    }
                }
            }
        )
    }

    val restorePlan = uiState.restorePlan
    if (restorePlan != null && selectedBackupUri != null) {
        BackupModuleSelectionDialog(
            plan = restorePlan,
            inProgress = uiState.isRestoringBackup,
            onDismiss = {
                setupViewModel.clearRestorePlan()
                selectedBackupUri = null
            },
            onBack = {
                setupViewModel.clearRestorePlan()
                selectedBackupUri = null
            },
            onSelectionChanged = setupViewModel::updateRestorePlanSelection,
            onConfirm = {
                val uri = selectedBackupUri ?: return@BackupModuleSelectionDialog
                selectedBackupUri = null
                setupViewModel.restoreFromPlan(uri)
            }
        )
    }
}

sealed interface SetupPage {
    data object Welcome : SetupPage
    data object MediaPermission : SetupPage
    data object BackupRestore : SetupPage
    data object ThemeSelection : SetupPage
    data object NotificationsPermission : SetupPage
    data object TelegramAuth : SetupPage
    data object TelegramBot : SetupPage
    data object AlarmsPermission : SetupPage
    data object BatteryOptimization : SetupPage
    data object Finish : SetupPage
}

private fun buildSetupPages(platformState: SetupPlatformPermissionsState): List<SetupPage> {
    val pages = mutableListOf<SetupPage>(SetupPage.Welcome)

    if (platformState.isAndroidRuntime) {
        pages += SetupPage.MediaPermission
    }
    if (platformState.hasNotificationsStep) {
        pages += SetupPage.NotificationsPermission
    }

    pages += SetupPage.TelegramAuth
    pages += SetupPage.TelegramBot
    pages += SetupPage.BackupRestore
    pages += SetupPage.ThemeSelection

    if (platformState.hasAlarmsStep) {
        pages += SetupPage.AlarmsPermission
    }
    if (platformState.hasBatteryOptimizationStep) {
        pages += SetupPage.BatteryOptimization
    }

    pages += SetupPage.Finish
    return pages
}

private fun firstBlockedForwardPageIndex(
    pages: List<SetupPage>,
    fromPageIndex: Int,
    toPageIndex: Int,
    uiState: SetupUiState,
    platformState: SetupPlatformPermissionsState
): Int? {
    if (toPageIndex <= fromPageIndex) return null
    return (fromPageIndex until toPageIndex).firstOrNull { pageIndex ->
        !isPermissionGateSatisfied(pages[pageIndex], uiState, platformState)
    }
}

private fun isPermissionGateSatisfied(
    page: SetupPage,
    uiState: SetupUiState,
    platformState: SetupPlatformPermissionsState
): Boolean {
    return when (page) {
        SetupPage.MediaPermission ->
            uiState.mediaPermissionGranted || platformState.videoPermissionGranted
        SetupPage.NotificationsPermission ->
            uiState.notificationsPermissionGranted ||
                !platformState.hasNotificationsStep ||
                platformState.notificationsPermissionGranted
        SetupPage.TelegramAuth -> uiState.telegramAuthenticated
        SetupPage.TelegramBot -> uiState.telegramBotConfigured
        else -> true
    }
}

@Composable
fun WelcomePage(
    platformController: SetupPlatformController,
    bottomBarPadding: Dp = 128.dp
) {
    val expTitleTypography = ExpTitleTypography
    val roundedSans = RoundedSans
    val colorOverrides = listOf(
        LottieColorOverride(
            layerPattern = ".primaryContainer",
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
        ),
        LottieColorOverride(
            layerPattern = ".onSecondary",
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.68f)
        ),
        LottieColorOverride(
            layerPattern = ".surfaceContainer",
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    )
    val scrimSurface = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(modifier = Modifier.fillMaxSize()) {
        MultiboxLottieAnimation(
            assetFileName = "setup_welcome_bg.json",
            contentScale = ContentScale.Crop,
            colorOverrides = colorOverrides,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.75f to scrimSurface.copy(alpha = 0.52f),
                        1.0f to scrimSurface.copy(alpha = 0.90f)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = bottomBarPadding + 16.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.setup_welcome_prefix).trim(),
                        style = expTitleTypography.displayLarge.copy(
                            fontSize = 36.sp,
                            lineHeight = 1.1.em
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = platformController.appDisplayName,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = roundedSans,
                            fontSize = 46.sp,
                            color = MaterialTheme.colorScheme.primary,
                            lineHeight = 1.1.em
                        )
                    )
                }

                SetupLanguagePill(platformController = platformController)
            }
        }
    }
}

@Composable
private fun SetupLanguagePill(platformController: SetupPlatformController) {
    var showLanguageSheet by remember { mutableStateOf(false) }
    val currentLanguageTag = remember(platformController) { platformController.currentLanguageTag() }
    val currentLanguage = remember(currentLanguageTag) {
        AppLanguage.entries.firstOrNull { it.tag == currentLanguageTag } ?: AppLanguage.SYSTEM
    }
    val languageLabel = stringResource(Res.string.setcat_app_language_label)
    val currentLanguageName = stringResource(currentLanguage.languageStringResource())

    Surface(
        onClick = { showLanguageSheet = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.semantics {
            contentDescription = languageLabel
            stateDescription = currentLanguageName
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.Language,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = currentLanguageName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showLanguageSheet) {
        val languageOptions = rememberLanguageOptionsMap()
        OptionSelectionSheet(
            title = languageLabel,
            options = languageOptions,
            selectedKey = currentLanguageTag,
            onSelect = { tag ->
                showLanguageSheet = false
                if (tag != currentLanguageTag) {
                    platformController.applyLanguageTag(tag)
                }
            },
            onDismiss = { showLanguageSheet = false }
        )
    }
}

@Composable
fun MediaPermissionPage(
    uiState: SetupUiState,
    platformController: SetupPlatformController,
    platformState: SetupPlatformPermissionsState,
    bottomBarPadding: Dp = 128.dp
) {
    val roundedSans = RoundedSans
    val videoGranted = uiState.mediaPermissionGranted || platformState.videoPermissionGranted
    val videoBlocked = !videoGranted && platformState.videoBlocked
    val isAllGranted = videoGranted
    val isAnyPermanentlyDenied = videoBlocked
    val isSoftDenied = platformState.hasRequestedMediaOnce && !isAllGranted && !isAnyPermanentlyDenied

    val colorOverrides = listOf(
        LottieColorOverride(
            layerPattern = ".secondaryContainer",
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
        ),
        LottieColorOverride(
            layerPattern = ".onSecondaryContainer",
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.50f)
        ),
        LottieColorOverride(
            layerPattern = ".primary",
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        )
    )
    val canvasColor = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(modifier = Modifier.fillMaxSize()) {
        MultiboxLottieAnimation(
            assetFileName = "setup_media_bg.json",
            contentScale = ContentScale.Crop,
            colorOverrides = colorOverrides,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .align(Alignment.TopCenter)
                .alpha(0.55f)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.28f to canvasColor.copy(alpha = 0.25f),
                        0.50f to canvasColor.copy(alpha = 0.88f),
                        0.65f to canvasColor,
                        1.0f to canvasColor
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.Center)
                .statusBarsPadding()
                .padding(bottom = bottomBarPadding)
        ) {
            val isCompactHeight = maxHeight < 620.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 14.dp else 20.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(Res.string.setup_permission_media_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = roundedSans,
                        fontSize = if (isCompactHeight) 28.sp else 32.sp,
                        lineHeight = 1.12.em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(Res.string.setup_permission_media_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 22.dp))

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    MediaAccessCardRow(
                        icon = MaterialSymbols.Movie,
                        title = stringResource(Res.string.setup_media_video_title),
                        subtitle = stringResource(Res.string.setup_media_video_subtitle),
                        shape = RoundedCornerShape(24.dp),
                        granted = videoGranted,
                        blocked = videoBlocked,
                        onClick = if (videoGranted) {
                            null
                        } else {
                            {
                                if (videoBlocked) {
                                    platformController.openAppPermissionSettings()
                                } else {
                                    platformController.requestMediaPermissions(onlyVideo = true)
                                }
                            }
                        }
                    )
                }

                AnimatedVisibility(visible = isSoftDenied || isAnyPermanentlyDenied) {
                    Surface(
                        color = if (isAnyPermanentlyDenied) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isAnyPermanentlyDenied) {
                                    Res.string.setup_media_blocked_hint
                                } else {
                                    Res.string.setup_media_rationale_hint
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAnyPermanentlyDenied) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

                Button(
                    onClick = {
                        if (!isAllGranted) {
                            if (isAnyPermanentlyDenied) {
                                platformController.openAppPermissionSettings()
                            } else {
                                platformController.requestMediaPermissions(onlyVideo = true)
                            }
                        }
                    },
                    enabled = !isAllGranted,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    AnimatedContent(
                        targetState = when {
                            isAllGranted -> 2
                            isAnyPermanentlyDenied -> 1
                            else -> 0
                        },
                        label = "MediaPrimaryCta"
                    ) { state ->
                        when (state) {
                            2 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SymbolIcon(symbol = MaterialSymbols.Check, contentDescription = null)
                                Text(
                                    text = stringResource(Res.string.setup_media_all_allowed),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            1 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SymbolIcon(symbol = MaterialSymbols.Settings, contentDescription = null)
                                Text(
                                    text = stringResource(Res.string.setup_media_open_settings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            else -> Text(
                                text = stringResource(Res.string.setup_media_allow_cta),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaAccessCardRow(
    icon: MaterialSymbol,
    title: String,
    subtitle: String,
    shape: Shape,
    granted: Boolean,
    blocked: Boolean,
    onClick: (() -> Unit)?
) {
    val containerColor by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220),
        label = "MediaRowColor"
    )
    val iconBgColor by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(220),
        label = "MediaRowIconBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(220),
        label = "MediaRowIconTint"
    )

    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = CircleShape,
                color = when {
                    granted -> MaterialTheme.colorScheme.primary
                    blocked -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (granted) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = when {
                            granted -> stringResource(Res.string.setup_media_row_allowed)
                            blocked -> stringResource(Res.string.setup_media_open_settings)
                            else -> stringResource(Res.string.setup_media_row_allow)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            granted -> MaterialTheme.colorScheme.onPrimary
                            blocked -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupFeatureCardRow(
    icon: MaterialSymbol,
    title: String,
    subtitle: String,
    iconContainerColor: Color,
    iconTint: Color,
    shape: Shape,
    badgeText: String? = null
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                SymbolIcon(
                    symbol = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (badgeText != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsPermissionPage(
    uiState: SetupUiState,
    platformController: SetupPlatformController,
    platformState: SetupPlatformPermissionsState,
    bottomBarPadding: Dp = 128.dp
) {
    if (!platformState.hasNotificationsStep) return

    val roundedSans = RoundedSans
    val isGranted = uiState.notificationsPermissionGranted || platformState.notificationsPermissionGranted
    val isBlocked = !isGranted && platformState.notificationsBlocked
    val isSoftDenied = platformState.hasRequestedNotificationsOnce && !isGranted && !isBlocked
    val liveTime by platformController.currentTimeLabel.collectAsStateWithLifecycle()

    val colorOverrides = listOf(
        LottieColorOverride(
            layerPattern = ".primaryContainer",
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        LottieColorOverride(
            layerPattern = "primaryContainer",
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        LottieColorOverride(
            layerPattern = ".onPrimaryContainer",
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        ),
        LottieColorOverride(
            layerPattern = "onPrimaryContainer",
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        ),
        LottieColorOverride(
            layerPattern = ".primary",
            color = MaterialTheme.colorScheme.primary
        ),
        LottieColorOverride(
            layerPattern = "primary",
            color = MaterialTheme.colorScheme.primary
        ),
        LottieColorOverride(
            layerPattern = "Vector",
            color = MaterialTheme.colorScheme.primaryContainer
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(bottom = bottomBarPadding)
    ) {
        val isCompactHeight = maxHeight < 620.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 14.dp else 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isCompactHeight) 6.dp else 14.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = liveTime,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = roundedSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactHeight) 42.sp else 50.sp,
                        lineHeight = 1.05.em,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))
                MultiboxLottieAnimation(
                    assetFileName = "setup_notifications_hero.json",
                    contentScale = ContentScale.FillBounds,
                    colorOverrides = colorOverrides,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(337f / 128f)
                        .clipToBounds()
                        .alpha(0.95f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isCompactHeight) 18.dp else 24.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(Res.string.setup_permission_notifications_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = roundedSans,
                        fontSize = if (isCompactHeight) 28.sp else 32.sp,
                        lineHeight = 1.12.em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(Res.string.setup_permission_notifications_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 22.dp))

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SetupFeatureCardRow(
                        icon = MaterialSymbols.PlayCircle,
                        title = stringResource(Res.string.setup_notif_playback_title),
                        subtitle = stringResource(Res.string.setup_notif_playback_subtitle),
                        iconContainerColor = if (isGranted) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        },
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp
                        )
                    )
                    SetupFeatureCardRow(
                        icon = MaterialSymbols.CloudDownload,
                        title = stringResource(Res.string.setup_notif_downloads_title),
                        subtitle = stringResource(Res.string.setup_notif_downloads_subtitle),
                        iconContainerColor = if (isGranted) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        },
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(
                            topStart = 6.dp,
                            topEnd = 6.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp
                        )
                    )
                }

                AnimatedVisibility(visible = isSoftDenied || isBlocked) {
                    Surface(
                        color = if (isBlocked) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isBlocked) {
                                    Res.string.setup_notif_blocked_hint
                                } else {
                                    Res.string.setup_notif_rationale_hint
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isBlocked) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

                Button(
                    onClick = {
                        if (!isGranted) {
                            if (isBlocked) {
                                platformController.openAppNotificationSettings()
                            } else {
                                platformController.requestNotificationPermission()
                            }
                        }
                    },
                    enabled = !isGranted,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    AnimatedContent(
                        targetState = when {
                            isGranted -> 2
                            isBlocked -> 1
                            else -> 0
                        },
                        label = "NotifPrimaryCta"
                    ) { state ->
                        when (state) {
                            2 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SymbolIcon(symbol = MaterialSymbols.Check, contentDescription = null)
                                Text(
                                    text = stringResource(Res.string.setup_notif_enabled_cta),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            1 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SymbolIcon(symbol = MaterialSymbols.Settings, contentDescription = null)
                                Text(
                                    text = stringResource(Res.string.setup_notif_open_settings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            else -> Text(
                                text = stringResource(Res.string.setup_notif_allow_cta),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupExpressivePageShell(
    heroLottieFile: String,
    title: String,
    subtitle: String,
    bottomBarPadding: Dp = 128.dp,
    content: @Composable (isCompactHeight: Boolean) -> Unit
) {
    val roundedSans = RoundedSans
    val colorOverrides = listOf(
        LottieColorOverride(
            layerPattern = ".secondaryContainer",
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        LottieColorOverride(
            layerPattern = ".primaryContainer",
            color = MaterialTheme.colorScheme.primaryContainer
        ),
        LottieColorOverride(
            layerPattern = ".onPrimaryContainer",
            color = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        LottieColorOverride(
            layerPattern = ".primary",
            color = MaterialTheme.colorScheme.primary
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(bottom = bottomBarPadding)
    ) {
        val isCompactHeight = maxHeight < 620.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 14.dp else 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isCompactHeight) 4.dp else 10.dp),
                contentAlignment = Alignment.Center
            ) {
                MultiboxLottieAnimation(
                    assetFileName = heroLottieFile,
                    contentScale = ContentScale.Fit,
                    colorOverrides = colorOverrides,
                    modifier = Modifier.size(if (isCompactHeight) 144.dp else 188.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isCompactHeight) 14.dp else 20.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = roundedSans,
                        fontSize = if (isCompactHeight) 28.sp else 32.sp,
                        lineHeight = 1.12.em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 22.dp))

                content(isCompactHeight)
            }
        }
    }
}

@Composable
fun AlarmsPermissionPage(
    uiState: SetupUiState,
    platformController: SetupPlatformController,
    platformState: SetupPlatformPermissionsState,
    bottomBarPadding: Dp = 128.dp,
    onSkip: () -> Unit
) {
    if (!platformState.hasAlarmsStep) return

    val isGranted = uiState.alarmsPermissionGranted || platformState.alarmsPermissionGranted

    SetupExpressivePageShell(
        heroLottieFile = "setup_alarms_bg.json",
        title = stringResource(Res.string.setup_permission_alarms_title),
        subtitle = stringResource(Res.string.setup_permission_alarms_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = MaterialSymbols.Bedtime,
                title = stringResource(Res.string.setup_alarms_timer_title),
                subtitle = stringResource(Res.string.setup_alarms_timer_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                    alpha = if (isGranted) 1f else 0.68f
                ),
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
            )
            SetupFeatureCardRow(
                icon = MaterialSymbols.Schedule,
                title = stringResource(Res.string.setup_alarms_schedule_title),
                subtitle = stringResource(Res.string.setup_alarms_schedule_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(
                    alpha = if (isGranted) 1f else 0.72f
                ),
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp
                )
            )
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    if (!isGranted) {
                        platformController.requestExactAlarmPermission()
                    }
                },
                enabled = !isGranted,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                AnimatedContent(targetState = isGranted, label = "AlarmsGrantCta") { granted ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (granted) {
                            SymbolIcon(symbol = MaterialSymbols.Check, contentDescription = null)
                        }
                        Text(
                            text = stringResource(
                                if (granted) Res.string.setup_alarms_allowed_cta
                                else Res.string.setup_alarms_allow_cta
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!isGranted) {
                TextButton(
                    onClick = onSkip,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.skip_for_now),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun BatteryOptimizationPage(
    platformController: SetupPlatformController,
    platformState: SetupPlatformPermissionsState,
    bottomBarPadding: Dp = 128.dp,
    onSkip: () -> Unit
) {
    if (!platformState.hasBatteryOptimizationStep) return

    val scope = rememberCoroutineScope()
    val isIgnoringOptimizations = platformState.batteryOptimizationIgnored

    SetupExpressivePageShell(
        heroLottieFile = "setup_battery_bg.json",
        title = stringResource(Res.string.setup_battery_optimization_title),
        subtitle = stringResource(Res.string.setup_battery_optimization_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = MaterialSymbols.Bolt,
                title = stringResource(Res.string.setup_battery_playback_title),
                subtitle = stringResource(Res.string.setup_battery_playback_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                    alpha = if (isIgnoringOptimizations) 1f else 0.68f
                ),
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
            )
            SetupFeatureCardRow(
                icon = MaterialSymbols.CloudDownload,
                title = stringResource(Res.string.setup_battery_sync_title),
                subtitle = stringResource(Res.string.setup_battery_sync_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(
                    alpha = if (isIgnoringOptimizations) 1f else 0.72f
                ),
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp
                )
            )
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    if (!isIgnoringOptimizations &&
                        !platformController.requestIgnoreBatteryOptimizations() &&
                        !platformController.openBatteryOptimizationSettingsFallback()
                    ) {
                        scope.launch {
                            platformController.showToast(
                                getString(Res.string.setcat_toast_battery_settings_unavailable)
                            )
                        }
                    }
                },
                enabled = !isIgnoringOptimizations,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                AnimatedContent(targetState = isIgnoringOptimizations, label = "BatteryGrantCta") { unrestricted ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (unrestricted) {
                            SymbolIcon(symbol = MaterialSymbols.Check, contentDescription = null)
                        }
                        Text(
                            text = stringResource(
                                if (unrestricted) Res.string.setup_battery_unrestricted_cta
                                else Res.string.setup_disable_battery_optimization
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!isIgnoringOptimizations) {
                TextButton(
                    onClick = onSkip,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.skip_for_now),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackupRestorePage(
    uiState: SetupUiState,
    bottomBarPadding: Dp = 128.dp,
    onImportClicked: () -> Unit,
    onSkip: () -> Unit
) {
    val isBusy = uiState.isInspectingBackup || uiState.isRestoringBackup
    val progress = uiState.backupTransferProgress

    SetupExpressivePageShell(
        heroLottieFile = "setup_backup_bg.json",
        title = stringResource(Res.string.setup_backup_have_title),
        subtitle = stringResource(Res.string.setup_backup_have_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = MaterialSymbols.Bookmark,
                title = stringResource(Res.string.setup_backup_library_title),
                subtitle = stringResource(Res.string.setup_backup_library_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
            )
            SetupFeatureCardRow(
                icon = MaterialSymbols.Settings,
                title = stringResource(Res.string.setup_backup_prefs_title),
                subtitle = stringResource(Res.string.setup_backup_prefs_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp
                )
            )
        }

        AnimatedVisibility(
            visible = uiState.isInspectingBackup || progress != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.isInspectingBackup && progress == null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LoadingIndicator(modifier = Modifier.size(20.dp))
                            Text(
                                text = stringResource(Res.string.setup_checking_backup),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (progress != null) {
                        Text(
                            text = progress.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = progress.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearWavyProgressIndicator(
                            progress = { progress.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 18.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onImportClicked,
                enabled = !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                SymbolIcon(
                    symbol = MaterialSymbols.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        uiState.isInspectingBackup -> stringResource(Res.string.setup_inspecting_backup)
                        uiState.isRestoringBackup -> stringResource(Res.string.setup_restoring_backup)
                        else -> stringResource(Res.string.setup_import_backup)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            TextButton(
                onClick = onSkip,
                enabled = !uiState.isRestoringBackup,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            ) {
                Text(
                    text = stringResource(Res.string.skip_not_now),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class ThemeOptionItem(
    val mode: String,
    val title: String,
    val description: String,
    val icon: MaterialSymbol,
    val recommended: Boolean = false
)

@OptIn(ExperimentalAnimationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelectionPage(
    uiState: SetupUiState,
    onModeSelected: (String) -> Unit
) {
    val roundedSans = RoundedSans
    val themeOptions = listOf(
        ThemeOptionItem(
            mode = AppThemeMode.DARK,
            title = stringResource(Res.string.setup_theme_dark_title),
            description = stringResource(Res.string.setup_theme_dark_description),
            icon = MaterialSymbols.DarkMode,
            recommended = true
        ),
        ThemeOptionItem(
            mode = AppThemeMode.LIGHT,
            title = stringResource(Res.string.setup_theme_light_title),
            description = stringResource(Res.string.setup_theme_light_description),
            icon = MaterialSymbols.LightMode
        ),
        ThemeOptionItem(
            mode = AppThemeMode.FOLLOW_SYSTEM,
            title = stringResource(Res.string.setup_theme_follow_title),
            description = stringResource(Res.string.setup_theme_follow_description),
            icon = MaterialSymbols.PhoneAndroid
        )
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.setup_theme_title),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = roundedSans,
                    fontSize = 32.sp
                ),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.setup_theme_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
        ) {
            themeOptions.forEach { option ->
                ThemeModeOptionCard(
                    option = option,
                    selected = uiState.appThemeMode == option.mode,
                    onClick = { onModeSelected(option.mode) }
                )
            }

            Text(
                text = stringResource(Res.string.setup_theme_footer),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeModeOptionCard(
    option: ThemeOptionItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    SymbolIcon(
                        symbol = option.icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (option.recommended) {
                    Surface(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.setup_recommended),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Text(
                    text = option.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                shape = CircleShape
            ) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FinishPage(
    uiState: SetupUiState = SetupUiState(),
    bottomBarPadding: Dp = 128.dp
) {
    SetupExpressivePageShell(
        heroLottieFile = "setup_finish_bg.json",
        title = stringResource(Res.string.setup_all_set_title),
        subtitle = stringResource(Res.string.setup_all_set_body),
        bottomBarPadding = bottomBarPadding
    ) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = MaterialSymbols.DoneAll,
                title = stringResource(Res.string.setup_finish_media_title),
                subtitle = stringResource(Res.string.setup_finish_media_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp
                )
            )
            SetupFeatureCardRow(
                icon = MaterialSymbols.CheckCircle,
                title = stringResource(Res.string.setup_finish_telegram_title),
                subtitle = if (uiState.telegramAuthenticated) {
                    stringResource(
                        Res.string.setup_finish_telegram_connected,
                        uiState.telegramUser?.displayName ?: stringResource(Res.string.setup_finish_telegram_default)
                    )
                } else {
                    stringResource(Res.string.setup_finish_telegram_skipped)
                },
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp
                )
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(Res.string.setup_finish_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalAnimationApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SetupBottomBar(
    modifier: Modifier = Modifier,
    pagerState: PagerState,
    onNextClicked: () -> Unit,
    onFinishClicked: () -> Unit,
    isNextButtonEnabled: Boolean,
    isFinishButtonEnabled: Boolean
) {
    val morphAnimationSpec = tween<Float>(durationMillis = 600, easing = FastOutSlowInEasing)
    val rotationAnimationSpec = tween<Float>(durationMillis = 900, easing = FastOutSlowInEasing)

    val targetShapeValues = when (pagerState.currentPage % 3) {
        0 -> listOf(50f, 50f, 50f, 50f)
        1 -> listOf(26f, 26f, 26f, 26f)
        else -> listOf(18f, 50f, 18f, 50f)
    }

    val animatedTopStart by animateFloatAsState(targetShapeValues[0], morphAnimationSpec, label = "TopStart")
    val animatedTopEnd by animateFloatAsState(targetShapeValues[1], morphAnimationSpec, label = "TopEnd")
    val animatedBottomStart by animateFloatAsState(targetShapeValues[2], morphAnimationSpec, label = "BottomStart")
    val animatedBottomEnd by animateFloatAsState(targetShapeValues[3], morphAnimationSpec, label = "BottomEnd")

    val animatedRotation by animateFloatAsState(
        targetValue = pagerState.currentPage * 360f,
        animationSpec = rotationAnimationSpec,
        label = "Rotation"
    )

    Surface(
        modifier = modifier,
        color = Color.Transparent,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = pagerState.currentPage,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 16.dp),
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInVertically { height -> height } + fadeIn())
                                .togetherWith(slideOutVertically { height -> -height } + fadeOut())
                        } else {
                            (slideInVertically { height -> -height } + fadeIn())
                                .togetherWith(slideOutVertically { height -> height } + fadeOut())
                        }.using(SizeTransform(clip = false))
                    },
                    label = "StepTextAnimation"
                ) { targetPage ->
                    if (targetPage == 0) {
                        Text(
                            text = stringResource(Res.string.setup_lets_go),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = stringResource(
                                Res.string.setup_step_format,
                                targetPage,
                                pagerState.pageCount - 1
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val isLastPage = pagerState.currentPage == pagerState.pageCount - 1
                val isPrimaryButtonEnabled = if (isLastPage) isFinishButtonEnabled else isNextButtonEnabled
                val containerColor = if (!isPrimaryButtonEnabled) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val contentColor = if (!isPrimaryButtonEnabled) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }

                MediumExtendedFloatingActionButton(
                    onClick = if (isLastPage) onFinishClicked else onNextClicked,
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTL = animatedTopStart.toInt().dp,
                        smoothnessAsPercentTR = 60,
                        cornerRadiusTR = animatedTopEnd.toInt().dp,
                        smoothnessAsPercentTL = 60,
                        cornerRadiusBL = animatedBottomStart.toInt().dp,
                        smoothnessAsPercentBL = 60,
                        cornerRadiusBR = animatedBottomEnd.toInt().dp,
                        smoothnessAsPercentBR = 60
                    ),
                    elevation = FloatingActionButtonDefaults.elevation(0.dp),
                    containerColor = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier
                        .rotate(animatedRotation)
                        .padding(end = 0.dp)
                ) {
                    AnimatedContent(
                        modifier = Modifier.rotate(-animatedRotation),
                        targetState = pagerState.currentPage < pagerState.pageCount - 1,
                        transitionSpec = {
                            ContentTransform(
                                targetContentEnter = fadeIn(animationSpec = tween(220, delayMillis = 90)) +
                                    scaleIn(initialScale = 0.9f, animationSpec = tween(220, delayMillis = 90)),
                                initialContentExit = fadeOut(animationSpec = tween(90)) +
                                    scaleOut(targetScale = 0.9f, animationSpec = tween(90))
                            ).using(SizeTransform(clip = false))
                        },
                        label = "AnimatedFabIcon"
                    ) { isNextPage ->
                        if (isNextPage) {
                            SymbolIcon(
                                symbol = MaterialSymbols.ArrowBack,
                                contentDescription = stringResource(Res.string.cd_next_step),
                                modifier = Modifier.graphicsLayer { scaleX = -1f }
                            )
                        } else if (isFinishButtonEnabled) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Check,
                                contentDescription = stringResource(Res.string.cd_finish)
                            )
                        } else {
                            SymbolIcon(
                                symbol = MaterialSymbols.Close,
                                contentDescription = stringResource(Res.string.cd_close)
                            )
                        }
                    }
                }
            }
        }
    }
}
