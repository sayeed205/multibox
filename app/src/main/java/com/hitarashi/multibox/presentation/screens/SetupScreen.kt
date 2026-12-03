
package com.hitarashi.multibox.presentation.screens

import com.hitarashi.multibox.presentation.components.SetupTelegramBotPage
import com.hitarashi.multibox.ui.theme.rememberDisplayFont

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator

import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.presentation.components.PermissionIconCollage
import com.hitarashi.multibox.presentation.components.BackupModuleSelectionDialog
import com.hitarashi.multibox.presentation.components.SetupTelegramAuthPage
import com.hitarashi.multibox.presentation.components.FileExplorerDialog
import com.hitarashi.multibox.presentation.viewmodel.DirectoryEntry
import com.hitarashi.multibox.presentation.viewmodel.SetupEvent
import com.hitarashi.multibox.presentation.viewmodel.SetupUiState
import com.hitarashi.multibox.presentation.viewmodel.SetupViewModel
import com.hitarashi.multibox.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.ui.theme.RoundedSans
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.hitarashi.multibox.utils.AppLocaleManager
import com.hitarashi.multibox.utils.StorageInfo
import com.hitarashi.multibox.utils.isIgnoringBatteryOptimizations
import com.hitarashi.multibox.utils.openBatteryOptimizationSettings
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalPermissionsApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SetupScreen(
    setupViewModel: SetupViewModel = hiltViewModel(),
    onSetupComplete: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val uiState by setupViewModel.uiState.collectAsStateWithLifecycle()
    val currentPath by setupViewModel.currentPath.collectAsStateWithLifecycle()
    val directoryChildren by setupViewModel.currentDirectoryChildren.collectAsStateWithLifecycle()
    val availableStorages by setupViewModel.availableStorages.collectAsStateWithLifecycle()
    val selectedStorageIndex by setupViewModel.selectedStorageIndex.collectAsStateWithLifecycle()
    val isExplorerPriming by setupViewModel.isExplorerPriming.collectAsStateWithLifecycle()
    val isExplorerReady by setupViewModel.isExplorerReady.collectAsStateWithLifecycle()
    val isCurrentDirectoryResolved by setupViewModel.isCurrentDirectoryResolved.collectAsStateWithLifecycle()
    var selectedBackupUri by remember { mutableStateOf<Uri?>(null) }
    
    var showCornerRadiusOverlay by remember { mutableStateOf(false) }
    val backupPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedBackupUri = uri
        if (uri != null) {
            setupViewModel.inspectBackupFile(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                setupViewModel.checkPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pages = remember {
        buildSetupPages(Build.VERSION.SDK_INT)
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val currentPage = pages[pagerState.currentPage]
    val isNextButtonEnabled = isPermissionGateSatisfied(context, currentPage, uiState)
    var previousPageIndex by remember { mutableStateOf(0) }
    val navigateToPage: (Int) -> Unit = { targetPage ->
        scope.launch {
            val boundedPage = targetPage.coerceIn(0, pages.lastIndex)
            if (boundedPage != pagerState.currentPage) {
                pagerState.animateScrollToPage(boundedPage)
            }
        }
    }

    val directorySelectionPageIndex = remember(pages) { pages.indexOf(SetupPage.DirectorySelection) }
    val batteryOptimizationPageIndex = remember(pages) { pages.indexOf(SetupPage.BatteryOptimization) }
    val finishPageIndex = remember(pages) { pages.indexOf(SetupPage.Finish) }

    LaunchedEffect(setupViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            setupViewModel.events.collectLatest { event ->
                when (event) {
                    is SetupEvent.Message -> {
                        Toast.makeText(context, event.value, Toast.LENGTH_LONG).show()
                    }
                    is SetupEvent.RestoreCompleted -> {
                        Toast.makeText(context, event.message, Toast.LENGTH_LONG).show()
                        val targetPageIndex = when {
                            batteryOptimizationPageIndex >= 0 && !isIgnoringBatteryOptimizations(context) ->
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
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage > previousPageIndex) {
            val blockedPageIndex = firstBlockedForwardPageIndex(
                pages = pages,
                fromPageIndex = previousPageIndex,
                toPageIndex = pagerState.currentPage,
                context = context,
                uiState = uiState
            )
            if (blockedPageIndex != null) {
                setupViewModel.checkPermissions(context)
                pagerState.scrollToPage(blockedPageIndex)
                previousPageIndex = blockedPageIndex
                val messageRes = when (pages[blockedPageIndex]) {
                    SetupPage.TelegramAuth -> R.string.toast_connect_telegram_first
                    SetupPage.TelegramBot -> R.string.toast_connect_telegram_bot_first
                    else -> R.string.toast_grant_permission_first
                }
                Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_SHORT).show()
                return@LaunchedEffect
            }
        }
        previousPageIndex = pagerState.currentPage

        if (pages[pagerState.currentPage] == SetupPage.TelegramBot) {
            setupViewModel.loadKnownTelegramBots()
        }
        if (pagerState.currentPage == directorySelectionPageIndex) {
            setupViewModel.loadMusicDirectories()
        }
    }
    BackHandler {
        if (pagerState.currentPage > 0) {
            navigateToPage(pagerState.currentPage - 1)
        }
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
                    SetupPage.Welcome -> WelcomePage(bottomBarPadding = bottomBarPadding)
                    SetupPage.MediaPermission -> MediaPermissionPage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding,
                        onPermissionStateUpdated = { setupViewModel.checkPermissions(context) }
                    )
                    SetupPage.NotificationsPermission -> NotificationsPermissionPage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding,
                        onPermissionStateUpdated = { setupViewModel.checkPermissions(context) }
                    )
                    SetupPage.TelegramAuth -> SetupTelegramAuthPage(
                        uiState = uiState,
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
                        onImportClicked = { backupPickerLauncher.launch("*/*") },
                        onSkip = {
                            setupViewModel.clearRestorePlan()
                            selectedBackupUri = null
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.AlarmsPermission -> AlarmsPermissionPage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding,
                        onPermissionStateUpdated = { setupViewModel.checkPermissions(context) },
                        onSkip = {
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.BatteryOptimization -> BatteryOptimizationPage(
                        bottomBarPadding = bottomBarPadding,
                        onSkip = {
                            navigateToPage(pagerState.currentPage + 1)
                        }
                    )
                    SetupPage.Finish -> FinishPage(
                        uiState = uiState,
                        bottomBarPadding = bottomBarPadding
                    )
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(bottom = bottomBarPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            when (page) {
                                SetupPage.Welcome,
                                SetupPage.MediaPermission,
                                SetupPage.NotificationsPermission,
                                SetupPage.TelegramAuth,
                                SetupPage.TelegramBot,
                                SetupPage.BackupRestore,
                                SetupPage.AlarmsPermission,
                                SetupPage.BatteryOptimization,
                                SetupPage.Finish -> Unit
                            SetupPage.ThemeSelection -> ThemeSelectionPage(
                                uiState = uiState,
                                onModeSelected = setupViewModel::setAppThemeMode
                            )
                            // Kept in codebase while temporarily excluded from active setup pages.
                            SetupPage.DirectorySelection,
                            SetupPage.LibraryLayout,
                            SetupPage.NavBarLayout -> Unit
                            /*
                            SetupPage.DirectorySelection -> DirectorySelectionPage(
                                uiState = uiState,
                                currentPath = currentPath,
                                directoryChildren = directoryChildren,
                                availableStorages = availableStorages,
                                selectedStorageIndex = selectedStorageIndex,
                                isExplorerPriming = isExplorerPriming,
                                isExplorerReady = isExplorerReady,
                                isCurrentDirectoryResolved = isCurrentDirectoryResolved,
                                isAtRoot = setupViewModel.isAtRoot(),
                                explorerRoot = setupViewModel.explorerRoot(),
                                onOpenExplorer = setupViewModel::openExplorer,
                                onNavigateTo = setupViewModel::loadDirectory,
                                onNavigateUp = setupViewModel::navigateUp,
                                onRefresh = setupViewModel::refreshCurrentDirectory,
                                onPrimeExplorer = setupViewModel::primeExplorer,
                                onSkip = {
                                    navigateToPage(pagerState.currentPage + 1)
                                },
                                onToggleAllowed = setupViewModel::toggleDirectoryAllowed,
                                onSelectionFinished = setupViewModel::applyPendingDirectoryRuleChanges,
                                onStorageSelected = setupViewModel::selectStorage
                            )
                            SetupPage.LibraryLayout -> LibraryLayoutPage(
                                uiState = uiState,
                                onModeSelected = setupViewModel::setLibraryNavigationMode,
                                onSkip = {
                                    navigateToPage(pagerState.currentPage + 1)
                                }
                            )
                            SetupPage.NavBarLayout -> NavBarLayoutPage(
                                uiState = uiState,
                                onModeSelected = setupViewModel::setNavBarStyle,
                                onCustomizeRadius = { showCornerRadiusOverlay = true },
                                onSkip = {
                                    navigateToPage(pagerState.currentPage + 1)
                                }
                            )
                            */
                        }
                    }
                }
            }
        }
        }

        SetupBottomBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { bottomBarHeightPx = it.height },
            pagerState = pagerState,
            animated = (pagerState.currentPage != 0),
            isNextButtonEnabled = isNextButtonEnabled,
            isFinishButtonEnabled = uiState.allSetupGatesSatisfied,
            onNextClicked = {
                val page = pages[pagerState.currentPage]
                if (isPermissionGateSatisfied(context, page, uiState)) {
                    navigateToPage(pagerState.currentPage + 1)
                } else {
                    setupViewModel.checkPermissions(context)
                    val messageRes = when (page) {
                        SetupPage.TelegramAuth -> R.string.toast_connect_telegram_first
                        SetupPage.TelegramBot -> R.string.toast_connect_telegram_bot_first
                        else -> R.string.toast_grant_permission_first
                    }
                    Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_SHORT).show()
                }
            },
            onFinishClicked = {
                when {
                    !allRequiredPermissionsGrantedNow(context) -> {
                        setupViewModel.checkPermissions(context)
                        Toast.makeText(context, context.getString(R.string.toast_grant_all_permissions), Toast.LENGTH_SHORT).show()
                    }
                    !uiState.telegramAuthenticated -> {
                        Toast.makeText(context, context.getString(R.string.toast_connect_telegram_first), Toast.LENGTH_SHORT).show()
                    }
                    !uiState.telegramBotConfigured -> {
                        Toast.makeText(context, context.getString(R.string.toast_connect_telegram_bot_first), Toast.LENGTH_SHORT).show()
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

    AnimatedVisibility(
        visible = showCornerRadiusOverlay,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        BackHandler {
            showCornerRadiusOverlay = false
        }
        NavBarCornerRadiusContent(
            initialRadius = uiState.navBarCornerRadius.toFloat(),
            onRadiusChange = { setupViewModel.setNavBarCornerRadius(it) },
            onDone = { showCornerRadiusOverlay = false },
            onBack = { showCornerRadiusOverlay = false },
            isFullWidth = uiState.navBarStyle == "full_width"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectorySelectionPage(
    uiState: SetupUiState,
    currentPath: File,
    directoryChildren: ImmutableList<DirectoryEntry>,
    availableStorages: ImmutableList<StorageInfo>,
    selectedStorageIndex: Int,
    isExplorerPriming: Boolean,
    isExplorerReady: Boolean,
    isCurrentDirectoryResolved: Boolean,
    isAtRoot: Boolean,
    explorerRoot: File,
    onOpenExplorer: () -> Unit,
    onNavigateTo: (File) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onPrimeExplorer: () -> Unit,
    onSkip: () -> Unit,
    onToggleAllowed: (File) -> Unit,
    onSelectionFinished: () -> Unit,
    onStorageSelected: (Int) -> Unit
) {
    var showDirectoryPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val hasMediaPermission = uiState.mediaPermissionGranted
    val canOpenDirectoryPicker = hasMediaPermission

    LaunchedEffect(canOpenDirectoryPicker) {
        if (canOpenDirectoryPicker) {
            onPrimeExplorer()
        }
    }

    PermissionPageLayout(
        title = stringResource(R.string.setup_excluded_folders_title),
        description = stringResource(R.string.setup_excluded_folders_description),
        buttonText = stringResource(R.string.setup_choose_folders_ignore),
        buttonEnabled = canOpenDirectoryPicker,
        onGrantClicked = {
            if (canOpenDirectoryPicker) {
                showDirectoryPicker = true
                onOpenExplorer()
            } else {
                Toast.makeText(context, context.getString(R.string.toast_grant_storage_first), Toast.LENGTH_SHORT).show()
            }
        },
        icons = persistentListOf(
            R.drawable.rounded_folder_24,
            R.drawable.rounded_music_note_24,
            R.drawable.rounded_create_new_folder_24,
            R.drawable.rounded_folder_open_24,
            R.drawable.rounded_audio_file_24
        )
    ) {
        TextButton(onClick = onSkip) {
            Text(stringResource(R.string.skip_for_now), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    FileExplorerDialog(
        visible = showDirectoryPicker,
        currentPath = currentPath,
        directoryChildren = directoryChildren,
        availableStorages = availableStorages,
        selectedStorageIndex = selectedStorageIndex,
        isLoading = uiState.isLoadingDirectories,
        isPriming = isExplorerPriming,
        isReady = isExplorerReady,
        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
        isAtRoot = isAtRoot,
        rootDirectory = explorerRoot,
        onNavigateTo = onNavigateTo,
        onNavigateUp = onNavigateUp,
        onNavigateHome = { onNavigateTo(explorerRoot) },
        onToggleAllowed = onToggleAllowed,
        onRefresh = onRefresh,
        onStorageSelected = onStorageSelected,
        onDone = {
            onSelectionFinished()
            showDirectoryPicker = false
        },
        onDismiss = {
            onSelectionFinished()
            showDirectoryPicker = false
        }
    )
}

sealed class SetupPage {
    object Welcome : SetupPage()
    object MediaPermission : SetupPage()
    object BackupRestore : SetupPage()
    object DirectorySelection : SetupPage()
    object ThemeSelection : SetupPage()
    object NotificationsPermission : SetupPage()
    object TelegramAuth : SetupPage()
    object TelegramBot : SetupPage()
    object AlarmsPermission : SetupPage()
    object LibraryLayout : SetupPage()
    object NavBarLayout : SetupPage()
    object BatteryOptimization : SetupPage()
    object Finish : SetupPage()
}

private fun buildSetupPages(sdkInt: Int): List<SetupPage> {
    val pages = mutableListOf<SetupPage>(
        SetupPage.Welcome,
        SetupPage.MediaPermission
    )

    if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
        pages += SetupPage.NotificationsPermission
    }

    pages += SetupPage.TelegramAuth
    pages += SetupPage.TelegramBot
    pages += SetupPage.BackupRestore
    // Temporarily excluded from onboarding; keep DirectorySelectionPage, LibraryLayoutPage, and NavBarLayoutPage in codebase.
    // pages += SetupPage.DirectorySelection
    pages += SetupPage.ThemeSelection
    // pages += SetupPage.LibraryLayout
    // pages += SetupPage.NavBarLayout

    if (sdkInt >= Build.VERSION_CODES.S) {
        pages += SetupPage.AlarmsPermission
    }

    pages += SetupPage.BatteryOptimization
    pages += SetupPage.Finish
    return pages
}

private fun firstBlockedForwardPageIndex(
    pages: List<SetupPage>,
    fromPageIndex: Int,
    toPageIndex: Int,
    context: Context,
    uiState: SetupUiState
): Int? {
    if (toPageIndex <= fromPageIndex) return null
    return (fromPageIndex until toPageIndex).firstOrNull { pageIndex ->
        !isPermissionGateSatisfied(context, pages[pageIndex], uiState)
    }
}

private fun isPermissionGateSatisfied(
    context: Context,
    page: SetupPage,
    uiState: SetupUiState
): Boolean {
    return when (page) {
        SetupPage.MediaPermission -> {
            uiState.mediaPermissionGranted || hasMediaPermissionNow(context)
        }
        SetupPage.NotificationsPermission -> {
            uiState.notificationsPermissionGranted ||
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        }
        SetupPage.TelegramAuth -> uiState.telegramAuthenticated
        SetupPage.TelegramBot -> uiState.telegramBotConfigured
        else -> true
    }
}

private fun allRequiredPermissionsGrantedNow(context: Context): Boolean {
    val mediaGranted = hasMediaPermissionNow(context)
    val notificationsGranted =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    return mediaGranted && notificationsGranted
}

private fun hasMediaPermissionNow(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun hasExactAlarmPermissionNow(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
    return alarmManager.canScheduleExactAlarms()
}

@Composable
fun WelcomePage(bottomBarPadding: Dp = 128.dp) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.setup_welcome_bg)
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f).toArgb(),
            ".primaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.68f).toArgb(),
            ".onSecondary",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.surfaceContainerHigh.toArgb(),
            ".surfaceContainer",
            "**"
        )
    )
    val scrimSurface = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(modifier = Modifier.fillMaxSize()) {
        LottieAnimation(
            composition = composition,
            iterations = LottieConstants.IterateForever,
            contentScale = ContentScale.Crop,
            dynamicProperties = dynamicProperties,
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
                        text = stringResource(R.string.setup_welcome_prefix).trim(),
                        style = ExpTitleTypography.displayLarge.copy(
                            fontSize = 36.sp,
                            lineHeight = 1.1.em
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = RoundedSans,
                            fontSize = 46.sp,
                            color = MaterialTheme.colorScheme.primary,
                            lineHeight = 1.1.em
                        )
                    )
                }

                SetupLanguagePill()
            }
        }
    }
}

/**
 * Language shortcut on the welcome page, so the rest of onboarding can be read in the chosen
 * language. It opens the same in-app picker as Settings > Appearance and stores the choice through
 * [AppLocaleManager], so both places agree. Recreating the activity applies the locale; the pager
 * state survives it, so the user stays on this page. AppLocaleManager also moves the application
 * context over, so text the retained SetupViewModel builds (restore progress, toasts) follows.
 */
@Composable
private fun SetupLanguagePill() {
    val context = LocalContext.current
    var showLanguageSheet by remember { mutableStateOf(false) }
    // recreate() rebuilds this composition after a change, so reading the tag once is enough.
    val currentLanguageTag = remember(context) { AppLocaleManager.currentLanguageTag(context) }
    val currentLanguage = remember(currentLanguageTag) {
        AppLanguage.entries.firstOrNull { it.tag == currentLanguageTag } ?: AppLanguage.SYSTEM
    }
    val languageLabel = stringResource(R.string.setcat_app_language_label)
    val currentLanguageName = stringResource(currentLanguage.labelRes)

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
            Icon(
                imageVector = Icons.Rounded.Language,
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
        val languageOptions = remember(context) { AppLanguage.getLanguageOptions(context) }
        OptionSelectionSheet(
            title = languageLabel,
            options = languageOptions,
            selectedKey = currentLanguageTag,
            onSelect = { tag ->
                showLanguageSheet = false
                if (tag != currentLanguageTag) {
                    AppLocaleManager.applyLanguage(context, tag)
                    (context as? Activity)?.recreate()
                }
            },
            onDismiss = { showLanguageSheet = false }
        )
    }
}

@Composable
fun MediaPermissionPage(
    uiState: SetupUiState,
    bottomBarPadding: Dp = 128.dp,
    onPermissionStateUpdated: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val isTiramisuOrAbove = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    var audioGranted by remember {
        mutableStateOf(hasAudioPermissionNow(context))
    }
    var videoGranted by remember {
        mutableStateOf(hasVideoPermissionNow(context))
    }
    var hasRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var audioBlocked by rememberSaveable { mutableStateOf(false) }
    var videoBlocked by rememberSaveable { mutableStateOf(false) }

    fun refreshLocalPermissions() {
        val audioNow = hasAudioPermissionNow(context)
        val videoNow = hasVideoPermissionNow(context)
        audioGranted = audioNow
        videoGranted = videoNow
        if (audioNow) audioBlocked = false
        if (videoNow) videoBlocked = false
        onPermissionStateUpdated()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasRequestedOnce = true
        val audioNow = hasAudioPermissionNow(context)
        val videoNow = hasVideoPermissionNow(context)
        audioGranted = audioNow
        videoGranted = videoNow

        if (!audioNow) {
            val perm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            val canShowRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            audioBlocked = results.containsKey(perm) && !canShowRationale
        } else {
            audioBlocked = false
        }

        if (!videoNow && isTiramisuOrAbove) {
            val canShowRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            videoBlocked = results.containsKey(Manifest.permission.READ_MEDIA_VIDEO) && !canShowRationale
        } else {
            videoBlocked = false
        }

        onPermissionStateUpdated()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshLocalPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isAllGranted = uiState.mediaPermissionGranted || (audioGranted && videoGranted)
    val isAnyPermanentlyDenied = (!audioGranted && audioBlocked) || (!videoGranted && videoBlocked)
    val isSoftDenied = hasRequestedOnce && !isAllGranted && !isAnyPermanentlyDenied

    fun requestMissingPermissions(specific: List<String>? = null) {
        val missing = specific ?: buildList {
            if (isTiramisuOrAbove) {
                if (!audioGranted) add(Manifest.permission.READ_MEDIA_AUDIO)
                if (!videoGranted) add(Manifest.permission.READ_MEDIA_VIDEO)
            } else if (!audioGranted || !videoGranted) {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (missing.isEmpty()) {
            refreshLocalPermissions()
            return
        }
        val clickedBlocked = (!audioGranted && audioBlocked && (specific == null || Manifest.permission.READ_MEDIA_AUDIO in missing || Manifest.permission.READ_EXTERNAL_STORAGE in missing)) ||
            (!videoGranted && videoBlocked && (specific == null || Manifest.permission.READ_MEDIA_VIDEO in missing))

        if (clickedBlocked) {
            openAppPermissionSettings(context)
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.setup_media_bg)
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f).toArgb(),
            ".secondaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.50f).toArgb(),
            ".onSecondaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f).toArgb(),
            ".primary",
            "**"
        )
    )
    val canvasColor = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(modifier = Modifier.fillMaxSize()) {
        LottieAnimation(
            composition = composition,
            iterations = LottieConstants.IterateForever,
            contentScale = ContentScale.Crop,
            dynamicProperties = dynamicProperties,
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
                    text = stringResource(R.string.setup_permission_media_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = RoundedSans,
                        fontSize = if (isCompactHeight) 28.sp else 32.sp,
                        lineHeight = 1.12.em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.setup_permission_media_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 22.dp))

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    MediaAccessCardRow(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.setup_media_audio_title),
                        subtitle = stringResource(R.string.setup_media_audio_subtitle),
                        shape = RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp
                        ),
                        granted = audioGranted,
                        blocked = audioBlocked,
                        onClick = if (audioGranted) null else ({
                            val perm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                            requestMissingPermissions(listOf(perm))
                        })
                    )

                    MediaAccessCardRow(
                        icon = Icons.Rounded.Movie,
                        title = stringResource(R.string.setup_media_video_title),
                        subtitle = stringResource(R.string.setup_media_video_subtitle),
                        shape = RoundedCornerShape(6.dp),
                        granted = videoGranted,
                        blocked = videoBlocked,
                        onClick = if (videoGranted) null else ({
                            val perm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
                            requestMissingPermissions(listOf(perm))
                        })
                    )

                    SetupFeatureCardRow(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = stringResource(R.string.setup_media_readings_title),
                        subtitle = stringResource(R.string.setup_media_readings_subtitle),
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        badgeText = stringResource(R.string.setup_media_row_folder_later),
                        shape = RoundedCornerShape(
                            topStart = 6.dp,
                            topEnd = 6.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp
                        )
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
                                    R.string.setup_media_blocked_hint
                                } else {
                                    R.string.setup_media_rationale_hint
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
                            requestMissingPermissions()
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
                                Icon(Icons.Rounded.Check, contentDescription = null)
                                Text(
                                    text = stringResource(R.string.setup_media_all_allowed),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            1 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null)
                                Text(
                                    text = stringResource(R.string.setup_media_open_settings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            else -> Text(
                                text = stringResource(R.string.setup_media_allow_cta),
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
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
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
                Icon(
                    imageVector = icon,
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
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = when {
                            granted -> stringResource(R.string.setup_media_row_allowed)
                            blocked -> stringResource(R.string.setup_media_open_settings)
                            else -> stringResource(R.string.setup_media_row_allow)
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
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconContainerColor: Color,
    iconTint: Color,
    shape: androidx.compose.ui.graphics.Shape,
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
                Icon(
                    imageVector = icon,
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

private fun hasAudioPermissionNow(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

private fun hasVideoPermissionNow(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

private fun hasNotificationsPermissionNow(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

private fun openAppPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

@Composable
fun NotificationsPermissionPage(
    uiState: SetupUiState,
    bottomBarPadding: Dp = 128.dp,
    onPermissionStateUpdated: () -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissionGranted by remember { mutableStateOf(hasNotificationsPermissionNow(context)) }
    var hasRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var isBlocked by rememberSaveable { mutableStateOf(false) }

    fun refreshState() {
        val grantedNow = hasNotificationsPermissionNow(context)
        permissionGranted = grantedNow
        if (grantedNow) isBlocked = false
        onPermissionStateUpdated()
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRequestedOnce = true
        val grantedNow = granted || hasNotificationsPermissionNow(context)
        permissionGranted = grantedNow
        if (!grantedNow) {
            val canShowRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            )
            isBlocked = !canShowRationale
        } else {
            isBlocked = false
        }
        onPermissionStateUpdated()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isGranted = uiState.notificationsPermissionGranted || permissionGranted
    val isSoftDenied = hasRequestedOnce && !isGranted && !isBlocked

    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.setup_notifications_hero)
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.surfaceContainerHigh.toArgb(),
            "**",
            "primaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f).toArgb(),
            "**",
            "onPrimaryContainer*",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primary.toArgb(),
            "**",
            "primary",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primaryContainer.toArgb(),
            "**",
            "Vector",
            "**"
        )
    )
    val liveTime by rememberLiveFormattedTime(context)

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
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactHeight) 42.sp else 50.sp,
                        lineHeight = 1.05.em,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))
                LottieAnimation(
                    composition = composition,
                    iterations = LottieConstants.IterateForever,
                    contentScale = ContentScale.FillBounds,
                    dynamicProperties = dynamicProperties,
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
                    text = stringResource(R.string.setup_permission_notifications_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = RoundedSans,
                        fontSize = if (isCompactHeight) 28.sp else 32.sp,
                        lineHeight = 1.12.em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.setup_permission_notifications_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 22.dp))

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SetupFeatureCardRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = stringResource(R.string.setup_notif_playback_title),
                        subtitle = stringResource(R.string.setup_notif_playback_subtitle),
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
                        icon = Icons.Rounded.CloudDownload,
                        title = stringResource(R.string.setup_notif_downloads_title),
                        subtitle = stringResource(R.string.setup_notif_downloads_subtitle),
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
                                    R.string.setup_notif_blocked_hint
                                } else {
                                    R.string.setup_notif_rationale_hint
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
                                openAppNotificationSettings(context)
                            } else {
                                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
                                Icon(Icons.Rounded.Check, contentDescription = null)
                                Text(
                                    text = stringResource(R.string.setup_notif_enabled_cta),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            1 -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null)
                                Text(
                                    text = stringResource(R.string.setup_notif_open_settings),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            else -> Text(
                                text = stringResource(R.string.setup_notif_allow_cta),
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
private fun rememberLiveFormattedTime(context: Context): androidx.compose.runtime.State<String> {
    fun formatNow(): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    val timeState = remember { mutableStateOf(formatNow()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                timeState.value = formatNow()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return timeState
}

@Composable
private fun SetupExpressivePageShell(
    heroLottieRes: Int,
    title: String,
    subtitle: String,
    bottomBarPadding: Dp = 128.dp,
    content: @Composable (isCompactHeight: Boolean) -> Unit
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(heroLottieRes)
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.surfaceContainerHigh.toArgb(),
            "**",
            ".secondaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primaryContainer.toArgb(),
            "**",
            ".primaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.STROKE_COLOR,
            MaterialTheme.colorScheme.onPrimaryContainer.toArgb(),
            "**",
            ".onPrimaryContainer",
            "**"
        ),
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            MaterialTheme.colorScheme.primary.toArgb(),
            "**",
            ".primary",
            "**"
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
                LottieAnimation(
                    composition = composition,
                    iterations = LottieConstants.IterateForever,
                    contentScale = ContentScale.Fit,
                    dynamicProperties = dynamicProperties,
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
                        fontFamily = RoundedSans,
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
    bottomBarPadding: Dp = 128.dp,
    onPermissionStateUpdated: () -> Unit = {},
    onSkip: () -> Unit
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var grantedNow by remember { mutableStateOf(hasExactAlarmPermissionNow(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                grantedNow = hasExactAlarmPermissionNow(context)
                onPermissionStateUpdated()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isGranted = uiState.alarmsPermissionGranted || grantedNow

    SetupExpressivePageShell(
        heroLottieRes = R.raw.setup_alarms_bg,
        title = stringResource(R.string.setup_permission_alarms_title),
        subtitle = stringResource(R.string.setup_permission_alarms_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = Icons.Rounded.Bedtime,
                title = stringResource(R.string.setup_alarms_timer_title),
                subtitle = stringResource(R.string.setup_alarms_timer_subtitle),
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
                icon = Icons.Rounded.AccessTime,
                title = stringResource(R.string.setup_alarms_schedule_title),
                subtitle = stringResource(R.string.setup_alarms_schedule_subtitle),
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
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = "package:${context.packageName}".toUri()
                        }
                        context.startActivity(intent)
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
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        }
                        Text(
                            text = stringResource(
                                if (granted) R.string.setup_alarms_allowed_cta
                                else R.string.setup_alarms_allow_cta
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
                        text = stringResource(R.string.skip_for_now),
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
    bottomBarPadding: Dp = 128.dp,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isIgnoringOptimizations by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    // Re-check when the user comes back from the system dialog or settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringOptimizations = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SetupExpressivePageShell(
        heroLottieRes = R.raw.setup_battery_bg,
        title = stringResource(R.string.setup_battery_optimization_title),
        subtitle = stringResource(R.string.setup_battery_optimization_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = Icons.Rounded.Bolt,
                title = stringResource(R.string.setup_battery_playback_title),
                subtitle = stringResource(R.string.setup_battery_playback_subtitle),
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
                icon = Icons.Rounded.CloudDownload,
                title = stringResource(R.string.setup_battery_sync_title),
                subtitle = stringResource(R.string.setup_battery_sync_subtitle),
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
                    if (!isIgnoringOptimizations && !openBatteryOptimizationSettings(context)) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.setcat_toast_battery_settings_unavailable),
                            Toast.LENGTH_SHORT
                        ).show()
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
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        }
                        Text(
                            text = stringResource(
                                if (unrestricted) R.string.setup_battery_unrestricted_cta
                                else R.string.setup_disable_battery_optimization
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
                        text = stringResource(R.string.skip_for_now),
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
        heroLottieRes = R.raw.setup_backup_bg,
        title = stringResource(R.string.setup_backup_have_title),
        subtitle = stringResource(R.string.setup_backup_have_description),
        bottomBarPadding = bottomBarPadding
    ) { isCompactHeight ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = Icons.Rounded.Bookmark,
                title = stringResource(R.string.setup_backup_library_title),
                subtitle = stringResource(R.string.setup_backup_library_subtitle),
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
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.setup_backup_prefs_title),
                subtitle = stringResource(R.string.setup_backup_prefs_subtitle),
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
                    .animateContentSize()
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
                                text = stringResource(R.string.setup_checking_backup),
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
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        uiState.isInspectingBackup -> stringResource(R.string.setup_inspecting_backup)
                        uiState.isRestoringBackup -> stringResource(R.string.setup_restoring_backup)
                        else -> stringResource(R.string.setup_import_backup)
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
                    text = stringResource(R.string.skip_not_now),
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
    val icon: ImageVector,
    val recommended: Boolean = false
)

@OptIn(ExperimentalAnimationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelectionPage(
    uiState: SetupUiState,
    onModeSelected: (String) -> Unit
) {
    val themeOptions = listOf(
        ThemeOptionItem(
            mode = AppThemeMode.DARK,
            title = stringResource(R.string.setup_theme_dark_title),
            description = stringResource(R.string.setup_theme_dark_description),
            icon = Icons.Rounded.DarkMode,
            recommended = true
        ),
        ThemeOptionItem(
            mode = AppThemeMode.LIGHT,
            title = stringResource(R.string.setup_theme_light_title),
            description = stringResource(R.string.setup_theme_light_description),
            icon = Icons.Outlined.LightMode
        ),
        ThemeOptionItem(
            mode = AppThemeMode.FOLLOW_SYSTEM,
            title = stringResource(R.string.setup_theme_follow_title),
            description = stringResource(R.string.setup_theme_follow_description),
            icon = Icons.Rounded.PhoneAndroid
        )
    )

    // fillMaxSize before verticalScroll keeps the viewport as the minimum height, so SpaceBetween
    // still spreads the content on tall screens while short screens and large fonts can scroll.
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
                text = stringResource(R.string.setup_theme_title),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = RoundedSans,
                    fontSize = 32.sp
                ),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.setup_theme_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // The top padding only shows when the page overflows and SpaceBetween leaves no gap.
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
                text = stringResource(R.string.setup_theme_footer),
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
                    Icon(
                        imageVector = option.icon,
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
                            text = stringResource(R.string.setup_recommended),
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
                        Icon(
                            imageVector = Icons.Rounded.Check,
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


@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LibraryLayoutPage(
    uiState: SetupUiState,
    onModeSelected: (String) -> Unit,
    onSkip: () -> Unit
) {
    val isCompact = uiState.libraryNavigationMode == "compact_pill"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactHeight = maxHeight < 680.dp
        val pagePadding = if (maxWidth < 360.dp) 20.dp else 24.dp
        val titleSize = if (maxWidth < 360.dp || isCompactHeight) 29.sp else 32.sp
        val previewHeight = if (isCompactHeight) 150.dp else 190.dp
        val sectionSpacing = if (isCompactHeight) 14.dp else 18.dp

        // The preview has a fixed height instead of weight(1f): a weighted child collapses to
        // nothing once the content overflows inside a vertical scroll.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pagePadding, vertical = if (isCompactHeight) 18.dp else 24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!isCompactHeight) {
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Text(
                    text = stringResource(R.string.setup_library_layout_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = RoundedSans,
                        fontSize = titleSize
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

                Text(
                    text = stringResource(R.string.setup_library_layout_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = sectionSpacing)
                    .height(previewHeight),
                contentAlignment = Alignment.Center
            ) {
                LibraryHeaderPreview(isCompact = isCompact, previewHeight = previewHeight, cornerRadius = uiState.navBarCornerRadius.dp)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = RoundedCornerShape(24.dp),
                    onClick = { onModeSelected(if (isCompact) "tab_row" else "compact_pill") }
                ) {
                    Row(
                       modifier = Modifier
                           .padding(horizontal = 20.dp, vertical = 16.dp)
                           .fillMaxWidth(),
                       verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.setup_compact_mode),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isCompact) stringResource(R.string.setup_compact_mode_pill_hint) else stringResource(R.string.setup_compact_mode_tab_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isCompact,
                            onCheckedChange = { checked ->
                                onModeSelected(if (checked) "compact_pill" else "tab_row")
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.setup_library_layout_footer),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 24.dp))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalTextApi::class)
fun LibraryHeaderPreview(isCompact: Boolean, previewHeight: Dp = 180.dp, cornerRadius: Dp = 24.dp) {
    val gradientColors = listOf(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        Color.Transparent
    )
    
    Card(
        shape = RoundedCornerShape(
            topStart = cornerRadius,
            topEnd = cornerRadius,
            bottomStart = 0.dp,
            bottomEnd = 0.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewHeight)
                .background(Brush.verticalGradient(gradientColors))
        ) {
            AnimatedContent(
                targetState = isCompact,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(400)) + scaleIn(initialScale = 0.95f))
                        .togetherWith(fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.95f))
                },
                label = "HeaderPreviewAnim"
            ) { compact ->
                if (compact) {
                    val compactTitleFontFamily = rememberDisplayFont {
                        FontFamily(
                            Font(
                                resId = R.font.gflex_variable,
                                variationSettings = FontVariation.Settings(
                                    FontVariation.weight(800),
                                    FontVariation.width(100f),
                                    FontVariation.slant(-10f),
                                    FontVariation.Setting("ROND", 46f),
                                    FontVariation.Setting("XTRA", 520f),
                                    FontVariation.Setting("YOPQ", 90f),
                                    FontVariation.Setting("YTLC", 505f)
                                )
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 20.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = stringResource(R.string.tab_songs),
                                        fontFamily = compactTitleFontFamily,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = 32.sp,
                                        letterSpacing = (-0.2).sp,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_settings_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .height(4.dp)
                                    .width(22.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(4.dp)
                                        .width(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(100),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.height(34.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.shortcut_shuffle_short),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 24.dp, start = 20.dp, end = 20.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tab_library),
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 40.sp,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        MaterialTheme.colorScheme.surfaceContainerLowest,
                                        shape = CircleShape
                                    )
                                ) {
                                    Text(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                                        text = stringResource(R.string.tab_songs),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(3.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(100)
                                        )
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        MaterialTheme.colorScheme.surfaceContainerLowest,
                                        shape = CircleShape
                                    )
                                ) {
                                    Text(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                                        text = stringResource(R.string.tab_albums),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(3.dp)
                                        .background(
                                            Color.Transparent,
                                            RoundedCornerShape(100)
                                        )
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        MaterialTheme.colorScheme.surfaceContainerLowest,
                                        shape = CircleShape
                                    )
                                ) {
                                    Text(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                                        text = stringResource(R.string.tab_artists),
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(3.dp)
                                        .background(
                                            Color.Transparent,
                                            RoundedCornerShape(100)
                                        )
                                )
                            }
                        }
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
        heroLottieRes = R.raw.setup_finish_bg,
        title = stringResource(R.string.setup_all_set_title),
        subtitle = stringResource(R.string.setup_all_set_body),
        bottomBarPadding = bottomBarPadding
    ) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SetupFeatureCardRow(
                icon = Icons.Rounded.DoneAll,
                title = stringResource(R.string.setup_finish_media_title),
                subtitle = stringResource(R.string.setup_finish_media_subtitle),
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
                icon = Icons.Rounded.CheckCircle,
                title = stringResource(R.string.setup_finish_telegram_title),
                subtitle = if (uiState.telegramAuthenticated) {
                    stringResource(
                        R.string.setup_finish_telegram_connected,
                        uiState.telegramUser?.displayName ?: stringResource(R.string.setup_finish_telegram_default)
                    )
                } else {
                    stringResource(R.string.setup_finish_telegram_skipped)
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
            text = stringResource(R.string.setup_finish_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PermissionPageLayout(
    title: String,
    granted: Boolean = false,
    description: String,
    buttonText: String,
    icons: ImmutableList<Int>,
    buttonEnabled: Boolean = true,
    onGrantClicked: () -> Unit,
    content: @Composable () -> Unit = {}
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactHeight = maxHeight < 640.dp
        val horizontalPadding = if (maxWidth < 360.dp) 20.dp else 24.dp
        val verticalPadding = if (isCompactHeight) 18.dp else 24.dp
        val contentSpacing = if (isCompactHeight) 14.dp else 20.dp
        val titleSize = if (maxWidth < 360.dp || isCompactHeight) 29.sp else 32.sp
        val footerSpacing = if (isCompactHeight) 10.dp else 16.dp

        // Header and actions take their natural height; the icon collage gets what is left, so
        // it fills tall screens and shrinks (down to a readable minimum) on short ones instead of
        // pushing the button off screen. Only if even the minimum does not fit does the page
        // scroll. Keep lazy lists and nested vertical scrolls out of these slots: the header and
        // footer are measured with unbounded height.
        HeroFillLayout(
            viewportHeight = maxHeight - verticalPadding * 2,
            spacing = contentSpacing,
            minHeroHeight = if (isCompactHeight) 120.dp else 160.dp,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            header = {
                // fillMaxWidth: HeroFillLayout places slots at x = 0, so a narrower column would
                // pull short centered titles to the start.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!isCompactHeight) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFamily = RoundedSans,
                            fontSize = titleSize
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            hero = {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // The collage sizes its icons from `height`, so pass the space it really has.
                    PermissionIconCollage(
                        icons = icons,
                        height = minOf(maxHeight, 220.dp)
                    )
                }
            },
            footer = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    content()
                    Spacer(modifier = Modifier.height(footerSpacing))
                    Button(
                        onClick = onGrantClicked,
                        enabled = buttonEnabled,
                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp)
                    ) {
                        // Long labels (and large font scales) wrap instead of being cut off; the
                        // footer is measured at its natural height, so the collage gives way.
                        AnimatedContent(targetState = granted, label = "ButtonAnim") { isGranted ->
                            if (isGranted) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Check, null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(buttonText, textAlign = TextAlign.Center)
                                }
                            } else {
                                Text(
                                    text = buttonText,
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(footerSpacing))
                }
            }
        )
    }
}

/**
 * Stacks [header], [hero] and [footer] vertically. Header and footer are measured at their
 * natural height; the hero receives the remaining part of [viewportHeight] (never less than
 * [minHeroHeight]). Works inside a vertical scroll, where a weighted Column cannot.
 */
@Composable
private fun HeroFillLayout(
    viewportHeight: Dp,
    spacing: Dp,
    minHeroHeight: Dp,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    hero: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(header, hero, footer),
        modifier = modifier
    ) { (headerMeasurables, heroMeasurables, footerMeasurables), constraints ->
        val width = constraints.maxWidth
        val looseWidth = Constraints(maxWidth = width)
        val headerPlaceables = headerMeasurables.map { it.measure(looseWidth) }
        val footerPlaceables = footerMeasurables.map { it.measure(looseWidth) }
        val spacingPx = spacing.roundToPx()
        val headerHeight = headerPlaceables.sumOf { it.height }
        val footerHeight = footerPlaceables.sumOf { it.height }
        val heroHeight = (viewportHeight.roundToPx() - headerHeight - footerHeight - spacingPx * 2)
            .coerceAtLeast(minHeroHeight.roundToPx())
        val heroPlaceables = heroMeasurables.map {
            it.measure(Constraints.fixed(width, heroHeight))
        }
        val totalHeight = headerHeight + spacingPx + heroHeight + spacingPx + footerHeight
        layout(width, totalHeight) {
            var y = 0
            headerPlaceables.forEach { it.placeRelative(0, y); y += it.height }
            y += spacingPx
            heroPlaceables.forEach { it.placeRelative(0, y) }
            y += heroHeight + spacingPx
            footerPlaceables.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupRestoreDialog(
    plan: RestorePlan,
    inProgress: Boolean,
    progress: BackupTransferProgressUpdate?,
    onDismiss: () -> Unit,
    onSelectionChanged: (Set<BackupSection>) -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val dateText = remember(plan.manifest.createdAt) {
        SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault())
            .format(Date(plan.manifest.createdAt))
    }
    val availableModules = remember(plan.availableModules) {
        plan.availableModules.toList().sortedBy { it.ordinal }
    }

    Dialog(
        onDismissRequest = {
            if (!inProgress) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !inProgress,
            dismissOnClickOutside = !inProgress,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                enabled = !inProgress,
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = onConfirm,
                                enabled = plan.selectedModules.isNotEmpty() && !inProgress,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                            ) {
                                if (inProgress) {
                                    LoadingIndicator(modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.restoring))
                                } else {
                                    Icon(Icons.Rounded.Restore, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.restore_selected))
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setup_restore_backup_title),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = RoundedSans
                        ),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.setup_restore_backup_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.setup_modules_selected_format,
                                    plan.selectedModules.size,
                                    plan.availableModules.size
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.setup_backup_created_format, dateText),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(
                                    R.string.setup_backup_from_version,
                                    plan.manifest.appVersion.ifEmpty { context.getString(R.string.unknown_version) }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (progress != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = progress.title,
                                    style = MaterialTheme.typography.bodyMedium,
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

                    if (plan.warnings.isNotEmpty()) {
                        plan.warnings.forEach { warning ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(availableModules) { section ->
                            val detail = plan.moduleDetails[section]
                            val selected = section in plan.selectedModules
                            SetupRestoreSectionRow(
                                section = section,
                                detail = detail,
                                selected = selected,
                                enabled = !inProgress,
                                onClick = {
                                    val newSelection = if (selected) {
                                        plan.selectedModules - section
                                    } else {
                                        plan.selectedModules + section
                                    }
                                    onSelectionChanged(newSelection)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupRestoreSectionRow(
    section: BackupSection,
    detail: com.hitarashi.multibox.data.backup.model.ModuleRestoreDetail?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onClick() },
                enabled = enabled
            )

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(section.iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = section.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = section.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = detail?.entryCount?.let { "$it" } ?: "-",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LibraryNavigationPillSetupShow(
    title: String,
    isExpanded: Boolean,
    iconRes: Int,
    pageIndex: Int,
    onClick: () -> Unit,
    onArrowClick: () -> Unit
) {
    data class PillState(val pageIndex: Int, val iconRes: Int, val title: String)

    val pillRadius = 26.dp
    val innerRadius = 4.dp
    val expandedRadius = 60.dp

    val animatedArrowCorner by animateFloatAsState(
        targetValue = if (isExpanded) pillRadius.value else innerRadius.value,
        label = "ArrowCornerAnimation"
    )

    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "ArrowRotation"
    )

    Row(
        modifier = Modifier
            .padding(start = 4.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = pillRadius,
                bottomStart = pillRadius,
                topEnd = innerRadius,
                bottomEnd = innerRadius
            ),
            tonalElevation = 8.dp,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxHeight()
                .clip(
                    RoundedCornerShape(
                        topStart = pillRadius,
                        bottomStart = pillRadius,
                        topEnd = innerRadius,
                        bottomEnd = innerRadius
                    )
                )
                .clickable(onClick = onClick)
        ) {
            Box(
                modifier = Modifier.padding(start = 18.dp, end = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                AnimatedContent(
                    targetState = PillState(pageIndex = pageIndex, iconRes = iconRes, title = title),
                    transitionSpec = {
                        val direction = targetState.pageIndex.compareTo(initialState.pageIndex).coerceIn(-1, 1)
                        val slideIn = slideInHorizontally { fullWidth -> if (direction >= 0) fullWidth else -fullWidth } + fadeIn()
                        val slideOut = slideOutHorizontally { fullWidth -> if (direction >= 0) -fullWidth else fullWidth } + fadeOut()
                        slideIn.togetherWith(slideOut)
                    },
                    label = "LibraryPillTitle"
                ) { targetState ->
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = targetState.iconRes),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = targetState.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = animatedArrowCorner.dp,
                bottomStart = animatedArrowCorner.dp,
                topEnd = pillRadius,
                bottomEnd = pillRadius
            ),
            tonalElevation = 8.dp,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxHeight()
                .clip(
                    RoundedCornerShape(
                        topStart = animatedArrowCorner.dp,
                        bottomStart = animatedArrowCorner.dp,
                        topEnd = pillRadius,
                        bottomEnd = pillRadius
                    )
                )
                .clickable(
                    indication = ripple(),
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onArrowClick
                )
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .width(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.rotate(arrowRotation),
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_expand_menu),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/**
 * A floating bottom bar with an expressive design inspired by Material 3,
 * including an animated sine wave along the top edge.
 *
 * @param modifier Modifier for the Composable.
 * @param pagerState The Pager state used to show the page indicator.
 * @param onNextClicked Lambda invoked when the "Next" button is pressed.
 * @param onFinishClicked Lambda invoked when the "Finish" button is pressed.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SetupBottomBar(
    modifier: Modifier = Modifier,
    animated: Boolean = false,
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
        // The app draws edge-to-edge and Scaffold does not inset its bottomBar slot, so keep the
        // step text and FAB above the system navigation bar while the surface stays unified.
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
                            (slideInVertically { height -> height } + fadeIn()).togetherWith(slideOutVertically { height -> -height } + fadeOut())
                        } else {
                            (slideInVertically { height -> -height } + fadeIn()).togetherWith(slideOutVertically { height -> height } + fadeOut())
                        }.using(SizeTransform(clip = false))
                    },
                    label = "StepTextAnimation"
                ) { targetPage ->
                    if (targetPage == 0) {
                        Text(
                            text = stringResource(R.string.setup_lets_go),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.setup_step_format,
                                targetPage,
                                pagerState.pageCount - 1
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        smoothnessAsPercentBR = 60,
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
                                targetContentEnter = fadeIn(animationSpec = tween(220, delayMillis = 90)) + scaleIn(initialScale = 0.9f, animationSpec = tween(220, delayMillis = 90)),
                                initialContentExit = fadeOut(animationSpec = tween(90)) + scaleOut(targetScale = 0.9f, animationSpec = tween(90))
                            ).using(SizeTransform(clip = false))
                        },
                        label = "AnimatedFabIcon"
                    ) { isNextPage ->
                        if (isNextPage) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.cd_next_step))
                        } else {
                            if (isFinishButtonEnabled) {
                                Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.cd_finish))
                            } else {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun NavBarLayoutPage(
    uiState: SetupUiState,
    onModeSelected: (String) -> Unit,
    onCustomizeRadius: () -> Unit,
    onSkip: () -> Unit
) {
    val isDefault = uiState.navBarStyle != "full_width"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactHeight = maxHeight < 720.dp
        val pagePadding = if (maxWidth < 360.dp) 20.dp else 24.dp
        val titleSize = if (maxWidth < 360.dp || isCompactHeight) 29.sp else 32.sp
        val previewHeight = if (isCompactHeight) 164.dp else 200.dp
        val sectionSpacing = if (isCompactHeight) 14.dp else 18.dp

        // Fixed preview height for the same reason as LibraryLayoutPage: weight(1f) cannot share
        // space inside a vertical scroll.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pagePadding, vertical = if (isCompactHeight) 18.dp else 24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!isCompactHeight) {
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Text(
                    text = stringResource(R.string.setup_app_navigation_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFamily = RoundedSans,
                        fontSize = titleSize
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

                Text(
                    text = stringResource(R.string.setup_app_navigation_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = sectionSpacing)
                    .height(previewHeight),
                contentAlignment = Alignment.Center
            ) {
                NavBarPreview(isDefault = isDefault, previewHeight = previewHeight)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = RoundedCornerShape(24.dp),
                    onClick = { onModeSelected(if (isDefault) "full_width" else "default") }
                ) {
                    Column(
                        modifier = Modifier
                           .padding(horizontal = 20.dp, vertical = 16.dp)
                           .fillMaxWidth()
                    ) {
                        Row(
                           modifier = Modifier.fillMaxWidth(),
                           verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setup_navbar_default_style),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isDefault) stringResource(R.string.setup_nav_floating_pill_description) else stringResource(R.string.setup_nav_full_width_description),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isDefault,
                                onCheckedChange = { checked ->
                                    onModeSelected(if (checked) "default" else "full_width")
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = true,
                            enter =   androidx.compose.animation.expandVertically() + fadeIn(),
                            exit = androidx.compose.animation.shrinkVertically() + fadeOut()
                        ) {
                             Column {
                                 Spacer(modifier = Modifier.height(16.dp))
                                 FilledTonalButton(
                                     onClick = onCustomizeRadius,
                                     modifier = Modifier.fillMaxWidth(),
                                     colors = ButtonDefaults.filledTonalButtonColors(
                                         containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                         contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                     )
                                 ) {
                                     Icon(Icons.Rounded.RoundedCorner, contentDescription = null, modifier = Modifier.size(18.dp))
                                     Spacer(modifier = Modifier.width(8.dp))
                                     Text(stringResource(R.string.customize_corner_radius))
                                 }
                             }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.setup_navbar_footer),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 24.dp))
            }
        }
    }
}

@Composable
fun NavBarPreview(isDefault: Boolean, previewHeight: Dp = 200.dp) {
    val gradientColors = listOf(
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
        MaterialTheme.colorScheme.surfaceContainer,
    )
    
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceBright
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(previewHeight)
            .padding(horizontal = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                 repeat(3) {
                     Box(
                         modifier = Modifier
                             .fillMaxWidth(if(it==1) 0.7f else 1f)
                             .height(12.dp)
                             .clip(RoundedCornerShape(6.dp))
                             .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                     )
                 }
            }
            
            Box(
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                AnimatedContent(
                    targetState = isDefault,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(400)) + slideInVertically { it })
                            .togetherWith(fadeOut(animationSpec = tween(200)) + slideOutVertically { it })
                    },
                    label = "NavbarPreviewAnim"
                ) { default ->
                    if (default) {
                         Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .height(80.dp),
                            shape = AbsoluteSmoothCornerShape(
                                cornerRadiusTL = 28.dp,
                                cornerRadiusTR = 28.dp,
                                cornerRadiusBL = 28.dp,
                                cornerRadiusBR = 28.dp,
                                smoothnessAsPercentTL = 60,
                                smoothnessAsPercentTR = 60,
                                smoothnessAsPercentBL = 60,
                                smoothnessAsPercentBR = 60
                            ),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(painterResource(R.drawable.rounded_home_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(painterResource(R.drawable.rounded_search_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(painterResource(R.drawable.rounded_library_music_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 6.dp,
                            shape = AbsoluteSmoothCornerShape(
                                cornerRadiusTL = 28.dp,
                                smoothnessAsPercentTL = 60,
                                cornerRadiusTR = 28.dp,
                                smoothnessAsPercentTR = 60,
                                cornerRadiusBL = 0.dp,
                                smoothnessAsPercentBL = 60,
                                cornerRadiusBR = 0.dp,
                                smoothnessAsPercentBR = 60
                            )
                        ) {
                             Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(painterResource(R.drawable.rounded_home_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(painterResource(R.drawable.rounded_search_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(painterResource(R.drawable.rounded_library_music_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
