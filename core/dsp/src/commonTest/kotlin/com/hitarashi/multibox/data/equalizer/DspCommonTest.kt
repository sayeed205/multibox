package com.hitarashi.multibox.data.equalizer

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DspCommonTest {

    @Test
    fun spectrumTapProcessesFloatSamplesInCommonMain() = runTest {
        var nowMs = 100L
        val tap = LiveAudioSpectrumTap(clockMs = { nowMs })
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            tap.spectrumFlow.collect {}
        }

        val frameCount = 512
        val samples = FloatArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val v = (0.7 * sin((2.0 * PI * 1_000.0 * i) / 48_000.0)).toFloat()
            samples[i * 2] = v
            samples[i * 2 + 1] = v
        }

        tap.onPcmSamples(samples = samples, channelCount = 2, sampleRateHz = 48_000)

        val peakBand = tap.spectrumFlow.value.maxOrNull() ?: 0f
        assertTrue(peakBand > LiveAudioSpectrumTap.RESTING_LEVEL)

        tap.reset()
        assertEquals(LiveAudioSpectrumTap.RESTING_LEVEL, tap.spectrumFlow.value.first())
        job.cancel()
    }

    @Test
    fun equalizerDspAndAutoEqProfilesWorkInCommonMain() {
        val dsp = EqualizerDsp()
        dsp.configure(sampleRate = 48_000, channelCount = 2)
        dsp.update(AudioEffectsSettings(equalizerEnabled = true, bandLevelsDb = listOf(4, 2, 0, 0, 0, 0, 0, 0, 2, 4)))
        assertFalse(dsp.isBypassed)

        val buffer = DoubleArray(64) { i -> sin((2.0 * PI * 440.0 * (i / 2)) / 48_000.0) }
        dsp.process(buffer, buffer.size / 2)
        assertTrue(buffer.any { it != 0.0 })
        assertTrue(AutoEqRepository().popularProfiles.isNotEmpty())
    }
}
