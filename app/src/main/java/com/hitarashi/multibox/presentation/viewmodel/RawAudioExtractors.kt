package com.hitarashi.multibox.presentation.viewmodel

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableBitArray
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Ac3Util
import androidx.media3.extractor.ConstantBitrateSeekMap
import androidx.media3.extractor.DtsUtil
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import java.io.EOFException
import java.util.TreeMap

/**
 * Metadata parsed from the leading header of a single elementary audio sync frame.
 */
@OptIn(UnstableApi::class)
internal data class ParsedSyncAudioFrame(
    val coreFrameSize: Int,
    val sampleCount: Int,
    val bitrate: Int,
    val format: Format,
    val allowCbrSeeking: Boolean = true
)

/**
 * Shared base extractor for raw sync-framed elementary audio streams (DTS / DTS-HD, AC-3 / E-AC-3)
 * that emits a [ConstantBitrateSeekMap] when stream length is known so [MergingMediaSource]
 * resumes and seeks without throwing `Children enabled at different positions.`.
 */
@OptIn(UnstableApi::class)
internal abstract class BaseSyncAudioExtractor : Extractor {
    private var output: ExtractorOutput? = null
    private var trackOutput: TrackOutput? = null
    private var formatEmitted = false
    private var seekMapEmitted = false
    private var firstFramePosition = C.INDEX_UNSET.toLong()
    private var lastSeekPosition = C.INDEX_UNSET.toLong()
    private var seekBaseTimeUs = 0L
    private var emittedSamples = 0L
    private var pendingSeekResync = false
    private var pendingTimelineEvaluation = true
    private var cachedFormat: Format? = null
    private val headerScratch = ByteArray(MAX_HEADER_PEEK_BYTES)
    private val sampleBuffer = ParsableByteArray(INITIAL_FRAME_BUFFER_BYTES)

    protected abstract fun minHeaderBytes(): Int

    protected abstract fun sniffFrameSize(header: ByteArray): Int

    protected abstract fun parseFrame(header: ByteArray): ParsedSyncAudioFrame?

    /**
     * Returns additional extension bytes immediately following [coreFrameSize] starting at
     * [frameOffsetFromPosition] relative to `input.position` (e.g., DTS-HD substreams
     * `0x64582025` appended right after a DTS core frame).
     */
    protected open fun measureTrailingExtension(
        input: ExtractorInput,
        frameOffsetFromPosition: Int,
        coreFrameSize: Int
    ): Int = 0

