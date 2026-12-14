package com.hitarashi.multibox.shared.ui.platform

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import kotlin.coroutines.cancellation.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hitarashi.multibox.data.preferences.AppLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koin.compose.getKoin
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (progress: Float, swipeEdge: Int?) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    PredictiveBackHandler(enabled = enabled) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                onProgress(backEvent.progress, backEvent.swipeEdge)
            }
            onBack()
        } catch (_: CancellationException) {
            onCancel()
        }
    }
}

@Composable
actual fun rememberPlatformColorScheme(darkTheme: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return remember(context, darkTheme) {
        runCatching {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }.getOrNull()
    }
}

@Composable
actual fun rememberSetupPlatformController(
    onPermissionStateUpdated: () -> Unit
): SetupPlatformController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val koin = getKoin()
    val localeBridge = remember(koin) { koin.getOrNull<PlatformLocaleBridge>() }
    val controller = remember(context, localeBridge) {
        AndroidSetupPlatformController(
            context = context,
            localeBridge = localeBridge,
            onPermissionStateUpdated = onPermissionStateUpdated
        )
    }

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        controller.onMediaPermissionResults(results)
    }
    val notificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        controller.onNotificationPermissionResult(granted)
    }
    controller.mediaLauncher = { perms -> mediaLauncher.launch(perms) }
    controller.notificationsLauncher = { perm -> notificationsLauncher.launch(perm) }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.refreshPermissions()
                controller.refreshTime()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                controller.refreshTime()
            }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller.refreshTime()
            delay(30_000L)
        }
    }

    return controller
}

