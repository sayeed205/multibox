package com.hitarashi.multibox.data.update

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class UpdateError {
    CHECK_FAILED,
    NOTHING_PUBLISHED,
    DOWNLOAD_FAILED,
    INVALID_APK,
    NOT_NEWER,
    INSTALL_FAILED,
}

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val channel: UpdateChannel) : UpdateStatus
    data class Available(val release: AppRelease, val requiresReinstall: Boolean) : UpdateStatus
    data class Downloading(val release: AppRelease, val progress: Float?) : UpdateStatus
    data class AwaitingInstallPermission(val release: AppRelease) : UpdateStatus
    data class AwaitingConfirmation(val release: AppRelease, val confirmPayload: Any? = null) : UpdateStatus
    data class Installing(val release: AppRelease) : UpdateStatus
    data class Failed(val error: UpdateError, val release: AppRelease?) : UpdateStatus
}

interface AppUpdateGateway {
    val installedVersionName: String
    val installedChannel: UpdateChannel
    val selectedChannel: Flow<UpdateChannel>
    val autoCheckEnabled: Flow<Boolean>
    val status: StateFlow<UpdateStatus>
    fun checkNow()
    fun setChannel(channel: UpdateChannel)
    fun setAutoCheck(enabled: Boolean)
    fun downloadAndInstall()
    fun cancel()
    fun dismiss()
    fun canRequestPackageInstalls(): Boolean = false
    fun resumeInstall() {}
}