    override fun sniff(input: ExtractorInput): Boolean {
        val startSkip = peekId3TagLength(input)
        var headerPosition = startSkip
        var validFrames = 0
        while (true) {
            input.resetPeekPosition()
            if (!advancePeekSafely(input, headerPosition)) return false
            if (!peekSafely(input, headerScratch, minHeaderBytes())) return false
            val frameSize = sniffFrameSize(headerScratch)
            if (frameSize <= 0) {
                validFrames = 0
                headerPosition++
                if (headerPosition - startSkip >= MAX_SNIFF_BYTES) return false
            } else {
                validFrames++
                if (validFrames == SNIFF_REQUIRED_CONSECUTIVE_FRAMES) return true
                val extSize = runCatching {
                    measureTrailingExtension(input, headerPosition, frameSize)
                }.getOrDefault(0).coerceAtLeast(0)
                headerPosition += frameSize + extSize
            }
        }
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        this.trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun seek(position: Long, timeUs: Long) {
        lastSeekPosition = position
        seekBaseTimeUs = timeUs.coerceAtLeast(0L)
        emittedSamples = 0L
        pendingSeekResync = true
        pendingTimelineEvaluation = true
    }

    override fun release() = Unit

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val track = trackOutput ?: return Extractor.RESULT_END_OF_INPUT

        if (!formatEmitted && input.position == 0L) {
            val id3Len = peekId3TagLength(input)
            if (id3Len > 0) {
                input.skipFully(id3Len)
            }
        }

        val aligned = alignToNextSyncFrame(input, requireNextSyncVerification = pendingSeekResync)
        if (!aligned) {
            if (!seekMapEmitted) {
                output?.seekMap(SeekMap.Unseekable(C.TIME_UNSET))
                seekMapEmitted = true
            }
            return Extractor.RESULT_END_OF_INPUT
        }
        pendingSeekResync = false

        val minBytes = minHeaderBytes()
        if (!peekSafely(input, headerScratch, minBytes)) {
            return Extractor.RESULT_END_OF_INPUT
        }
        input.resetPeekPosition()

        val parsed = parseFrame(headerScratch) ?: run {
            input.skipFully(1)
            return Extractor.RESULT_CONTINUE
        }

        val extSize = measureTrailingExtension(input, 0, parsed.coreFrameSize).coerceAtLeast(0)
        input.resetPeekPosition()
        val totalFrameSize = parsed.coreFrameSize + extSize
        if (totalFrameSize <= 0 || totalFrameSize > MAX_AUDIO_FRAME_BYTES) {
            input.skipFully(1)
            return Extractor.RESULT_CONTINUE
        }

        val frameStartPosition = input.position
        if (firstFramePosition == C.INDEX_UNSET.toLong()) {
            firstFramePosition = frameStartPosition
        }
        if (pendingTimelineEvaluation) {
            pendingTimelineEvaluation = false
            onSeekTimelineEvaluated(
                inputLength = input.length,
                seekTimeUs = seekBaseTimeUs,
                seekPosition = lastSeekPosition,
                frameStartPosition = frameStartPosition
            )?.let { resolvedBaseTimeUs ->
                seekBaseTimeUs = resolvedBaseTimeUs
                emittedSamples = 0L
            }
        }

        if (!formatEmitted) {
            cachedFormat = parsed.format
            track.format(parsed.format)
            formatEmitted = true
        }

        if (!seekMapEmitted) {
            emitSeekMap(input, parsed, totalFrameSize, extSize)
            seekMapEmitted = true
        }

        sampleBuffer.reset(totalFrameSize)
        val readOk = readSafely(input, sampleBuffer.data, totalFrameSize)
        if (!readOk) {
            return Extractor.RESULT_END_OF_INPUT
        }
        sampleBuffer.setPosition(0)
        sampleBuffer.setLimit(totalFrameSize)
        track.sampleData(sampleBuffer, totalFrameSize)

        val sampleRate = parsed.format.sampleRate.takeIf { it > 0 } ?: 48_000
        val ptsUs = seekBaseTimeUs + (emittedSamples * C.MICROS_PER_SECOND / sampleRate)
        track.sampleMetadata(ptsUs, C.BUFFER_FLAG_KEY_FRAME, totalFrameSize, 0, null)
        onFrameEmitted(input.length, ptsUs, frameStartPosition)
        emittedSamples += parsed.sampleCount.toLong()
        return Extractor.RESULT_CONTINUE
    }

    protected open fun onSeekTimelineEvaluated(
        inputLength: Long,
        seekTimeUs: Long,
        seekPosition: Long,
        frameStartPosition: Long
    ): Long? = null

    protected open fun onFrameEmitted(
        inputLength: Long,
        ptsUs: Long,
        frameStartPosition: Long
    ) = Unit

    protected open fun wrapSeekMap(
        inputLength: Long,
        firstFramePos: Long,
        defaultSeekMap: SeekMap
    ): SeekMap = defaultSeekMap

    protected open fun resolveSeekBitrate(
        inputLength: Long,
        firstFramePos: Long,
        parsed: ParsedSyncAudioFrame,
        totalFrameSize: Int,
        extSize: Int
    ): Int {
        val sampleRate = parsed.format.sampleRate.takeIf { it > 0 } ?: 48_000
        return parsed.bitrate.takeIf { it > 0 }
            ?: ((totalFrameSize.toLong() * 8L * sampleRate) / parsed.sampleCount.coerceAtLeast(1)).toInt()
    }

