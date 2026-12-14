package com.hitarashi.multibox.data.equalizer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads a non-destructive mono slice from an Android Media3 PCM [ByteBuffer] (preserving its position
 * and limit) and feeds it into [LiveAudioSpectrumTap].
 */
@OptIn(UnstableApi::class)
fun LiveAudioSpectrumTap.onPcmBuffer(
    buffer: ByteBuffer,
    encoding: Int,
    channelCount: Int,
    sampleRateHz: Int
) {
    if (!hasConsumers || channelCount <= 0 || sampleRateHz <= 0) return
    val sampleBytes = bytesPerSample(encoding)
    if (sampleBytes <= 0) return

    val totalFrames = buffer.remaining() / (sampleBytes * channelCount)
    if (totalFrames < LiveAudioSpectrumTap.MIN_FRAMES) return

    val bigEndian = isBigEndian(encoding)
    val source = buffer.duplicate().order(
        if (bigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.nativeOrder()
    )
    val base = buffer.position()
    val sampledFrames = minOf(LiveAudioSpectrumTap.FFT_SIZE, totalFrames)
    val startFrame = ((totalFrames - sampledFrames) / 2).coerceAtLeast(0)
    val frameStrideBytes = sampleBytes * channelCount

    publishMonoSamples(
        sampledFrames = sampledFrames,
        sampleRateHz = sampleRateHz
    ) { frameIdx ->
        val frameOffset = base + (startFrame + frameIdx) * frameStrideBytes
        var sum = 0.0
        for (ch in 0 until channelCount) {
            sum += readNormalizedSample(source, frameOffset + ch * sampleBytes, encoding, bigEndian)
        }
        sum / channelCount
    }
}

@OptIn(UnstableApi::class)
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

@OptIn(UnstableApi::class)
private fun isBigEndian(encoding: Int): Boolean =
    encoding == C.ENCODING_PCM_16BIT_BIG_ENDIAN ||
        encoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN ||
        encoding == C.ENCODING_PCM_32BIT_BIG_ENDIAN

@OptIn(UnstableApi::class)
private fun bytesPerSample(encoding: Int): Int = when (encoding) {
    C.ENCODING_PCM_8BIT -> 1
    C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
    C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
    C.ENCODING_PCM_DOUBLE -> 8
    else -> 0
}
