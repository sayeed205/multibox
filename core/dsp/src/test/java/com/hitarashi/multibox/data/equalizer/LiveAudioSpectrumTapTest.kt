package com.hitarashi.multibox.data.equalizer

import androidx.media3.common.C
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class LiveAudioSpectrumTapTest {

    @Test
    fun noConsumers_skipsAnalysisAndLeavesBufferUntouched() {
        var nowMs = 100L
        val tap = LiveAudioSpectrumTap(clockMs = { nowMs })
        val pcm = sinePcm16(freqHz = 220.0, sampleRate = 48_000, frames = 512, amplitude = 0.8)
        val initialPos = pcm.position()
        val initialLimit = pcm.limit()

        tap.onPcmBuffer(pcm, C.ENCODING_PCM_16BIT, channelCount = 2, sampleRateHz = 48_000)

        assertThat(pcm.position()).isEqualTo(initialPos)
        assertThat(pcm.limit()).isEqualTo(initialLimit)
        assertThat(tap.spectrumFlow.value.toList()).containsExactlyElementsIn(
            List(LiveAudioSpectrumTap.BAND_COUNT) { LiveAudioSpectrumTap.RESTING_LEVEL }
        )
    }

    @Test
    fun subscribedConsumer_produces19SpectralBandsRespondingToToneAndResettingOnFlush() = runTest {
        var nowMs = 100L
        val tap = LiveAudioSpectrumTap(clockMs = { nowMs })
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            tap.spectrumFlow.collect()
        }

        val lowBass = sinePcm16(freqHz = 120.0, sampleRate = 48_000, frames = 1024, amplitude = 0.85)
        val initialPos = lowBass.position()
        tap.onPcmBuffer(lowBass, C.ENCODING_PCM_16BIT, channelCount = 2, sampleRateHz = 48_000)

        assertThat(lowBass.position()).isEqualTo(initialPos)
        val bassBands = tap.spectrumFlow.value
        assertThat(bassBands).hasLength(LiveAudioSpectrumTap.BAND_COUNT)
        assertThat(bassBands.take(6).max()).isGreaterThan(bassBands.takeLast(4).max())

        nowMs += 50L
        val highTone = sinePcm16(freqHz = 6_000.0, sampleRate = 48_000, frames = 1024, amplitude = 0.85)
        repeat(4) {
            nowMs += 50L
            tap.onPcmBuffer(highTone, C.ENCODING_PCM_16BIT, channelCount = 2, sampleRateHz = 48_000)
        }
        val highBands = tap.spectrumFlow.value
        assertThat(highBands.drop(10).max()).isGreaterThan(LiveAudioSpectrumTap.RESTING_LEVEL + 0.1f)

        tap.reset()
        assertThat(tap.spectrumFlow.value.toList()).containsExactlyElementsIn(
            List(LiveAudioSpectrumTap.BAND_COUNT) { LiveAudioSpectrumTap.RESTING_LEVEL }
        )

        collectJob.cancel()
    }

    private fun sinePcm16(
        freqHz: Double,
        sampleRate: Int,
        frames: Int,
        amplitude: Double
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * i / sampleRate) * amplitude * 32_767).toInt()
                .coerceIn(-32_768, 32_767).toShort()
            buf.putShort(sample)
            buf.putShort(sample)
        }
        buf.flip()
        return buf
    }
}