    private fun emitSeekMap(
        input: ExtractorInput,
        parsed: ParsedSyncAudioFrame,
        totalFrameSize: Int,
        extSize: Int
    ) {
        val length = input.length
        val firstPos = firstFramePosition.coerceAtLeast(0L)
        val effectiveBitrate = resolveSeekBitrate(length, firstPos, parsed, totalFrameSize, extSize)
        val baseSeekMap: SeekMap = if (length != C.LENGTH_UNSET.toLong() && effectiveBitrate > 0 && parsed.allowCbrSeeking) {
            ConstantBitrateSeekMap(
                length,
                firstPos,
                effectiveBitrate,
                totalFrameSize,
                true
            )
        } else {
            SeekMap.Unseekable(C.TIME_UNSET)
        }
        output?.seekMap(wrapSeekMap(length, firstPos, baseSeekMap))
    }

    private fun alignToNextSyncFrame(
        input: ExtractorInput,
        requireNextSyncVerification: Boolean
    ): Boolean {
        val minBytes = minHeaderBytes()
        var scanned = 0
        while (scanned < MAX_RESYNC_BYTES) {
            input.resetPeekPosition()
            if (!peekSafely(input, headerScratch, minBytes)) {
                return false
            }
            val frameSize = sniffFrameSize(headerScratch)
            if (frameSize > 0) {
                val extSize = if (requireNextSyncVerification) {
                    runCatching { measureTrailingExtension(input, 0, frameSize) }.getOrDefault(0)
                } else {
                    0
                }
                if (!requireNextSyncVerification) {
                    input.resetPeekPosition()
                    return true
                }
                input.resetPeekPosition()
                val totalSize = frameSize + extSize
                if (advancePeekSafely(input, totalSize) && peekSafely(input, headerScratch, minBytes)) {
                    if (sniffFrameSize(headerScratch) > 0) {
                        input.resetPeekPosition()
                        return true
                    }
                } else {
                    // Near EOF: trust this frame if it fits before EOF.
                    input.resetPeekPosition()
                    return true
                }
            }
            input.resetPeekPosition()
            input.skipFully(1)
            scanned++
        }
        return false
    }

    private fun peekId3TagLength(input: ExtractorInput): Int {
        var total = 0
        val header = ByteArray(10)
        while (true) {
            if (!peekSafely(input, header, 10)) break
            val isId3 = header[0] == 'I'.code.toByte() &&
                header[1] == 'D'.code.toByte() &&
                header[2] == '3'.code.toByte()
            if (!isId3) break
            val payloadSize = ((header[6].toInt() and 0x7F) shl 21) or
                ((header[7].toInt() and 0x7F) shl 14) or
                ((header[8].toInt() and 0x7F) shl 7) or
                (header[9].toInt() and 0x7F)
            val step = 10 + payloadSize
            total += step
            if (!advancePeekSafely(input, payloadSize)) break
        }
        input.resetPeekPosition()
        return total
    }

    protected fun peekSafely(input: ExtractorInput, target: ByteArray, length: Int): Boolean {
        return try {
            input.peekFully(target, 0, length, true)
        } catch (_: EOFException) {
            false
        }
    }

    protected fun advancePeekSafely(input: ExtractorInput, distance: Int): Boolean {
        if (distance < 0) return false
        return try {
            input.advancePeekPosition(distance, true)
        } catch (_: EOFException) {
            false
        }
    }

    private fun readSafely(input: ExtractorInput, target: ByteArray, length: Int): Boolean {
        return try {
            input.readFully(target, 0, length, true)
        } catch (_: EOFException) {
            false
        }
    }

