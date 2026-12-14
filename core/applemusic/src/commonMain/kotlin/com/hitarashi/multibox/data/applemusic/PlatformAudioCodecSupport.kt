package com.hitarashi.multibox.data.applemusic

/** Detects hardware/platform Dolby E-AC-3 decoder capability for variant priority selection. */
expect class PlatformAudioCodecSupport() {
    fun supportsDolbyEac3(): Boolean
}
