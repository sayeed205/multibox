package com.hitarashi.multibox.core.telegram

import android.content.Context
import android.os.Build
import com.hitarashi.multibox.core.model.di.ApplicationScope
import com.hitarashi.multibox.core.model.telegram.TelegramApiCredentials
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TdlibAuthGateway @Inject internal constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val appScope: CoroutineScope,
    private val credentialStore: TelegramCredentialStore
) : TelegramAuthGateway {

    private companion object {
        private const val AUTH_REQUEST_TIMEOUT_MS = 20_000L

        private fun resolveDeviceModel(): String {
            val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
            val model = Build.MODEL?.trim().orEmpty()
            return when {
                model.isBlank() -> "Android"
                manufacturer.isBlank() || model.startsWith(manufacturer, ignoreCase = true) -> model
                else -> "$manufacturer $model"
            }
        }

        @Volatile
        private var nativeLoaded = false

        private fun ensureNativeLibraryLoaded(): Boolean {
            if (nativeLoaded) return true
            return try {
                System.loadLibrary("tdjni")
                nativeLoaded = true
                true
            } catch (e: UnsatisfiedLinkError) {
                Timber.e(e, "Failed to load TDLib native library (tdjni)")
                false
            }
        }
    }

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

    private val _updates = MutableSharedFlow<TdApi.Object>(extraBufferCapacity = 64)
    internal val updates: SharedFlow<TdApi.Object> = _updates.asSharedFlow()

    private val _chatFolders = MutableStateFlow<List<TdApi.ChatFolderInfo>>(emptyList())
    internal val chatFolders: StateFlow<List<TdApi.ChatFolderInfo>> = _chatFolders.asStateFlow()

    override val hasBuildCredentials: Boolean
        get() = credentialStore.hasBuildCredentials

    @Volatile
    private var client: Client? = null

    @Volatile
    private var waitingForTdlibParams = false

    @Volatile
    private var recreateClientAfterClose = false

    @Volatile
    private var lastTdUser: TdApi.User? = null

    @Volatile
    private var trackedPhotoFileIds: Set<Int> = emptySet()

    private val downloadedPhotoPaths = ConcurrentHashMap<Int, String>()
    private val requestedPhotoDownloads = ConcurrentHashMap.newKeySet<Int>()

    private val updateHandler = Client.ResultHandler { update ->
        when (update) {
            is TdApi.UpdateAuthorizationState -> handleAuthorizationUpdate(update.authorizationState)
            is TdApi.UpdateChatFolders -> {
                _chatFolders.value = update.chatFolders?.toList().orEmpty()
                _updates.tryEmit(update)
            }
            is TdApi.UpdateUser -> {
                val activeId = _currentUser.value?.id
                if (activeId == null || activeId == update.user.id) {
                    publishUserSnapshot(update.user)
                }
                _updates.tryEmit(update)
            }
            is TdApi.UpdateFile -> {
                val file = update.file
                if (file != null &&
                    file.id in trackedPhotoFileIds &&
                    file.local?.isDownloadingCompleted == true
                ) {
                    val path = file.local?.path?.takeIf { it.isNotBlank() && File(it).exists() }
                    if (path != null) {
                        downloadedPhotoPaths[file.id] = path
                        lastTdUser?.let(::publishUserSnapshot)
                    }
                }
                _updates.tryEmit(update)
            }
            is TdApi.Update -> _updates.tryEmit(update)
            is TdApi.Error -> reportError(update.code, update.message)
        }
    }

    override suspend fun ensureInitialized(overrideCredentials: TelegramApiCredentials?) {
        if (!ensureNativeLibraryLoaded()) {
            _authErrors.tryEmit("Native Telegram library could not be loaded on this device.")
            return
        }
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
            val settings = TdApi.PhoneNumberAuthenticationSettings()
            sendRequest<TdApi.Ok>(TdApi.SetAuthenticationPhoneNumber(normalized, settings))
        }
    }

    override suspend fun checkAuthenticationCode(code: String): Result<Unit> {
        val cleaned = code.filter(Char::isDigit)
        if (cleaned.length < 4) {
            return Result.failure(IllegalArgumentException("Enter the verification code sent to your Telegram app."))
        }
        return runAuthRequest {
            sendRequest<TdApi.Ok>(TdApi.CheckAuthenticationCode(cleaned))
        }
    }

    override suspend fun resendAuthenticationCode(): Result<Unit> {
        return runAuthRequest {
            sendRequest<TdApi.Ok>(TdApi.ResendAuthenticationCode())
        }
    }

    override suspend fun checkAuthenticationPassword(password: String): Result<Unit> {
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your two-step verification password."))
        }
        return runAuthRequest {
            sendRequest<TdApi.Ok>(TdApi.CheckAuthenticationPassword(password))
        }
    }

    override suspend fun logout(): Result<Unit> {
        clearCachedUser()
        recreateClientAfterClose = true
        return runAuthRequest {
            sendRequest<TdApi.Ok>(TdApi.LogOut())
        }
    }

    override suspend fun fetchUserAvatarPath(userId: Long): String? {
        if (userId <= 0L) return null
        return withTimeoutOrNull(4_000L) {
            runCatching {
                val user = sendRequest<TdApi.User>(TdApi.GetUser(userId))
                val photo = user.profilePhoto ?: return@runCatching null
                val candidates = listOfNotNull(photo.big, photo.small)
                for (file in candidates) {
                    if (file.id <= 0) continue
                    val cached = downloadedPhotoPaths[file.id]?.takeIf { File(it).exists() }
                    if (cached != null) return@runCatching cached
                    val ready = file.local?.takeIf { it.isDownloadingCompleted }?.path
                        ?.takeIf { it.isNotBlank() && File(it).exists() }
                    if (ready != null) {
                        downloadedPhotoPaths[file.id] = ready
                        return@runCatching ready
                    }
                }
                val target = candidates.firstOrNull { it.id > 0 } ?: return@runCatching null
                val downloaded = sendRequest<TdApi.File>(
                    TdApi.DownloadFile(target.id, 16, 0L, 0L, true)
                )
                downloaded.local?.takeIf { it.isDownloadingCompleted }?.path
                    ?.takeIf { it.isNotBlank() && File(it).exists() }
                    ?.also { downloadedPhotoPaths[target.id] = it }
            }.getOrNull()
        }
    }

    internal suspend fun <T : TdApi.Object> sendRequest(function: TdApi.Function<*>): T =
        suspendCancellableCoroutine { continuation ->
            val activeClient = client
            if (activeClient == null) {
                continuation.resumeWith(
                    Result.failure(IllegalStateException("Telegram client is not initialized."))
                )
                return@suspendCancellableCoroutine
            }
            activeClient.send(function) { result ->
                if (result is TdApi.Error) {
                    reportError(result.code, result.message)
                    continuation.resumeWith(
                        Result.failure(TdlibRequestException(result.code, result.message))
                    )
                } else {
                    @Suppress("UNCHECKED_CAST")
                    continuation.resumeWith(Result.success(result as T))
                }
            }
        }

    @Synchronized
    private fun ensureClientCreated(): Client? {
        client?.let { return it }
        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        } catch (e: Exception) {
            Timber.w(e, "Failed to set TDLib log verbosity")
        }
        return Client.create(updateHandler, null, null).also { client = it }
    }

    private fun handleAuthorizationUpdate(tdState: TdApi.AuthorizationState) {
        when (tdState) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                waitingForTdlibParams = true
                appScope.launch {
                    val activeClient = client ?: return@launch
                    sendTdlibParameters(activeClient, override = null)
                }
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.WaitingForPhoneNumber
            }
            is TdApi.AuthorizationStateWaitCode -> {
                waitingForTdlibParams = false
                val info = tdState.codeInfo
                val phone = info?.phoneNumber
                val (codeLength, deliveryLabel, codeHint) = when (val type = info?.type) {
                    is TdApi.AuthenticationCodeTypeTelegramMessage -> Triple(
                        type.length.coerceIn(4, 8),
                        "Telegram app",
                        "We've sent the code to the Telegram app on your other device."
                    )
                    is TdApi.AuthenticationCodeTypeSms -> Triple(
                        type.length.coerceIn(4, 8),
                        "SMS",
                        if (!phone.isNullOrBlank()) "We've sent an SMS with an activation code to $phone."
                        else "We've sent an activation code via SMS."
                    )
                    is TdApi.AuthenticationCodeTypeFragment -> Triple(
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
                    phoneNumber = phone,
                    codeLength = codeLength,
                    timeoutSeconds = info?.timeout ?: 0
                )
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.WaitingForPassword(
                    passwordHint = tdState.passwordHint.orEmpty(),
                    hasRecoveryEmail = tdState.hasRecoveryEmailAddress
                )
            }
            is TdApi.AuthorizationStateReady -> {
                waitingForTdlibParams = false
                _authState.value = TelegramAuthState.Ready
                fetchCurrentUser()
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = TelegramAuthState.LoggingOut
            }
            is TdApi.AuthorizationStateClosing -> {
                _authState.value = TelegramAuthState.Initializing
            }
            is TdApi.AuthorizationStateClosed -> {
                waitingForTdlibParams = false
                client = null
                clearCachedUser()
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
        activeClient: Client,
        override: TelegramApiCredentials?
    ) {
        val creds = credentialStore.resolveCredentials(override)
        if (creds == null) {
            _authState.value = TelegramAuthState.WaitingForApiCredentials()
            return
        }
        val databaseDirectory = File(context.filesDir, "tdlib").apply { mkdirs() }.absolutePath
        val filesDirectory = File(context.filesDir, "tdlib_files").apply { mkdirs() }.absolutePath
        _authState.value = TelegramAuthState.Initializing

        activeClient.send(
            TdApi.SetTdlibParameters(
                false,
                databaseDirectory,
                filesDirectory,
                null,
                true,
                true,
                true,
                false,
                creds.apiId,
                creds.apiHash,
                "en",
                resolveDeviceModel(),
                Build.VERSION.RELEASE ?: "Android",
                BuildConfig.APP_VERSION_NAME
            )
        ) { result ->
            if (result is TdApi.Error) {
                val friendly = TelegramAuthMapper.mapTdLibError(result.code, result.message)
                _authErrors.tryEmit(friendly)
                if (result.message.contains("API_ID", ignoreCase = true) ||
                    result.message.contains("API_HASH", ignoreCase = true)
                ) {
                    appScope.launch { credentialStore.clearRuntimeCredentials() }
                    _authState.value = TelegramAuthState.WaitingForApiCredentials(friendly)
                }
            }
        }
    }

    private fun fetchCurrentUser() {
        val activeClient = client ?: return
        activeClient.send(TdApi.GetMe()) { result ->
            if (result is TdApi.User) {
                publishUserSnapshot(result)
            }
        }
    }

    private fun clearCachedUser() {
        lastTdUser = null
        trackedPhotoFileIds = emptySet()
        downloadedPhotoPaths.clear()
        requestedPhotoDownloads.clear()
        _currentUser.value = null
    }

    private fun publishUserSnapshot(user: TdApi.User) {
        lastTdUser = user
        val photo = user.profilePhoto
        val photoFiles = listOfNotNull(photo?.big, photo?.small)
        trackedPhotoFileIds = photoFiles.mapNotNull { file -> file.id.takeIf { it > 0 } }.toSet()

        val activeClient = client
        for (file in photoFiles) {
            if (file.id <= 0) continue
            val localPath = file.local?.takeIf { it.isDownloadingCompleted }?.path
                ?.takeIf { it.isNotBlank() && File(it).exists() }
            if (localPath != null) {
                downloadedPhotoPaths[file.id] = localPath
            } else if (activeClient != null && requestedPhotoDownloads.add(file.id)) {
                activeClient.send(TdApi.DownloadFile(file.id, 16, 0L, 0L, false)) { downloaded ->
                    if (downloaded is TdApi.File && downloaded.local?.isDownloadingCompleted == true) {
                        val readyPath = downloaded.local?.path
                            ?.takeIf { it.isNotBlank() && File(it).exists() }
                        if (readyPath != null) {
                            downloadedPhotoPaths[downloaded.id] = readyPath
                            lastTdUser?.let(::publishUserSnapshot)
                        }
                    }
                }
            }
        }

        val resolvedAvatar = photoFiles
            .firstNotNullOfOrNull { file ->
                downloadedPhotoPaths[file.id]?.takeIf { File(it).exists() }
            }
        _currentUser.value = user.toSessionUser(resolvedAvatar)
    }

    private suspend fun runAuthRequest(block: suspend () -> Unit): Result<Unit> {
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
        Timber.e("TDLib error %d: %s", code, rawMessage)
    }

    private fun TdApi.User.toSessionUser(avatarPath: String? = null): TelegramSessionUser {
        val resolvedUsername = usernames?.editableUsername?.takeIf { it.isNotBlank() }
            ?: usernames?.activeUsernames?.firstOrNull { it.isNotBlank() }
        return TelegramSessionUser(
            id = id,
            firstName = firstName.orEmpty(),
            lastName = lastName.orEmpty(),
            username = resolvedUsername,
            phoneNumber = phoneNumber?.takeIf { it.isNotBlank() },
            avatarPath = avatarPath
        )
    }
}

internal class TdlibRequestException(
    val code: Int,
    rawMessage: String?
) : Exception(rawMessage ?: "TDLib error ($code)")