    companion object {
        private const val SNIFF_REQUIRED_CONSECUTIVE_FRAMES = 4
        private const val MAX_SNIFF_BYTES = 8192
        private const val MAX_RESYNC_BYTES = 65536
        private const val MAX_HEADER_PEEK_BYTES = 32
        private const val INITIAL_FRAME_BUFFER_BYTES = 16384
        private const val MAX_AUDIO_FRAME_BYTES = 262144
    }
}

/**
 * Process-scoped bidirectional landmark index `(ptsUs <-> byteOffset)` for raw VBR `.dts` / DTS-HD
 * streams keyed by [inputLength]. When [androidx.media3.exoplayer.source.MergingMediaSource]
 * reloads tracks mid-playback and [ProgressiveMediaPeriod] seeks the new extractor instance to a
 * landmark byte offset while passing the target playback `timeUs`, [resolveLandmarkPts] restores
 * the exact frame timestamp of that byte offset so audio remains sample-locked with video/subtitles.
 */
@OptIn(UnstableApi::class)
internal class DtsSeekIndexCache(
    private val landmarkIntervalUs: Long = 500_000L,
    private val maxFloorLeadUs: Long = 10_000_000L,
    private val maxCachedStreams: Int = 16
) {
    private class StreamIndex {
        val ptsToPos = TreeMap<Long, Long>()
        val posToPts = HashMap<Long, Long>()
    }

    private val lock = Any()
    private val streams = object : LinkedHashMap<Long, StreamIndex>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, StreamIndex>?): Boolean {
            return size > maxCachedStreams
        }
    }

    fun recordLandmark(inputLength: Long, ptsUs: Long, bytePosition: Long) {
        if (inputLength <= 0L || ptsUs < 0L || bytePosition < 0L) return
        synchronized(lock) {
            val index = streams.getOrPut(inputLength) { StreamIndex() }
            val existingFloor = index.ptsToPos.floorEntry(ptsUs)
            if (existingFloor == null || (ptsUs - existingFloor.key) >= landmarkIntervalUs) {
                index.ptsToPos[ptsUs] = bytePosition
                index.posToPts[bytePosition] = ptsUs
            }
        }
    }

    fun resolveLandmarkPts(
        inputLength: Long,
        seekTimeUs: Long,
        seekPosition: Long,
        frameStartPosition: Long
    ): Long? {
        if (inputLength <= 0L) return null
        synchronized(lock) {
            val index = streams[inputLength] ?: return null
            val candidatePts = (seekPosition.takeIf { it >= 0L }?.let { index.posToPts[it] })
                ?: index.posToPts[frameStartPosition]
                ?: return null
            return candidatePts.takeIf { kotlin.math.abs(seekTimeUs - it) <= maxFloorLeadUs }
        }
    }

    fun findSeekPoints(inputLength: Long, targetTimeUs: Long): SeekMap.SeekPoints? {
        if (inputLength <= 0L) return null
        val coercedTarget = targetTimeUs.coerceAtLeast(0L)
        synchronized(lock) {
            val index = streams[inputLength] ?: return null
            val floor = index.ptsToPos.floorEntry(coercedTarget) ?: return null
            if (coercedTarget - floor.key > maxFloorLeadUs) return null
            val first = SeekPoint(floor.key, floor.value)
            val ceiling = index.ptsToPos.ceilingEntry(coercedTarget)
            val second = if (ceiling != null) SeekPoint(ceiling.key, ceiling.value) else first
            return SeekMap.SeekPoints(first, second)
        }
    }

    companion object {
        val shared = DtsSeekIndexCache()
    }
}

@OptIn(UnstableApi::class)
internal class HybridDtsSeekMap(
    private val inputLength: Long,
    private val cache: DtsSeekIndexCache,
    private val fallbackSeekMap: SeekMap,
    private val expectedDurationUs: Long
) : SeekMap {
    override fun isSeekable(): Boolean = fallbackSeekMap.isSeekable

    override fun getDurationUs(): Long {
        return expectedDurationUs.takeIf { it > 0L } ?: fallbackSeekMap.durationUs
    }

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        return cache.findSeekPoints(inputLength, timeUs) ?: fallbackSeekMap.getSeekPoints(timeUs)
    }
}

