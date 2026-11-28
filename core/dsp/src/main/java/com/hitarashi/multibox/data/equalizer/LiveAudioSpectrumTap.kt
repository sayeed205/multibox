package com.hitarashi.multibox.data.equalizer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-light real-time 19-band PCM spectrum analyzer fed directly from [EqualizerAudioSink].
 *
 * When no UI observer is subscribed to [spectrumFlow], analysis is skipped completely so playback
 * and bit-exact DSP passthrough pay zero extra CPU cost.
 */
@OptIn(UnstableApi::class)
class LiveAudioSpectrumTap(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _spectrumFlow = MutableStateFlow(FloatArray(BAND_COUNT) { RESTING_LEVEL })
    val spectrumFlow: StateFlow<FloatArray> = _spectrumFlow.asStateFlow()

    private val lock = Any()
    private val window = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos((2.0 * PI * i) / (FFT_SIZE - 1)))
    }
    private val real = DoubleArray(FFT_SIZE)
    private val imag = DoubleArray(FFT_SIZE)
    private val magnitudes = DoubleArray(FFT_SIZE / 2)
    private val smoothed = FloatArray(BAND_COUNT) { RESTING_LEVEL }
    private val neighborScratch = FloatArray(BAND_COUNT)
    private var lastPublishMs = 0L

    val hasConsumers: Boolean
        get() = _spectrumFlow.subscriptionCount.value > 0

    /**
     * Reads a non-destructive mono slice from [buffer] (preserving its position and limit),
     * computes a 256-point radix-2 FFT, and publishes 19 logarithmically spaced bands at up to
     * ~45 Hz whenever at least one UI collector is active.
     */
    fun onPcmBuffer(
        buffer: ByteBuffer,
        encoding: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        if (!hasConsumers || channelCount <= 0 || sampleRateHz <= 0) return
        val sampleBytes = bytesPerSample(encoding)
        if (sampleBytes <= 0) return

        val remainingBytes = buffer.remaining()
        val totalFrames = remainingBytes / (sampleBytes * channelCount)
        if (totalFrames < 16) return

        val nowMs = clockMs()
        synchronized(lock) {
            if (nowMs - lastPublishMs < MIN_PUBLISH_INTERVAL_MS) return

            val source = buffer.duplicate().order(
                if (isBigEndian(encoding)) ByteOrder.BIG_ENDIAN else ByteOrder.nativeOrder()
            )
            val base = buffer.position()
            sampleMonoWindow(
                source = source,
                base = base,
                encoding = encoding,
                sampleBytes = sampleBytes,
                channelCount = channelCount,
                totalFrames = totalFrames
            )

            computeFftInPlace(real, imag)

            val halfSize = FFT_SIZE / 2
            val invSize = 2.0 / FFT_SIZE
            for (bin in 1 until halfSize) {
                val re = real[bin]
                val im = imag[bin]
                magnitudes[bin] = sqrt(re * re + im * im) * invSize
            }

            extractBands(
                magnitudes = magnitudes,
                sampleRateHz = sampleRateHz,
                out = neighborScratch
            )

            // Light spatial smoothing + fast-attack / graceful-decay temporal filter.
            val next = FloatArray(BAND_COUNT)
            for (i in 0 until BAND_COUNT) {
                val left = neighborScratch.getOrElse(i - 1) { neighborScratch[i] }
                val center = neighborScratch[i]
                val right = neighborScratch.getOrElse(i + 1) { neighborScratch[i] }
                val blended = (0.22f * left + 0.56f * center + 0.22f * right).coerceIn(RESTING_LEVEL, 1f)
                val prev = smoothed[i]
                val coeff = if (blended > prev) ATTACK_ALPHA else DECAY_ALPHA
                val updated = (prev + (blended - prev) * coeff).coerceIn(RESTING_LEVEL, 1f)
                smoothed[i] = updated
                next[i] = updated
            }
            lastPublishMs = nowMs
            _spectrumFlow.value = next
        }
    }

    /** Clears active energy back to resting bars (e.g. on seek, flush, or sink reset). */
    fun reset() {
        synchronized(lock) {
            var changed = false
            for (i in 0 until BAND_COUNT) {
                if (smoothed[i] != RESTING_LEVEL) {
                    smoothed[i] = RESTING_LEVEL
                    changed = true
                }
            }
            lastPublishMs = 0L
            if (changed) {
                _spectrumFlow.value = FloatArray(BAND_COUNT) { RESTING_LEVEL }
            }
        }
    }

    private fun sampleMonoWindow(
        source: ByteBuffer,
        base: Int,
        encoding: Int,
        sampleBytes: Int,
        channelCount: Int,
        totalFrames: Int
    ) {
        val frameStrideBytes = sampleBytes * channelCount
        val sampledFrames = minOf(FFT_SIZE, totalFrames)
        // Read contiguous frames without striding so high frequencies never alias down into bass bins.
        val startFrame = ((totalFrames - sampledFrames) / 2).coerceAtLeast(0)
        val bigEndian = isBigEndian(encoding)

        for (i in 0 until FFT_SIZE) {
            if (i >= sampledFrames) {
                real[i] = 0.0
                imag[i] = 0.0
                continue
            }
            val frameOffset = base + (startFrame + i) * frameStrideBytes
            var sum = 0.0
            for (ch in 0 until channelCount) {
                sum += readNormalizedSample(source, frameOffset + ch * sampleBytes, encoding, bigEndian)
            }
            real[i] = (sum / channelCount) * window[i]
            imag[i] = 0.0
        }
    }

    companion object {
        const val BAND_COUNT = 19
        const val RESTING_LEVEL = 0.12f

        private const val FFT_SIZE = 512
        private const val MIN_PUBLISH_INTERVAL_MS = 22L
        private const val ATTACK_ALPHA = 0.58f
        private const val DECAY_ALPHA = 0.24f
        private const val MIN_FREQ_HZ = 65.0
        private const val MAX_FREQ_HZ = 12_000.0

        private fun extractBands(
            magnitudes: DoubleArray,
            sampleRateHz: Int,
            out: FloatArray
        ) {
            val maxNyquistFreq = (sampleRateHz * 0.45).coerceAtLeast(MIN_FREQ_HZ * 2.0)
            val topFreq = minOf(MAX_FREQ_HZ, maxNyquistFreq)
            val logMin = ln(MIN_FREQ_HZ)
            val logSpan = ln(topFreq) - logMin
            val maxBin = magnitudes.lastIndex
            val stepLog = logSpan / (BAND_COUNT - 1)

            for (band in 0 until BAND_COUNT) {
                val centerLog = logMin + band * stepLog
                val lowFreq = kotlin.math.exp(centerLog - stepLog * 0.5)
                val highFreq = kotlin.math.exp(centerLog + stepLog * 0.5)
                val exactLowBin = ((lowFreq * FFT_SIZE) / sampleRateHz).coerceIn(1.0, maxBin.toDouble())
                val exactHighBin = ((highFreq * FFT_SIZE) / sampleRateHz).coerceIn(exactLowBin, maxBin.toDouble())

                val binStart = exactLowBin.toInt().coerceIn(1, maxBin)
                val binEnd = kotlin.math.ceil(exactHighBin).toInt().coerceIn(binStart, maxBin)
                var bandEnergy = 0.0
                for (b in binStart..binEnd) {
                    if (magnitudes[b] > bandEnergy) bandEnergy = magnitudes[b]
                }

                // Compensate natural 1/f roll-off of musical spectra so highs remain responsive.
                val centerT = band.toDouble() / (BAND_COUNT - 1)
                val tiltGain = 1.0 + (centerT.pow(0.85)) * 2.8
                val scaled = log10(1.0 + bandEnergy * 28.0 * tiltGain) / 1.45
                out[band] = scaled.toFloat().coerceIn(RESTING_LEVEL, 1f)
            }
        }

        private fun computeFftInPlace(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tmpR = re[i]; re[i] = re[j]; re[j] = tmpR
                    val tmpI = im[i]; im[i] = im[j]; im[j] = tmpI
                }
            }

            var len = 2
            while (len <= n) {
                val angle = -2.0 * PI / len
                val wLenR = cos(angle)
                val wLenI = sin(angle)
                var i = 0
                while (i < n) {
                    var wR = 1.0
                    var wI = 0.0
                    val half = len shr 1
                    for (k in 0 until half) {
                        val uR = re[i + k]
                        val uI = im[i + k]
                        val vIdx = i + k + half
                        val vR = re[vIdx] * wR - im[vIdx] * wI
                        val vI = re[vIdx] * wI + im[vIdx] * wR
                        re[i + k] = uR + vR
                        im[i + k] = uI + vI
                        re[vIdx] = uR - vR
                        im[vIdx] = uI - vI
                        val nextWR = wR * wLenR - wI * wLenI
                        wI = wR * wLenI + wI * wLenR
                        wR = nextWR
                    }
                    i += len
                }
                len = len shl 1
            }
        }

        private fun readNormalizedSample(
            source: ByteBuffer,
            offset: Int,
            encoding: Int,
            bigEndian: Boolean
        ): Double = when (encoding) {
            C.ENCODING_PCM_8BIT -> ((source.get(offset).toInt() and 0xFF) - 128) / 128.0
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN ->
                source.getShort(offset) / 32_768.0
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                val low = if (bigEndian) source.get(offset + 2) else source.get(offset)
                val high = if (bigEndian) source.get(offset) else source.get(offset + 2)
                val bits = (high.toInt() shl 16) or
                    ((source.get(offset + 1).toInt() and 0xFF) shl 8) or
                    (low.toInt() and 0xFF)
                bits / 8_388_608.0
            }
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN ->
                source.getInt(offset) / 2_147_483_648.0
            C.ENCODING_PCM_FLOAT -> source.getFloat(offset).toDouble()
            C.ENCODING_PCM_DOUBLE -> source.getDouble(offset)
            else -> 0.0
        }

        private fun isBigEndian(encoding: Int): Boolean =
            encoding == C.ENCODING_PCM_16BIT_BIG_ENDIAN ||
                encoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN ||
                encoding == C.ENCODING_PCM_32BIT_BIG_ENDIAN

        private fun bytesPerSample(encoding: Int): Int = when (encoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
            C.ENCODING_PCM_DOUBLE -> 8
            else -> 0
        }
    }
}
