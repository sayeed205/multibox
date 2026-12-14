package com.hitarashi.multibox.shared.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import kotlinx.coroutines.flow.StateFlow
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.language_zh_rCN
import multibox.shared.generated.resources.setcat_language_arabic
import multibox.shared.generated.resources.setcat_language_czech
import multibox.shared.generated.resources.setcat_language_english
import multibox.shared.generated.resources.setcat_language_french
import multibox.shared.generated.resources.setcat_language_german
import multibox.shared.generated.resources.setcat_language_indonesian
import multibox.shared.generated.resources.setcat_language_italian
import multibox.shared.generated.resources.setcat_language_korean
import multibox.shared.generated.resources.setcat_language_norwegian_bokmal
import multibox.shared.generated.resources.setcat_language_portuguese_br
import multibox.shared.generated.resources.setcat_language_russian
import multibox.shared.generated.resources.setcat_language_slovak
import multibox.shared.generated.resources.setcat_language_spanish
import multibox.shared.generated.resources.setcat_language_system
import multibox.shared.generated.resources.setcat_language_turkish
import multibox.shared.generated.resources.setcat_language_vietnamese
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Immutable
data class SetupPlatformPermissionsState(
    val isAndroidRuntime: Boolean = false,
    val hasNotificationsStep: Boolean = false,
    val hasAlarmsStep: Boolean = false,
    val hasBatteryOptimizationStep: Boolean = false,
    val audioPermissionGranted: Boolean = true,
    val videoPermissionGranted: Boolean = true,
    val notificationsPermissionGranted: Boolean = true,
    val alarmsPermissionGranted: Boolean = true,
    val batteryOptimizationIgnored: Boolean = true,
    val audioBlocked: Boolean = false,
    val videoBlocked: Boolean = false,
    val notificationsBlocked: Boolean = false,
    val hasRequestedMediaOnce: Boolean = false,
    val hasRequestedNotificationsOnce: Boolean = false
) {
    val hasAllRequiredPermissions: Boolean
        get() = videoPermissionGranted && (!hasNotificationsStep || notificationsPermissionGranted)
}

interface SetupPlatformController {
    val appDisplayName: String
    val appVersionName: String
    val state: StateFlow<SetupPlatformPermissionsState>
    val currentTimeLabel: StateFlow<String>
    fun refreshPermissions()
    fun requestMediaPermissions(onlyVideo: Boolean = false, onlyAudio: Boolean = false)
    fun openAppPermissionSettings()
    fun requestNotificationPermission()
    fun openAppNotificationSettings()
    fun requestExactAlarmPermission()
    fun requestIgnoreBatteryOptimizations(): Boolean
    fun openBatteryOptimizationSettingsFallback(): Boolean
    fun showToast(message: String)
    fun currentLanguageTag(): String
    fun applyLanguageTag(languageTag: String)
    fun defaultCountryIso(): String
}

interface PlatformLocaleBridge {
    fun currentLanguageTag(): String
    fun applyLanguage(languageTag: String)
}

@Composable
expect fun rememberSetupPlatformController(
    onPermissionStateUpdated: () -> Unit
): SetupPlatformController

@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit
)

@Composable
expect fun PlatformPredictiveBackHandler(
    enabled: Boolean = true,
    onProgress: (progress: Float, swipeEdge: Int?) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
)

@Composable
expect fun PlatformKeepScreenOnEffect(requester: String, enabled: Boolean)

expect fun areSystemAnimatorsEnabled(): Boolean

@Composable
expect fun rememberPlatformColorScheme(darkTheme: Boolean): ColorScheme?

fun AppLanguage.stringResource(): StringResource = when (this) {
    AppLanguage.SYSTEM -> Res.string.setcat_language_system
    AppLanguage.ENGLISH -> Res.string.setcat_language_english
    AppLanguage.ARABIC -> Res.string.setcat_language_arabic
    AppLanguage.CZECH -> Res.string.setcat_language_czech
    AppLanguage.GERMAN -> Res.string.setcat_language_german
    AppLanguage.SPANISH -> Res.string.setcat_language_spanish
    AppLanguage.FRENCH -> Res.string.setcat_language_french
    AppLanguage.INDONESIAN -> Res.string.setcat_language_indonesian
    AppLanguage.ITALIAN -> Res.string.setcat_language_italian
    AppLanguage.KOREAN -> Res.string.setcat_language_korean
    AppLanguage.NORWEGIAN_BOKMAL -> Res.string.setcat_language_norwegian_bokmal
    AppLanguage.RUSSIAN -> Res.string.setcat_language_russian
    AppLanguage.SLOVAK -> Res.string.setcat_language_slovak
    AppLanguage.TURKISH -> Res.string.setcat_language_turkish
    AppLanguage.ZH_RCN -> Res.string.language_zh_rCN
    AppLanguage.VIETNAMESE -> Res.string.setcat_language_vietnamese
    AppLanguage.PORTUGUESE_BR -> Res.string.setcat_language_portuguese_br
}

@Composable
fun rememberLanguageOptionsMap(): Map<String, String> {
    val systemLabel = stringResource(AppLanguage.SYSTEM.stringResource())
    val others = AppLanguage.entries
        .filter { it != AppLanguage.SYSTEM }
        .map { it.tag to stringResource(it.stringResource()) }
        .sortedBy { it.second.lowercase() }
    val result = LinkedHashMap<String, String>(others.size + 1)
    result[AppLanguage.SYSTEM.tag] = systemLabel
    others.forEach { (tag, label) -> result[tag] = label }
    return result
}

fun BackupSection.materialSymbol(): MaterialSymbol = when (this) {
    BackupSection.PLAYLISTS -> MaterialSymbols.PlaylistPlay
    BackupSection.GLOBAL_SETTINGS -> MaterialSymbols.Settings
    BackupSection.FAVORITES -> MaterialSymbols.Favorite
    BackupSection.LYRICS -> MaterialSymbols.Lyrics
    BackupSection.SEARCH_HISTORY -> MaterialSymbols.Search
    BackupSection.TRANSITIONS -> MaterialSymbols.Equalizer
    BackupSection.ENGAGEMENT_STATS -> MaterialSymbols.BarChart
    BackupSection.PLAYBACK_HISTORY -> MaterialSymbols.Schedule
    BackupSection.QUICK_FILL -> MaterialSymbols.Tune
    BackupSection.ARTIST_IMAGES -> MaterialSymbols.Person
    BackupSection.EQUALIZER -> MaterialSymbols.SurroundSound
    BackupSection.AUDIO_BOOKMARKS -> MaterialSymbols.Bookmark
}
