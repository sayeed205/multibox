package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.hitarashi.multibox.data.preferences.AppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit
) = Unit

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (progress: Float, swipeEdge: Int?) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) = Unit

@Composable
actual fun PlatformKeepScreenOnEffect(requester: String, enabled: Boolean) = Unit

actual fun areSystemAnimatorsEnabled(): Boolean = true

@Composable
actual fun rememberPlatformColorScheme(darkTheme: Boolean): ColorScheme? = null

@Composable
actual fun rememberSetupPlatformController(
    onPermissionStateUpdated: () -> Unit
): SetupPlatformController {
    val controller = remember { DesktopSetupPlatformController(onPermissionStateUpdated) }
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshTime()
            delay(30_000L)
        }
    }
    return controller
}

private class DesktopSetupPlatformController(
    private val onPermissionStateUpdated: () -> Unit
) : SetupPlatformController {

    private var activeLanguageTag: String = AppLanguage.SYSTEM.tag

    override val appDisplayName: String = "Multibox"
    override val appVersionName: String = "0.0.1"

    private val _state = MutableStateFlow(
        SetupPlatformPermissionsState(
            isAndroidRuntime = false,
            hasNotificationsStep = false,
            hasAlarmsStep = false,
            hasBatteryOptimizationStep = false,
            audioPermissionGranted = true,
            videoPermissionGranted = true,
            notificationsPermissionGranted = true,
            alarmsPermissionGranted = true,
            batteryOptimizationIgnored = true
        )
    )
    override val state: StateFlow<SetupPlatformPermissionsState> = _state.asStateFlow()

    private val _currentTimeLabel = MutableStateFlow(formatNow())
    override val currentTimeLabel: StateFlow<String> = _currentTimeLabel.asStateFlow()

    fun refreshTime() {
        _currentTimeLabel.value = formatNow()
    }

    override fun refreshPermissions() {
        onPermissionStateUpdated()
    }

    override fun requestMediaPermissions(onlyVideo: Boolean, onlyAudio: Boolean) = Unit
    override fun openAppPermissionSettings() = Unit
    override fun requestNotificationPermission() = Unit
    override fun openAppNotificationSettings() = Unit
    override fun requestExactAlarmPermission() = Unit
    override fun requestIgnoreBatteryOptimizations(): Boolean = true
    override fun openBatteryOptimizationSettingsFallback(): Boolean = false
    override fun showToast(message: String) = Unit

    override fun currentLanguageTag(): String = activeLanguageTag

    override fun applyLanguageTag(languageTag: String) {
        val normalized = AppLanguage.normalize(languageTag)
        activeLanguageTag = normalized
        if (normalized.isNotBlank()) {
            Locale.setDefault(Locale.forLanguageTag(normalized))
        }
    }

    override fun defaultCountryIso(): String =
        Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.US) ?: "US"

    private fun formatNow(): String = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
}
