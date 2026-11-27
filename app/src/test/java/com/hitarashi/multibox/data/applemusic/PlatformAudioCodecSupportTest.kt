package com.hitarashi.multibox.data.applemusic

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkConstructor
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class PlatformAudioCodecSupportTest {

    @AfterEach
    fun tearDown() {
        unmockkConstructor(MediaCodecList::class)
    }

    @Test
    fun `detects Dolby E-AC-3 decoder when non-encoder advertises eac3 mime`() {
        val encoder = mockk<MediaCodecInfo> {
            every { isEncoder } returns true
            every { supportedTypes } returns arrayOf(MediaFormat.MIMETYPE_AUDIO_EAC3)
        }
        val aacDecoder = mockk<MediaCodecInfo> {
            every { isEncoder } returns false
            every { supportedTypes } returns arrayOf(MediaFormat.MIMETYPE_AUDIO_AAC)
        }
        val eac3Decoder = mockk<MediaCodecInfo> {
            every { isEncoder } returns false
            every { supportedTypes } returns arrayOf(MediaFormat.MIMETYPE_AUDIO_EAC3_JOC)
        }

        mockkConstructor(MediaCodecList::class)
        every { anyConstructed<MediaCodecList>().codecInfos } returns arrayOf(encoder, aacDecoder, eac3Decoder)

        assertThat(PlatformAudioCodecSupport().supportsDolbyEac3()).isTrue()
    }

    @Test
    fun `returns false when only encoders or non-Dolby decoders exist or codec listing fails`() {
        mockkConstructor(MediaCodecList::class)
        every { anyConstructed<MediaCodecList>().codecInfos } throws RuntimeException("Audio service dead")

        assertThat(PlatformAudioCodecSupport().supportsDolbyEac3()).isFalse()
    }
}