/**
 * Extractor for raw DTS (`.dts`) and DTS-HD elementary streams backed by Media3's [DtsUtil].
 * Exact frame landmarks observed along a trusted timeline are cached in [seekIndexCache] and
 * surfaced through [HybridDtsSeekMap] so track switches resume at verified frame byte offsets.
 */
@OptIn(UnstableApi::class)
internal class RawDtsExtractor(
    private val expectedDurationUs: Long = 0L,
    private val seekIndexCache: DtsSeekIndexCache = DtsSeekIndexCache.shared
) : BaseSyncAudioExtractor() {
    private val extPeek = ByteArray(16)
    private var isTrustedTimeline = false

    override fun onSeekTimelineEvaluated(
        inputLength: Long,
        seekTimeUs: Long,
        seekPosition: Long,
        frameStartPosition: Long
    ): Long? {
        if (inputLength <= 0L) {
            isTrustedTimeline = false
            return null
        }
        val landmarkPts = seekIndexCache.resolveLandmarkPts(
            inputLength = inputLength,
            seekTimeUs = seekTimeUs,
            seekPosition = seekPosition,
            frameStartPosition = frameStartPosition
        )
        return when {
            landmarkPts != null -> {
                isTrustedTimeline = true
                landmarkPts
            }
            seekTimeUs == 0L -> {
                isTrustedTimeline = true
                0L
            }
            else -> {
                isTrustedTimeline = false
                null
            }
        }
    }

    override fun onFrameEmitted(
        inputLength: Long,
        ptsUs: Long,
        frameStartPosition: Long
    ) {
        if (!isTrustedTimeline || inputLength <= 0L) return
        seekIndexCache.recordLandmark(
            inputLength = inputLength,
            ptsUs = ptsUs,
            bytePosition = frameStartPosition
        )
    }

    override fun wrapSeekMap(
        inputLength: Long,
        firstFramePos: Long,
        defaultSeekMap: SeekMap
    ): SeekMap {
        if (inputLength <= 0L) return defaultSeekMap
        return HybridDtsSeekMap(
            inputLength = inputLength,
            cache = seekIndexCache,
            fallbackSeekMap = defaultSeekMap,
            expectedDurationUs = expectedDurationUs
        )
    }

    override fun resolveSeekBitrate(
        inputLength: Long,
        firstFramePos: Long,
        parsed: ParsedSyncAudioFrame,
        totalFrameSize: Int,
        extSize: Int
    ): Int {
        if (extSize > 0 && expectedDurationUs > 0L && inputLength != C.LENGTH_UNSET.toLong()) {
            val streamBytes = (inputLength - firstFramePos).coerceAtLeast(1L)
            val avgBitrate = (streamBytes * 8L * C.MICROS_PER_SECOND / expectedDurationUs).toInt()
            if (avgBitrate > 0) return avgBitrate.coerceAtLeast(parsed.bitrate.coerceAtLeast(0))
        }
        return super.resolveSeekBitrate(inputLength, firstFramePos, parsed, totalFrameSize, extSize)
    }

    override fun minHeaderBytes(): Int = 18

    override fun sniffFrameSize(header: ByteArray): Int {
        val syncWord = readIntBe(header, 0)
        if (DtsUtil.getFrameType(syncWord) != DtsUtil.FRAME_TYPE_CORE) return -1
        return runCatching { DtsUtil.getDtsFrameSize(header) }.getOrDefault(-1)
    }

    override fun parseFrame(header: ByteArray): ParsedSyncAudioFrame? {
        val syncWord = readIntBe(header, 0)
        if (DtsUtil.getFrameType(syncWord) != DtsUtil.FRAME_TYPE_CORE) return null
        val coreSize = runCatching { DtsUtil.getDtsFrameSize(header) }.getOrDefault(-1)
        if (coreSize <= 0) return null
        val format = runCatching {
            DtsUtil.parseDtsFormat(header, null, null, 0, MimeTypes.AUDIO_DTS, null)
        }.getOrNull() ?: return null
        val sampleCount = runCatching { DtsUtil.parseDtsAudioSampleCount(header) }.getOrDefault(0)
        if (sampleCount <= 0) return null
        val sampleRate = format.sampleRate.takeIf { it > 0 } ?: 48_000
        val coreBitrate = format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 }
            ?: ((coreSize.toLong() * 8L * sampleRate) / sampleCount).toInt()
        return ParsedSyncAudioFrame(
            coreFrameSize = coreSize,
            sampleCount = sampleCount,
            bitrate = coreBitrate,
            format = format,
            allowCbrSeeking = true
        )
    }

    override fun measureTrailingExtension(
        input: ExtractorInput,
        frameOffsetFromPosition: Int,
        coreFrameSize: Int
    ): Int {
        input.resetPeekPosition()
        if (!advancePeekSafely(input, frameOffsetFromPosition + coreFrameSize)) return 0
        if (!peekSafely(input, extPeek, 12)) return 0
        val word = readIntBe(extPeek, 0)
        if (DtsUtil.getFrameType(word) != DtsUtil.FRAME_TYPE_EXTENSION_SUBSTREAM) return 0
        val hdHeaderSize = runCatching { DtsUtil.parseDtsHdHeaderSize(extPeek) }.getOrDefault(0)
        if (hdHeaderSize <= 0 || hdHeaderSize > 64) return 0
        val hdHeaderBytes = if (hdHeaderSize <= extPeek.size) {
            extPeek
        } else {
            ByteArray(hdHeaderSize).also { full ->
                input.resetPeekPosition()
                if (!advancePeekSafely(input, frameOffsetFromPosition + coreFrameSize)) return 0
                if (!peekSafely(input, full, hdHeaderSize)) return 0
            }
        }
        val hdHeader = runCatching { DtsUtil.parseDtsHdHeader(hdHeaderBytes) }.getOrNull() ?: return 0
        return hdHeader.frameSize.takeIf { it > 0 } ?: 0
    }

    private fun readIntBe(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}

