package com.hitarashi.multibox.shared.ui.platform

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.hitarashi.multibox.shared.di.AndroidVideoPlatformDelegate
import com.hitarashi.multibox.shared.di.VideoOrientationController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.compose.koinInject

private class AndroidVideoPlayerPlatformController(
    private val context: Context,
    private val videoDelegate: AndroidVideoPlatformDelegate?,
    private val orientationController: VideoOrientationController?
) : VideoPlayerPlatformController {

    private val activity: Activity? get() = context as? Activity
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val maxVolume: Int =
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private val fallbackChapters = MutableStateFlow<List<VideoChapter>>(emptyList())
    private val fallbackTracks = MutableStateFlow<List<PlayerSubtitleTrack>>(emptyList())

    override val is24HourClock: Boolean
        get() = DateFormat.is24HourFormat(context)

    override val initialBrightnessFraction: Float
        get() {
            val attr = activity?.window?.attributes?.screenBrightness ?: -1f
            return if (attr in 0f..1f) attr else runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
            }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
        }

    override val initialVolumeFraction: Float
        get() = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume

    override val chapters: StateFlow<List<VideoChapter>>
        get() = videoDelegate?.chapters ?: fallbackChapters.asStateFlow()

    override val embeddedSubtitleTracks: StateFlow<List<PlayerSubtitleTrack>>
        get() = videoDelegate?.embeddedSubtitleTracks ?: fallbackTracks.asStateFlow()

    override fun setBrightness(fraction: Float) {
        val clamped = fraction.coerceIn(0.02f, 1f)
        activity?.window?.let { win ->
            val params = win.attributes
            params.screenBrightness = clamped
            win.attributes = params
        }
    }

    override fun setVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val step = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
    }

    override fun enterPlayerMode(isLandscape: Boolean) {
        val act = activity ?: return
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        orientationController?.applyVideoOrientation(act, isLandscape)
    }

    override fun updateOrientation(isLandscape: Boolean) {
        val act = activity ?: return
        orientationController?.applyVideoOrientation(act, isLandscape)
    }

    override fun exitPlayerMode() {
        val act = activity ?: return
        orientationController?.exitVideoOrientation(act)
        WindowCompat.getInsetsController(act.window, act.window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    override fun applyResizeMode(mode: VideoResizeMode) {
        videoDelegate?.applyResizeMode(mode)
    }

    override fun applySubtitleScale(scale: Float, fractionalTextSize: Float) {
        videoDelegate?.applySubtitleScale(scale, fractionalTextSize)
    }

    override fun preparePreferredSubtitleLanguages(
        bundleHasSubtitle: Boolean,
        preferredLangs: List<String>
    ) {
        videoDelegate?.preparePreferredSubtitleLanguages(bundleHasSubtitle, preferredLangs)
    }

    override fun selectEmbeddedSubtitleTrack(track: PlayerSubtitleTrack) {
        videoDelegate?.selectEmbeddedSubtitleTrack(track)
    }

    override fun setEmbeddedSubtitlesDisabled(disabled: Boolean) {
        videoDelegate?.setEmbeddedSubtitlesDisabled(disabled)
    }

    override fun retryPlayback() {
        videoDelegate?.retryPlayback()
    }
}

@Composable
actual fun rememberVideoPlayerPlatformController(): VideoPlayerPlatformController {
    val context = LocalContext.current
    val videoDelegate: AndroidVideoPlatformDelegate? = koinInject()
    val orientationController: VideoOrientationController? = koinInject()
    return remember(context, videoDelegate, orientationController) {
        AndroidVideoPlayerPlatformController(context, videoDelegate, orientationController)
    }
}
