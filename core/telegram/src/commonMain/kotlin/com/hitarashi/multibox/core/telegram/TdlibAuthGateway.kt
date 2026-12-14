package com.hitarashi.multibox.core.telegram

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.telegram.TelegramApiCredentials
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeFragment
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSms
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeTelegramMessage
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateClosing
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.ChatFolderInfo
import dev.g000sha256.tdl.dto.PhoneNumberAuthenticationSettings
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile

class TdlibAuthGateway internal constructor(
    private val platformConfig: TelegramPlatformConfig,
    private val appScope: CoroutineScope,
    private val credentialStore: TelegramCredentialStore,
    private val clientFactory: () -> TdlClient
) : TelegramAuthGateway {

    constructor(
        platformConfig: TelegramPlatformConfig,
        appScope: CoroutineScope
    ) : this(
        platformConfig = platformConfig,
        appScope = appScope,
        credentialStore = TelegramCredentialStore(platformConfig),
        clientFactory = { TdlClient.create() }
    )

    private val logger = Logger.withTag("TdlibAuthGateway")

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initializing)
    override val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val _currentUser = MutableStateFlow<TelegramSessionUser?>(null)
    override val currentUser: StateFlow<TelegramSessionUser?> = _currentUser.asStateFlow()

    private val _authErrors = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val authErrors: SharedFlow<String> = _authErrors.asSharedFlow()

    private val _updates = MutableSharedFlow<Update>(extraBufferCapacity = 64)
    internal val updates: SharedFlow<Update> = _updates.asSharedFlow()

    private val _chatFolders = MutableStateFlow<List<ChatFolderInfo>>(emptyList())
    internal val chatFolders: StateFlow<List<ChatFolderInfo>> = _chatFolders.asStateFlow()

    override val hasBuildCredentials: Boolean
        get() = credentialStore.hasBuildCredentials

    private val clientMutex = Mutex()
    private val photoMutex = Mutex()

    @Volatile
    private var client: TdlClient? = null
    private var collectorJobs: List<Job> = emptyList()

    @Volatile
    private var waitingForTdlibParams = false

    @Volatile
    private var recreateClientAfterClose = false

    @Volatile
    private var lastTdUser: User? = null

    @Volatile
    private var trackedPhotoFileIds: Set<Int> = emptySet()

    private val downloadedPhotoPaths = mutableMapOf<Int, String>()
    private val requestedPhotoDownloads = mutableSetOf<Int>()

    override suspend fun ensureInitialized(overrideCredentials: TelegramApiCredentials?) {
        if (overrideCredentials != null && overrideCredentials.isValid) {
            credentialStore.saveCredentials(overrideCredentials)
        }
        val activeClient = ensureClientCreated() ?: return
        if (waitingForTdlibParams) {
            sendTdlibParameters(activeClient, overrideCredentials)
        }
    }

    override suspend fun saveRuntimeCredentials(credentials: TelegramApiCredentials): Result<Unit> {
        if (!credentials.isValid) {
            return Result.failure(IllegalArgumentException("Enter a valid numeric API ID and non-empty API Hash."))
        }
        credentialStore.saveCredentials(credentials)
        ensureInitialized(credentials)
        return Result.success(Unit)
    }

    override suspend fun sendPhoneNumber(phoneNumber: String): Result<Unit> {
        val normalized = TelegramAuthMapper.normalizePhoneNumber(phoneNumber)
        if (!TelegramAuthMapper.isValidPhoneNumber(normalized)) {
            return Result.failure(
                IllegalArgumentException("Include your country code and phone number (e.g. +14155552671).")
            )
        }
        return runAuthRequest {
            val settings = PhoneNumberAuthenticationSettings(
                allowFlashCall = false,
                allowMissedCall = false,
                isCurrentPhoneNumber = false,
                hasUnknownPhoneNumber = false,
                allowSmsRetrieverApi = false,
                firebaseAuthenticationSettings = null,
                authenticationTokens = emptyArray()
            )
            sendTdl { setAuthenticationPhoneNumber(normalized, settings) }
        }
    }

    override suspend fun checkAuthenticationCode(code: String): Result<Unit> {
        val cleaned = code.filter(Char::isDigit)
        if (cleaned.length < 4) {
            return Result.failure(IllegalArgumentException("Enter the verification code sent to your Telegram app."))
        }
        return runAuthRequest {
            sendTdl { checkAuthenticationCode(cleaned) }
        }
    }

    override suspend fun resendAuthenticationCode(): Result<Unit> = runAuthRequest {
        sendTdl { resendAuthenticationCode(reason = null) }
    }

    override suspend fun checkAuthenticationPassword(password: String): Result<Unit> {
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your two-step verification password."))
        }
        return runAuthRequest {
            sendTdl { checkAuthenticationPassword(password) }
        }
    }

    override suspend fun logout(): Result<Unit> {
        clearCachedUser()
        recreateClientAfterClose = true
        return runAuthRequest {
            sendTdl { logOut() }
        }
    }

    override suspend fun fetchUserAvatarPath(userId: Long): String? {
        if (userId <= 0L) return null
        return withTimeoutOrNull(4_000L) {
            runCatching {
                val user = sendTdl { getUser(userId) }
                val photo = user.profilePhoto ?: return@runCatching null
                val candidates = listOfNotNull(photo.big, photo.small)
                for (file in candidates) {
                    if (file.id <= 0) continue
                    val cached = photoMutex.withLock {
                        downloadedPhotoPaths[file.id]?.takeIf(::telegramFileExists)
                    }
                    if (cached != null) return@runCatching cached
                    val ready = file.local.takeIf { it.isDownloadingCompleted }?.path
                        ?.takeIf(::telegramFileExists)
                    if (ready != null) {
                        photoMutex.withLock { downloadedPhotoPaths[file.id] = ready }
                        return@runCatching ready
                    }
                }
                val target = candidates.firstOrNull { it.id > 0 } ?: return@runCatching null
                val downloaded = sendTdl { downloadFile(target.id, 16, 0L, 0L, true) }
                downloaded.local.takeIf { it.isDownloadingCompleted }?.path
                    ?.takeIf(::telegramFileExists)
                    ?.also { path -> photoMutex.withLock { downloadedPhotoPaths[target.id] = path } }
            }.getOrNull()
        }
    }

    internal fun attachClientForTesting(testClient: TdlClient) {
        client = testClient
    }

    internal suspend fun <T> sendTdl(block: suspend TdlClient.() -> TdlResult<T>): T {
        val activeClient = client ?: throw IllegalStateException("Telegram client is not initialized.")
        return when (val result = activeClient.block()) {
            is TdlResult.Success -> result.result
            is TdlResult.Failure -> {
                reportError(result.code, result.message)
                throw TdlibRequestException(result.code, result.message)
            }
        }
    }

    private suspend fun ensureClientCreated(): TdlClient? = clientMutex.withLock {
        client?.let { return it }
        val created = runCatching { clientFactory() }
            .onFailure { err ->
                logger.e(err) { "Failed to create TDLib client" }
                _authErrors.tryEmit("Native Telegram library could not be loaded on this device.")
            }
            .getOrNull() ?: return null

        // Collect update flows with UNDISPATCHED before triggering requests because TdlClient flows have no replay.
        collectorJobs = listOf(
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                created.authorizationStateUpdates.collect { update ->
                    handleAuthorizationUpdate(update.authorizationState)
                }
            },
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                created.chatFoldersUpdates.collect { update ->
                    _chatFolders.value = update.chatFolders.toList()
                }
            },
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                created.userUpdates.collect { update ->
                    val activeId = _currentUser.value?.id
                    if (activeId == null || activeId == update.user.id) {
                        publishUserSnapshot(update.user)
                    }
                }
            },
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                created.fileUpdates.collect { update ->
                    val file = update.file
                    if (file.id in trackedPhotoFileIds && file.local.isDownloadingCompleted) {
                        val path = file.local.path.takeIf(::telegramFileExists)
                        if (path != null) {
                            photoMutex.withLock { downloadedPhotoPaths[file.id] = path }
                            lastTdUser?.let { user -> appScope.launch { publishUserSnapshot(user) } }
                        }
                    }
                }
            },
            appScope.launch(start = CoroutineStart.UNDISPATCHED) {
                created.allUpdates.collect { update ->
                    _updates.tryEmit(update)
                }
            }
        )
        client = created

        appScope.launch {
            runCatching { created.setLogVerbosityLevel(1) }
                .onFailure { err -> logger.w(err) { "Failed to set TDLib log verbosity" } }
        }
        created
    }

    private fun handleAuthorizationUpdate(tdState: AuthorizationState) {
        when (tdState) {
            is AuthorizationStateWaitTdlibParameters -> {
                waitingForTdlibParams = true
                appScope.launch {
                    val activeClient = client ?: return@launch
                    sendTdlibParameters(activeClient, override = null)
                }
            }
            is AuthorizationStateWaitPhoneNumber -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.WaitingForPhoneNumber
            }
            is AuthorizationStateWaitCode -> {
                waitingForTdlibParams = false
                val info = tdState.codeInfo
                val phone = info.phoneNumber
                val (codeLength, deliveryLabel, codeHint) = when (val type = info.type) {
                    is AuthenticationCodeTypeTelegramMessage -> Triple(
                        type.length.coerceIn(4, 8),
                        "Telegram app",
                        "We've sent the code to the Telegram app on your other device."
                    )
                    is AuthenticationCodeTypeSms -> Triple(
                        type.length.coerceIn(4, 8),
                        "SMS",
                        if (phone.isNotBlank()) "We've sent an SMS with an activation code to $phone."
                        else "We've sent an activation code via SMS."
                    )
                    is AuthenticationCodeTypeFragment -> Triple(
                        type.length.coerceIn(4, 8),
                        "Fragment",
                        "Check your anonymous number login code on Fragment."
                    )
                    else -> Triple(
                        5,
                        "Telegram",
                        "Enter the verification code sent to you by Telegram."
                    )
                }
                _authState.value = TelegramAuthState.WaitingForCode(
                    codeHint = codeHint,
                    deliveryLabel = deliveryLabel,
                    phoneNumber = phone.takeIf { it.isNotBlank() },
                    codeLength = codeLength,
                    timeoutSeconds = info.timeout
                )
            }
            is AuthorizationStateWaitPassword -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.WaitingForPassword(
                    passwordHint = tdState.passwordHint,
                    hasRecoveryEmail = tdState.hasRecoveryEmailAddress
                )
            }
            is AuthorizationStateReady -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.Ready
                appScope.launch { fetchCurrentUser() }
            }
            is AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.LoggingOut
            }
            is AuthorizationStateClosing -> {
                _authState.value = TelegramAuthState.Initializing
            }
            is AuthorizationStateClosed -> {
                waitingForTdlibParams = false
                collectorJobs.forEach(Job::cancel)
                collectorJobs = emptyList()
                client = null
                appScope.launch { clearCachedUser() }
                _authState.value = TelegramAuthState.Closed
                if (recreateClientAfterClose) {
                    recreateClientAfterClose = false
                    appScope.launch { ensureInitialized() }
                }
            }
            else -> Unit
        }
    }

    private suspend fun sendTdlibParameters(
        activeClient: TdlClient,
        override: TelegramApiCredentials?
    ) {
        val creds = credentialStore.resolveCredentials(override)
        if (creds == null) {
            _authState.value = TelegramAuthState.WaitingForApiCredentials()
            return
        }
        ensureTelegramDirectoryExists(platformConfig.tdlibDatabaseDirectory)
        ensureTelegramDirectoryExists(platformConfig.tdlibFilesDirectory)
        _authState.value = TelegramAuthState.Initializing

        val result = activeClient.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = platformConfig.tdlibDatabaseDirectory,
            filesDirectory = platformConfig.tdlibFilesDirectory,
            databaseEncryptionKey = ByteArray(0),
            useFileDatabase = true,
            useChatInfoDatabase = true,
            useMessageDatabase = true,
            useSecretChats = false,
            apiId = creds.apiId,
            apiHash = creds.apiHash,
            systemLanguageCode = "en",
            deviceModel = platformConfig.deviceModel,
            systemVersion = platformConfig.systemVersion,
            applicationVersion = TelegramBuildSecrets.APP_VERSION_NAME
        )
        if (result is TdlResult.Failure) {
            val friendly = TelegramAuthMapper.mapTdLibError(result.code, result.message)
            _authErrors.tryEmit(friendly)
            if (result.message.contains("API_ID", ignoreCase = true) ||
                result.message.contains("API_HASH", ignoreCase = true)
            ) {
                credentialStore.clearRuntimeCredentials()
                _authState.value = TelegramAuthState.WaitingForApiCredentials(friendly)
            }
        }
    }

    private suspend fun fetchCurrentUser() {
        val activeClient = client ?: return
        val result = activeClient.getMe()
        if (result is TdlResult.Success) {
            publishUserSnapshot(result.result)
        }
    }

    private suspend fun clearCachedUser() {
        lastTdUser = null
        trackedPhotoFileIds = emptySet()
        photoMutex.withLock {
            downloadedPhotoPaths.clear()
            requestedPhotoDownloads.clear()
        }
        _currentUser.value = null
    }

    private suspend fun publishUserSnapshot(user: User) {
        lastTdUser = user
        val photo = user.profilePhoto
        val photoFiles = listOfNotNull(photo?.big, photo?.small)
        trackedPhotoFileIds = photoFiles.mapNotNull { file -> file.id.takeIf { it > 0 } }.toSet()

        val activeClient = client
        for (file in photoFiles) {
            if (file.id <= 0) continue
            val localPath = file.local.takeIf { it.isDownloadingCompleted }?.path
                ?.takeIf(::telegramFileExists)
            if (localPath != null) {
                photoMutex.withLock { downloadedPhotoPaths[file.id] = localPath }
            } else if (activeClient != null) {
                val shouldDownload = photoMutex.withLock { requestedPhotoDownloads.add(file.id) }
                if (shouldDownload) {
                    appScope.launch {
                        val downloaded = activeClient.downloadFile(file.id, 16, 0L, 0L, false)
                        if (downloaded is TdlResult.Success && downloaded.result.local.isDownloadingCompleted) {
                            val readyPath = downloaded.result.local.path.takeIf(::telegramFileExists)
                            if (readyPath != null) {
                                photoMutex.withLock { downloadedPhotoPaths[downloaded.result.id] = readyPath }
                                lastTdUser?.let { publishUserSnapshot(it) }
                            }
                        }
                    }
                }
            }
        }

        val resolvedAvatar = photoMutex.withLock {
            photoFiles.firstNotNullOfOrNull { file ->
                downloadedPhotoPaths[file.id]?.takeIf(::telegramFileExists)
            }
        }
        _currentUser.value = user.toSessionUser(resolvedAvatar)
    }

    private suspend fun runAuthRequest(block: suspend () -> Any?): Result<Unit> {
        return try {
            withTimeout(AUTH_REQUEST_TIMEOUT_MS) {
                block()
            }
            Result.success(Unit)
        } catch (e: TdlibRequestException) {
            val friendly = TelegramAuthMapper.mapTdLibError(e.code, e.message)
            Result.failure(IllegalStateException(friendly, e))
        } catch (e: Exception) {
            val friendly = e.message?.takeIf { it.isNotBlank() }
                ?: "Telegram request failed. Check your connection and retry."
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    private fun reportError(code: Int, rawMessage: String?) {
        val friendly = TelegramAuthMapper.mapTdLibError(code, rawMessage)
        _authErrors.tryEmit(friendly)
        logger.e { "TDLib error $code: $rawMessage" }
    }

    private fun User.toSessionUser(avatarPath: String? = null): TelegramSessionUser {
        val resolvedUsername = usernames?.editableUsername?.takeIf { it.isNotBlank() }
            ?: usernames?.activeUsernames?.firstOrNull { it.isNotBlank() }
        return TelegramSessionUser(
            id = id,
            firstName = firstName,
            lastName = lastName,
            username = resolvedUsername,
            phoneNumber = phoneNumber.takeIf { it.isNotBlank() },
            avatarPath = avatarPath
        )
    }

    private companion object {
        const val AUTH_REQUEST_TIMEOUT_MS = 20_000L
    }
}

internal class TdlibRequestException(
    val code: Int,
    rawMessage: String?
) : Exception(rawMessage ?: "TDLib error ($code)")