private class AndroidSetupPlatformController(
    private val context: Context,
    private val localeBridge: PlatformLocaleBridge?,
    private val onPermissionStateUpdated: () -> Unit
) : SetupPlatformController {

    private val isTiramisuOrAbove = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    private val isSOrAbove = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    var mediaLauncher: ((Array<String>) -> Unit)? = null
    var notificationsLauncher: ((String) -> Unit)? = null

    override val appDisplayName: String =
        runCatching {
            context.applicationInfo.loadLabel(context.packageManager).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Multibox"

    override val appVersionName: String =
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "0.0.1"

    private val _state = MutableStateFlow(computeSnapshot())
    override val state: StateFlow<SetupPlatformPermissionsState> = _state.asStateFlow()

    private val _currentTimeLabel = MutableStateFlow(formatCurrentTime())
    override val currentTimeLabel: StateFlow<String> = _currentTimeLabel.asStateFlow()

    private fun computeSnapshot(
        audioBlocked: Boolean = false,
        videoBlocked: Boolean = false,
        notificationsBlocked: Boolean = false,
        hasRequestedMediaOnce: Boolean = false,
        hasRequestedNotificationsOnce: Boolean = false
    ): SetupPlatformPermissionsState {
        val audioNow = hasAudioPermissionNow()
        val videoNow = hasVideoPermissionNow()
        val notifNow = hasNotificationsPermissionNow()
        val alarmNow = hasExactAlarmPermissionNow()
        val batteryNow = isIgnoringBatteryOptimizations()
        return SetupPlatformPermissionsState(
            isAndroidRuntime = true,
            hasNotificationsStep = isTiramisuOrAbove,
            hasAlarmsStep = isSOrAbove,
            hasBatteryOptimizationStep = true,
            audioPermissionGranted = audioNow,
            videoPermissionGranted = videoNow,
            notificationsPermissionGranted = notifNow,
            alarmsPermissionGranted = alarmNow,
            batteryOptimizationIgnored = batteryNow,
            audioBlocked = if (audioNow) false else audioBlocked,
            videoBlocked = if (videoNow) false else videoBlocked,
            notificationsBlocked = if (notifNow) false else notificationsBlocked,
            hasRequestedMediaOnce = hasRequestedMediaOnce,
            hasRequestedNotificationsOnce = hasRequestedNotificationsOnce
        )
    }

    override fun refreshPermissions() {
        val prev = _state.value
        _state.value = computeSnapshot(
            audioBlocked = prev.audioBlocked,
            videoBlocked = prev.videoBlocked,
            notificationsBlocked = prev.notificationsBlocked,
            hasRequestedMediaOnce = prev.hasRequestedMediaOnce,
            hasRequestedNotificationsOnce = prev.hasRequestedNotificationsOnce
        )
        onPermissionStateUpdated()
    }

    fun refreshTime() {
        _currentTimeLabel.value = formatCurrentTime()
    }

    fun onMediaPermissionResults(results: Map<String, Boolean>) {
        val activity = context as? Activity
        val audioNow = hasAudioPermissionNow()
        val videoNow = hasVideoPermissionNow()
        val audioPerm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        val newAudioBlocked = if (!audioNow) {
            val canShow = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, audioPerm)
            results.containsKey(audioPerm) && !canShow
        } else false
        val newVideoBlocked = if (!videoNow && isTiramisuOrAbove) {
            val canShow = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_MEDIA_VIDEO)
            results.containsKey(Manifest.permission.READ_MEDIA_VIDEO) && !canShow
        } else if (!videoNow && !isTiramisuOrAbove) {
            val canShow = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_EXTERNAL_STORAGE)
            results.containsKey(Manifest.permission.READ_EXTERNAL_STORAGE) && !canShow
        } else false

        _state.update { prev ->
            computeSnapshot(
                audioBlocked = newAudioBlocked,
                videoBlocked = newVideoBlocked,
                notificationsBlocked = prev.notificationsBlocked,
                hasRequestedMediaOnce = true,
                hasRequestedNotificationsOnce = prev.hasRequestedNotificationsOnce
            )
        }
        onPermissionStateUpdated()
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (!isTiramisuOrAbove) {
            refreshPermissions()
            return
        }
        val activity = context as? Activity
        val grantedNow = granted || hasNotificationsPermissionNow()
        val newNotifBlocked = if (!grantedNow) {
            val canShow = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            )
            !canShow
        } else false

        _state.update { prev ->
            computeSnapshot(
                audioBlocked = prev.audioBlocked,
                videoBlocked = prev.videoBlocked,
                notificationsBlocked = newNotifBlocked,
                hasRequestedMediaOnce = prev.hasRequestedMediaOnce,
                hasRequestedNotificationsOnce = true
            )
        }
        onPermissionStateUpdated()
    }

    override fun requestMediaPermissions(onlyVideo: Boolean, onlyAudio: Boolean) {
        val current = _state.value
        val missing = buildList {
            if (isTiramisuOrAbove) {
                if (onlyAudio) {
                    if (!current.audioPermissionGranted) add(Manifest.permission.READ_MEDIA_AUDIO)
                } else if (onlyVideo) {
                    if (!current.videoPermissionGranted) add(Manifest.permission.READ_MEDIA_VIDEO)
                } else {
                    if (!current.audioPermissionGranted) add(Manifest.permission.READ_MEDIA_AUDIO)
                    if (!current.videoPermissionGranted) add(Manifest.permission.READ_MEDIA_VIDEO)
                }
            } else if (!current.videoPermissionGranted) {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (missing.isEmpty()) {
            refreshPermissions()
            return
        }
        val clickedBlocked = (onlyAudio && current.audioBlocked) ||
            (onlyVideo && current.videoBlocked) ||
            (!onlyAudio && !onlyVideo && !current.videoPermissionGranted && current.videoBlocked)

        if (clickedBlocked) {
            openAppPermissionSettings()
        } else {
            mediaLauncher?.invoke(missing.toTypedArray())
        }
    }

    override fun openAppPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun requestNotificationPermission() {
        if (!isTiramisuOrAbove) return
        if (_state.value.notificationsBlocked) {
            openAppNotificationSettings()
        } else {
            notificationsLauncher?.invoke(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun requestExactAlarmPermission() {
        if (isSOrAbove) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    override fun requestIgnoreBatteryOptimizations(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            openBatteryOptimizationSettingsFallback()
        }
    }

    override fun openBatteryOptimizationSettingsFallback(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    override fun currentLanguageTag(): String {
        if (localeBridge != null) return localeBridge.currentLanguageTag()
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        return AppLanguage.normalize(tags)
    }

    override fun applyLanguageTag(languageTag: String) {
        if (localeBridge != null) {
            localeBridge.applyLanguage(languageTag)
            return
        }
        val normalized = AppLanguage.normalize(languageTag)
        val locales = if (normalized.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(normalized)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    override fun defaultCountryIso(): String {
        val tm = runCatching {
            context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        }.getOrNull()
        val candidates = listOfNotNull(
            tm?.simCountryIso?.takeIf { it.length == 2 },
            tm?.networkCountryIso?.takeIf { it.length == 2 },
            Locale.getDefault().country.takeIf { it.length == 2 }
        )
        return candidates.firstOrNull()?.uppercase(Locale.US) ?: "US"
    }

    private fun hasAudioPermissionNow(): Boolean {
        val perm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasVideoPermissionNow(): Boolean {
        val perm = if (isTiramisuOrAbove) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasNotificationsPermissionNow(): Boolean {
        if (!isTiramisuOrAbove) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasExactAlarmPermissionNow(): Boolean {
        if (!isSOrAbove) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun formatCurrentTime(): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }
}

private object AndroidScreenAwakeCoordinator {
    private val activeRequesters = mutableSetOf<String>()

    fun update(requester: String, keepOn: Boolean, view: android.view.View) {
        if (keepOn) activeRequesters.add(requester) else activeRequesters.remove(requester)
        view.keepScreenOn = activeRequesters.isNotEmpty()
    }
}

@Composable
actual fun PlatformKeepScreenOnEffect(requester: String, enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(requester, enabled, view) {
        AndroidScreenAwakeCoordinator.update(requester, enabled, view)
        onDispose {
            AndroidScreenAwakeCoordinator.update(requester, false, view)
        }
    }
}

actual fun areSystemAnimatorsEnabled(): Boolean = android.animation.ValueAnimator.areAnimatorsEnabled()