/**
 * Seekable AC-3 / E-AC-3 elementary stream extractor emitting [ConstantBitrateSeekMap] and
 * advancing timestamps from the sought `timeUs` so resuming/seeking stays aligned in [MergingMediaSource].
 */
@OptIn(UnstableApi::class)
internal class SeekableAc3Extractor : BaseSyncAudioExtractor() {
    private val bitScratch = ParsableBitArray()

    override fun minHeaderBytes(): Int = 8

    override fun sniffFrameSize(header: ByteArray): Int {
        if ((header[0].toInt() and 0xFF) != 0x0B || (header[1].toInt() and 0xFF) != 0x77) {
            return -1
        }
        return runCatching { Ac3Util.parseAc3SyncframeSize(header) }.getOrDefault(-1)
    }

    override fun parseFrame(header: ByteArray): ParsedSyncAudioFrame? {
        if ((header[0].toInt() and 0xFF) != 0x0B || (header[1].toInt() and 0xFF) != 0x77) {
            return null
        }
        bitScratch.reset(header)
        val info = runCatching { Ac3Util.parseAc3SyncframeInfo(bitScratch) }.getOrNull() ?: return null
        if (info.frameSize <= 0 || info.sampleCount <= 0) return null
        val format = Format.Builder()
            .setSampleMimeType(info.mimeType)
            .setChannelCount(info.channelCount)
            .setSampleRate(info.sampleRate)
            .setAverageBitrate(info.bitrate)
            .setPeakBitrate(info.bitrate)
            .build()
        return ParsedSyncAudioFrame(
            coreFrameSize = info.frameSize,
            sampleCount = info.sampleCount,
            bitrate = info.bitrate,
            format = format,
            allowCbrSeeking = true
        )
    }
}
