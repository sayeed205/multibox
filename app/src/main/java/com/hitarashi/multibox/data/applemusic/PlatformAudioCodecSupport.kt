package com.hitarashi.multibox.data.applemusic

import android.media.MediaCodecList
import android.media.MediaFormat
import javax.inject.Inject
import javax.inject.Singleton

/** Detects hardware/platform Dolby E-AC-3 decoder capability for variant priority selection. */
@Singleton
class PlatformAudioCodecSupport @Inject constructor() {
    private val dolbyEac3Supported: Boolean by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codecInfo ->
                !codecInfo.isEncoder && runCatching {
                    codecInfo.supportedTypes.any { mimeType ->
                        mimeType.equals(MediaFormat.MIMETYPE_AUDIO_EAC3, ignoreCase = true) ||
                            mimeType.equals(MediaFormat.MIMETYPE_AUDIO_EAC3_JOC, ignoreCase = true)
                    }
                }.getOrDefault(false)
            }
        }.getOrDefault(false)
    }

    fun supportsDolbyEac3(): Boolean = dolbyEac3Supported
}
