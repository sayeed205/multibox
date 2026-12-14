package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.telegram.TelegramApiCredentials
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.data.backup.BackupGateway
import com.hitarashi.multibox.data.backup.model.BackupOperationType
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestoreResult
import com.hitarashi.multibox.data.preferences.AppThemeMode
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.presentation.components.TelegramBotSetupStateHolder
import com.hitarashi.multibox.presentation.viewmodel.SetupEvent
import com.hitarashi.multibox.presentation.viewmodel.SetupUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

open class SetupViewModel(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val librarySyncGateway: LibrarySyncGateway,
    private val backupGateway: BackupGateway,
    private val telegramAuthGateway: TelegramAuthGateway,
    private val telegramBotCoordinator: TelegramBotCoordinator,
    private val permissionsGateway: SetupPermissionsGateway,
    private val textProvider: BackupTransferTextProvider = DefaultBackupTransferTextProvider,
    directoriesLoadingFlow: Flow<Boolean> = emptyFlow()
) : ViewModel() {

    private val botSetupStateHolder = TelegramBotSetupStateHolder(
        botCoordinator = telegramBotCoordinator,
        scope = viewModelScope
    )

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState = _uiState.asStateFlow()
    private val _events = Channel<SetupEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val isSyncing = librarySyncGateway.isSyncing

    private var hasPendingDirectoryRuleChanges = false
    private var latestDirectoryRuleUpdateJob: Job? = null

    init {
        _uiState.update {
            it.copy(telegramHasBuildCredentials = telegramAuthGateway.hasBuildCredentials)
        }

        viewModelScope.launch {
            if (!userPreferencesRepository.initialSetupDoneFlow.first()) {
                themePreferencesRepository.initializeAppThemeMode(AppThemeMode.DARK)
            }
        }

        viewModelScope.launch {
            combine<Any?, SetupPrefsUpdate>(
                userPreferencesRepository.blockedDirectoriesFlow,
                userPreferencesRepository.libraryNavigationModeFlow,
                userPreferencesRepository.navBarStyleFlow,
                userPreferencesRepository.navBarCornerRadiusFlow,
                userPreferencesRepository.externalLyricsEnabledFlow,
                themePreferencesRepository.appThemeModeFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val blockedDirectories = values[0] as Set<String>
                SetupPrefsUpdate(
                    blocked = blockedDirectories,
                    mode = values[1] as String,
                    style = values[2] as String,
                    radius = values[3] as Int,
                    externalLyricsEnabled = values[4] as Boolean,
                    appThemeMode = values[5] as String
                )
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        blockedDirectories = update.blocked,
                        libraryNavigationMode = update.mode,
                        navBarStyle = update.style,
                        navBarCornerRadius = update.radius,
                        externalLyricsEnabled = update.externalLyricsEnabled,
                        appThemeMode = update.appThemeMode
                    )
                }
            }
        }

        viewModelScope.launch {
            directoriesLoadingFlow.collect { loading ->
                _uiState.update { it.copy(isLoadingDirectories = loading) }
            }
        }

        viewModelScope.launch {
            telegramAuthGateway.ensureInitialized()
        }

        viewModelScope.launch {
            telegramAuthGateway.authState.collect { authState ->
                _uiState.update { state ->
                    state.copy(
                        telegramAuthState = authState,
                        telegramIsBusy = authState is TelegramAuthState.LoggingOut,
                        telegramEditingPhone = if (authState is TelegramAuthState.WaitingForPhoneNumber ||
                            authState is TelegramAuthState.Ready
                        ) {
                            false
                        } else {
                            state.telegramEditingPhone
                        },
                        telegramCodeInput = if (authState is TelegramAuthState.Ready ||
                            authState is TelegramAuthState.WaitingForPhoneNumber
                        ) {
                            ""
                        } else {
                            state.telegramCodeInput
                        },
                        telegramPasswordInput = if (authState is TelegramAuthState.Ready ||
                            authState is TelegramAuthState.WaitingForPhoneNumber
                        ) {
                            ""
                        } else {
                            state.telegramPasswordInput
                        },
                        telegramInlineError = if (authState is TelegramAuthState.Ready) {
                            null
                        } else {
                            state.telegramInlineError
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            telegramAuthGateway.currentUser.collect { user ->
                _uiState.update { it.copy(telegramUser = user) }
            }
        }

        viewModelScope.launch {
            botSetupStateHolder.state.collect { botState ->
                _uiState.update { it.copy(telegramBot = botState) }
            }
        }

        viewModelScope.launch {
            telegramAuthGateway.authErrors.collect { errorMessage ->
                _uiState.update {
                    it.copy(
                        telegramIsBusy = false,
                        telegramInlineError = errorMessage
                    )
                }
            }
        }
    }
    
    private data class SetupPrefsUpdate(
        val blocked: Set<String>,
        val mode: String,
        val style: String,
        val radius: Int,
        val externalLyricsEnabled: Boolean,
        val appThemeMode: String
    )

    fun checkPermissions() {
        val snapshot = permissionsGateway.checkPermissions()
        _uiState.update {
            it.copy(
                mediaPermissionGranted = snapshot.mediaPermissionGranted,
                notificationsPermissionGranted = snapshot.notificationsPermissionGranted,
                alarmsPermissionGranted = snapshot.alarmsPermissionGranted,
                requiresNotificationPermission = snapshot.requiresNotificationPermission
            )
        }
    }

    protected fun setDirectoriesLoading(loading: Boolean) {
        _uiState.update { it.copy(isLoadingDirectories = loading) }
    }

    fun refreshBlockedDirectoriesState() {
        viewModelScope.launch {
            userPreferencesRepository.blockedDirectoriesFlow.first().let { blocked ->
                _uiState.update { it.copy(blockedDirectories = blocked) }
            }
        }
    }

    fun trackPendingDirectoryRuleChange(job: Job) {
        hasPendingDirectoryRuleChanges = true
        latestDirectoryRuleUpdateJob = job
    }

    fun applyPendingDirectoryRuleChanges() {
        if (!hasPendingDirectoryRuleChanges) return
        hasPendingDirectoryRuleChanges = false
        viewModelScope.launch {
            latestDirectoryRuleUpdateJob?.join()
            librarySyncGateway.forceRefresh()
        }
    }

    fun setLibraryNavigationMode(mode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLibraryNavigationMode(mode)
        }
    }

    fun setNavBarStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarStyle(style)
        }
    }

    fun setNavBarCornerRadius(radius: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarCornerRadius(radius)
        }
    }

    fun setExternalLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalLyricsEnabled(enabled)
        }
    }

    fun setAppThemeMode(mode: String) {
        viewModelScope.launch {
            themePreferencesRepository.setAppThemeMode(mode)
        }
    }

    fun setSetupComplete() {
        viewModelScope.launch {
            completeSetup(syncAfter = true)
        }
    }
    
    /**
     * Retry the initial sync if it failed.
     * Can be called from UI when user wants to retry after a failure.
     */
    fun retrySync() {
        viewModelScope.launch {
            librarySyncGateway.fullSync(deepScan = false)
        }
    }

    fun inspectBackupFile(uri: String) {
        if (_uiState.value.isInspectingBackup || _uiState.value.isRestoringBackup) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingBackup = true,
                    restorePlan = null,
                    backupTransferProgress = null
                )
            }
            val result = backupGateway.inspectBackup(uri)
            result.fold(
                onSuccess = { plan ->
                    _uiState.update {
                        it.copy(
                            isInspectingBackup = false,
                            restorePlan = plan
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isInspectingBackup = false) }
                    _events.send(
                        SetupEvent.Message(
                            textProvider.invalidBackupFormat(error.message)
                        )
                    )
                }
            )
        }
    }

    fun updateRestorePlanSelection(selectedModules: Set<BackupSection>) {
        _uiState.update { state ->
            state.restorePlan?.let { plan ->
                state.copy(restorePlan = plan.copy(selectedModules = selectedModules))
            } ?: state
        }
    }

    fun clearRestorePlan() {
        _uiState.update {
            it.copy(
                restorePlan = null,
                isInspectingBackup = false,
                isRestoringBackup = false,
                backupTransferProgress = null
            )
        }
    }

    fun restoreFromPlan(uri: String) {
        val plan = _uiState.value.restorePlan ?: return
        if (plan.selectedModules.isEmpty() || _uiState.value.isRestoringBackup) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRestoringBackup = true,
                    backupTransferProgress = BackupTransferProgressUpdate(
                        operation = BackupOperationType.IMPORT,
                        step = 0,
                        totalSteps = 1,
                        title = textProvider.preparingRestoreTitle(),
                        detail = textProvider.startingTaskDetail(),
                    )
                )
            }

            val result = backupGateway.restore(uri, plan) { progress ->
                _uiState.update { state -> state.copy(backupTransferProgress = progress) }
            }.getOrElse { error ->
                RestoreResult.TotalFailure(error.message ?: textProvider.unknownError())
            }

            when (result) {
                is RestoreResult.Success -> {
                    _events.send(SetupEvent.RestoreCompleted(textProvider.restoreCompletedSuccess()))
                }
                is RestoreResult.PartialFailure -> {
                    val canFinishSetup = result.succeeded.isNotEmpty() || !result.rolledBack
                    if (canFinishSetup) {
                        _events.send(
                            SetupEvent.RestoreCompleted(
                                textProvider.restoreCompletedPartialIssues()
                            )
                        )
                    } else {
                        _events.send(
                            SetupEvent.Message(
                                textProvider.restoreCouldNotComplete(result.failed.values.joinToString())
                            )
                        )
                    }
                }
                is RestoreResult.TotalFailure -> {
                    _events.send(SetupEvent.Message(textProvider.restoreFailed(result.error)))
                }
            }

            _uiState.update {
                it.copy(
                    isRestoringBackup = false,
                    restorePlan = null,
                    backupTransferProgress = null
                )
            }
        }
    }

    private suspend fun completeSetup(syncAfter: Boolean) {
        userPreferencesRepository.setInitialSetupDone(true)
        if (syncAfter) {
            librarySyncGateway.fullSync(deepScan = false)
        }
    }

    fun onTelegramApiIdChanged(value: String) {
        _uiState.update {
            it.copy(
                telegramApiIdInput = value.filter(Char::isDigit).take(12),
                telegramInlineError = null
            )
        }
    }

    fun onTelegramApiHashChanged(value: String) {
        _uiState.update {
            it.copy(
                telegramApiHashInput = value.trim(),
                telegramInlineError = null
            )
        }
    }

    fun onTelegramPhoneChanged(value: String) {
        val trimmed = value.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter(Char::isDigit)
        val normalized = if (hasPlus) "+$digits" else digits
        _uiState.update {
            it.copy(
                telegramPhoneInput = normalized,
                telegramInlineError = null
            )
        }
    }

    fun onTelegramCodeChanged(value: String) {
        _uiState.update {
            it.copy(
                telegramCodeInput = value.filter(Char::isDigit).take(8),
                telegramInlineError = null
            )
        }
    }

    fun onTelegramPasswordChanged(value: String) {
        _uiState.update {
            it.copy(
                telegramPasswordInput = value,
                telegramInlineError = null
            )
        }
    }

    fun enableTelegramPhoneEditMode() {
        _uiState.update {
            it.copy(
                telegramEditingPhone = true,
                telegramCodeInput = "",
                telegramPasswordInput = "",
                telegramInlineError = null
            )
        }
    }

    fun clearTelegramError() {
        _uiState.update { it.copy(telegramInlineError = null) }
    }

    fun retryTelegramInitialization() {
        viewModelScope.launch {
            _uiState.update { it.copy(telegramIsBusy = true, telegramInlineError = null) }
            telegramAuthGateway.ensureInitialized()
            _uiState.update { it.copy(telegramIsBusy = false) }
        }
    }

    fun submitTelegramApiCredentials() {
        val state = _uiState.value
        val apiId = state.telegramApiIdInput.toIntOrNull() ?: 0
        val creds = TelegramApiCredentials(apiId = apiId, apiHash = state.telegramApiHashInput)
        runTelegramAction {
            telegramAuthGateway.saveRuntimeCredentials(creds)
        }
    }

    fun submitTelegramPhoneNumber() {
        val phone = _uiState.value.telegramPhoneInput
        runTelegramAction {
            telegramAuthGateway.sendPhoneNumber(phone)
        }
    }

    fun submitTelegramCode() {
        val code = _uiState.value.telegramCodeInput
        runTelegramAction {
            telegramAuthGateway.checkAuthenticationCode(code)
        }
    }

    fun resendTelegramCode() {
        runTelegramAction {
            telegramAuthGateway.resendAuthenticationCode()
        }
    }

    fun submitTelegramPassword() {
        val password = _uiState.value.telegramPasswordInput
        runTelegramAction {
            telegramAuthGateway.checkAuthenticationPassword(password)
        }
    }

    fun logoutTelegram() {
        runTelegramAction {
            telegramBotCoordinator.disconnectBot()
            telegramAuthGateway.logout()
        }
    }

    fun loadKnownTelegramBots() = botSetupStateHolder.loadKnownBots()

    fun onBotSearchQueryChanged(query: String) = botSetupStateHolder.onSearchQueryChanged(query)

    fun searchAndConnectTelegramBot() = botSetupStateHolder.searchAndConnectBot()

    fun connectTelegramBot(bot: TelegramBotSummary) = botSetupStateHolder.connectBot(bot)

    fun retryLastTelegramBot() = botSetupStateHolder.retryLastBot()

    fun startSwitchTelegramBot() = botSetupStateHolder.startSwitchBot()

    fun cancelSwitchTelegramBot() = botSetupStateHolder.cancelSwitchBot()

    fun disconnectTelegramBot() = botSetupStateHolder.disconnectBot()

    private fun runTelegramAction(action: suspend () -> Result<Unit>) {
        if (_uiState.value.telegramIsBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(telegramIsBusy = true, telegramInlineError = null) }
            val result = action()
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            telegramIsBusy = false,
                            telegramEditingPhone = false,
                            telegramInlineError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            telegramIsBusy = false,
                            telegramInlineError = error.message ?: "Telegram login failed."
                        )
                    }
                }
            )
        }
    }
}
