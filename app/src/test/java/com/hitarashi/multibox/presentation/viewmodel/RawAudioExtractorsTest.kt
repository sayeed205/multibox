package com.hitarashi.multibox.presentation.viewmodel

import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.EOFException

@OptIn(UnstableApi::class)
class RawAudioExtractorsTest {

    @Test
    fun `SeekableAc3Extractor sniffs AC3 frames emits ConstantBitrateSeekMap and advances time across seek`() {
        // Real AC-3 48kHz stereo 224kbps header from Breaking Bad S01E01 Hindi AC3 (896 bytes/frame)
        val singleFrame = ByteArray(896).apply {
            this[0] = 0x0B.toByte()
            this[1] = 0x77.toByte()
            this[2] = 0x26.toByte()
            this[3] = 0x41.toByte()
            this[4] = 0x16.toByte()
            this[5] = 0x40.toByte()
        }
        val payload = ByteArray(896 * 6).apply {
            for (i in 0 until 6) System.arraycopy(singleFrame, 0, this, i * 896, 896)
        }

        val extractor = SeekableAc3Extractor()
        assertThat(extractor.sniff(ByteArrayExtractorInput(payload))).isTrue()

        val output = RecordingExtractorOutput()
        extractor.init(output)

        val pos = PositionHolder()
        assertThat(extractor.read(ByteArrayExtractorInput(payload), pos)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(output.format?.sampleMimeType).isEqualTo(MimeTypes.AUDIO_AC3)
        assertThat(output.format?.sampleRate).isEqualTo(48_000)
        assertThat(output.format?.channelCount).isEqualTo(2)
        assertThat(output.seekMap?.isSeekable).isTrue()
        assertThat(output.timestampsUs).containsExactly(0L)

        // Simulate seek to 3.02s into an arbitrary mid-frame byte offset and confirm resync keeps timeUs
        val seekTargetUs = 3_020_000L
        val midOffset = 896 * 2 + 123
        extractor.seek(midOffset.toLong(), seekTargetUs)
        assertThat(extractor.read(ByteArrayExtractorInput(payload, initialPos = midOffset), pos))
            .isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(output.timestampsUs.last()).isEqualTo(seekTargetUs)
    }

    @Test
    fun `RawDtsExtractor sniffs DTS Core frames emits ConstantBitrateSeekMap and rejects noise`() {
        val dtsCoreHeader = byteArrayOf(
            0x7F.toByte(), 0xFE.toByte(), 0x80.toByte(), 0x01.toByte(),
            0xFC.toByte(), 0x3C.toByte(), 0x7D.toByte(), 0xB2.toByte(),
            0x77.toByte(), 0x00.toByte(), 0x0D.toByte(), 0x3B.toByte(),
            0x80.toByte(), 0x09.toByte(), 0xEF.toByte(), 0x7B.toByte(),
            0xDE.toByte(), 0xDE.toByte()
        )
        val extractor = RawDtsExtractor()
        assertThat(extractor.sniff(ByteArrayExtractorInput(ByteArray(16384)))).isFalse()

        val dtsStream = ByteArray(2012 * 5).apply {
            for (i in 0 until 5) System.arraycopy(dtsCoreHeader, 0, this, i * 2012, dtsCoreHeader.size)
        }
        assertThat(extractor.sniff(ByteArrayExtractorInput(dtsStream))).isTrue()

        val output = RecordingExtractorOutput()
        extractor.init(output)
        val pos = PositionHolder()
        assertThat(extractor.read(ByteArrayExtractorInput(dtsStream), pos)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(output.format?.sampleMimeType).isEqualTo(MimeTypes.AUDIO_DTS)
        assertThat(output.seekMap?.isSeekable).isTrue()
        assertThat(output.sampleSizes).containsExactly(2012)
        assertThat(output.timestampsUs).containsExactly(0L)
    }

    @Test
    fun `RawDtsExtractor avoids cumulative integer truncation drift at 48kHz`() {
        val dtsCoreHeader = byteArrayOf(
            0x7F.toByte(), 0xFE.toByte(), 0x80.toByte(), 0x01.toByte(),
            0xFC.toByte(), 0x3C.toByte(), 0x7D.toByte(), 0xB2.toByte(),
            0x77.toByte(), 0x00.toByte(), 0x0D.toByte(), 0x3B.toByte(),
            0x80.toByte(), 0x09.toByte(), 0xEF.toByte(), 0x7B.toByte(),
            0xDE.toByte(), 0xDE.toByte()
        )
        val frameCount = 1000
        val dtsStream = ByteArray(2012 * frameCount).apply {
            for (i in 0 until frameCount) System.arraycopy(dtsCoreHeader, 0, this, i * 2012, dtsCoreHeader.size)
        }

        val extractor = RawDtsExtractor(seekIndexCache = DtsSeekIndexCache())
        val output = RecordingExtractorOutput()
        extractor.init(output)
        val input = ByteArrayExtractorInput(dtsStream)
        val pos = PositionHolder()

        repeat(frameCount) {
            assertThat(extractor.read(input, pos)).isEqualTo(Extractor.RESULT_CONTINUE)
        }

        assertThat(output.timestampsUs).hasSize(frameCount)
        assertThat(output.timestampsUs.last()).isEqualTo(10_656_000L)
    }

    @Test
    fun `RawDtsExtractor caches VBR landmarks and restores exact frame PTS across reload seek`() {
        val dtsCoreHeader = byteArrayOf(
            0x7F.toByte(), 0xFE.toByte(), 0x80.toByte(), 0x01.toByte(),
            0xFC.toByte(), 0x3C.toByte(), 0x7D.toByte(), 0xB2.toByte(),
            0x77.toByte(), 0x00.toByte(), 0x0D.toByte(), 0x3B.toByte(),
            0x80.toByte(), 0x09.toByte(), 0xEF.toByte(), 0x7B.toByte(),
            0xDE.toByte(), 0xDE.toByte()
        )
        // Build a variable-density valid DTS Core stream: first 60 frames use FSIZE=1005 (1006 B),
        // next 100 frames use FSIZE=2011 (2012 B), skewing average bitrate vs frame boundaries.
        val compactFrameHeader = dtsCoreHeader.copyOf().apply {
            this[6] = 0x3E.toByte()
            this[7] = 0xD2.toByte()
        }
        val frameOffsets = ArrayList<Int>(160)
        var cursor = 0
        for (i in 0 until 160) {
            frameOffsets.add(cursor)
            cursor += if (i < 60) 1006 else 2012
        }
        val vbrStream = ByteArray(cursor).apply {
            for (i in 0 until 160) {
                val hdr = if (i < 60) compactFrameHeader else dtsCoreHeader
                System.arraycopy(hdr, 0, this, frameOffsets[i], hdr.size)
            }
        }

        val cache = DtsSeekIndexCache(landmarkIntervalUs = 500_000L)
        val initialExtractor = RawDtsExtractor(expectedDurationUs = 1_706_666L, seekIndexCache = cache)
        val initialOutput = RecordingExtractorOutput()
        initialExtractor.init(initialOutput)
        val initialInput = ByteArrayExtractorInput(vbrStream)
        val pos = PositionHolder()
        repeat(150) {
            assertThat(initialExtractor.read(initialInput, pos)).isEqualTo(Extractor.RESULT_CONTINUE)
        }

        // Frame 94 is first frame at >= 1_000_000 us: 94 * 512 / 48_000 = 1_002_666 us (floor after 0.5s).
        val targetReloadTimeUs = 1_120_000L
        val expectedFloorPtsUs = initialOutput.timestampsUs.first { it >= 1_000_000L }
        val expectedFloorIdx = initialOutput.timestampsUs.indexOf(expectedFloorPtsUs)
        val expectedFloorBytePos = frameOffsets[expectedFloorIdx].toLong()

        // Reload as Media3 does on track switch, query HybridDtsSeekMap, then call seek(point.pos, targetTimeUs).
        val reloadedExtractor = RawDtsExtractor(expectedDurationUs = 1_706_666L, seekIndexCache = cache)
        val probeOutput = RecordingExtractorOutput()
        reloadedExtractor.init(probeOutput)
        assertThat(reloadedExtractor.read(ByteArrayExtractorInput(vbrStream), pos)).isEqualTo(Extractor.RESULT_CONTINUE)

        val seekPoints = probeOutput.seekMap!!.getSeekPoints(targetReloadTimeUs)
        assertThat(seekPoints.first.timeUs).isEqualTo(expectedFloorPtsUs)
        assertThat(seekPoints.first.position).isEqualTo(expectedFloorBytePos)

        // ProgressiveMediaPeriod passes seekPoints.first.position with pendingResetPositionUs (1_120_000 us).
        reloadedExtractor.seek(seekPoints.first.position, targetReloadTimeUs)
        val resumedInput = ByteArrayExtractorInput(vbrStream, initialPos = seekPoints.first.position.toInt())
        assertThat(reloadedExtractor.read(resumedInput, pos)).isEqualTo(Extractor.RESULT_CONTINUE)
        assertThat(probeOutput.timestampsUs.last()).isEqualTo(expectedFloorPtsUs)
    }

    private class RecordingExtractorOutput : ExtractorOutput {
        var format: Format? = null
        var seekMap: SeekMap? = null
        val timestampsUs = mutableListOf<Long>()
        val sampleSizes = mutableListOf<Int>()

        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
            override fun format(format: Format) {
                this@RecordingExtractorOutput.format = format
            }

            override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
                val buf = ByteArray(length)
                return input.read(buf, 0, length)
            }

            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                data.setPosition(data.position + length)
            }

            override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                timestampsUs += timeUs
                sampleSizes += size
            }
        }

        override fun endTracks() = Unit

        override fun seekMap(seekMap: SeekMap) {
            this.seekMap = seekMap
        }
    }

    private class ByteArrayExtractorInput(
        private val data: ByteArray,
        initialPos: Int = 0
    ) : ExtractorInput {
        private var pos = initialPos
        private var peekPos = initialPos

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val toRead = minOf(length, data.size - pos)
            System.arraycopy(data, pos, buffer, offset, toRead)
            pos += toRead
            peekPos = pos
            return toRead
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            System.arraycopy(data, pos, target, offset, length)
            pos += length
            peekPos = pos
            return true
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            readFully(target, offset, length, false)
        }

        override fun skip(length: Int): Int {
            val skipped = minOf(length, data.size - pos)
            pos += skipped
            peekPos = pos
            return if (skipped == 0 && length > 0) C.RESULT_END_OF_INPUT else skipped
        }

        override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            pos += length
            peekPos = pos
            return true
        }

        override fun skipFully(length: Int) {
            skipFully(length, false)
        }

        override fun peek(target: ByteArray, offset: Int, length: Int): Int {
            if (peekPos >= data.size) return C.RESULT_END_OF_INPUT
            val toRead = minOf(length, data.size - peekPos)
            System.arraycopy(data, peekPos, target, offset, toRead)
            peekPos += toRead
            return toRead
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            System.arraycopy(data, peekPos, target, offset, length)
            peekPos += length
            return true
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int) {
            peekFully(target, offset, length, false)
        }

        override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw EOFException()
            }
            peekPos += length
            return true
        }

        override fun advancePeekPosition(length: Int) {
            advancePeekPosition(length, false)
        }

        override fun resetPeekPosition() {
            peekPos = pos
        }

        override fun getPeekPosition(): Long = peekPos.toLong()

        override fun getPosition(): Long = pos.toLong()

        override fun getLength(): Long = data.size.toLong()

        override fun <E : Throwable> setRetryPosition(position: Long, e: E) {
            throw e
        }
    }
}
