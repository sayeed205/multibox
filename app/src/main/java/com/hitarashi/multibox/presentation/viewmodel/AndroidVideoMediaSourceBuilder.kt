package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ts.Ac3Extractor
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.playback.TelegramStreamLocator
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.service.player.MultiboxMediaDataSourceFactory
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import java.io.File

/**
 * Composes split Telegram Video + Audio + MKS/Subtitle streams into one synchronized
 * Media3 [MediaSource] backed by libass (`ass-media`) for ASS/SSA and font attachments.
 */
@OptIn(UnstableApi::class)
internal class AndroidVideoMediaSourceBuilder(
    context: Context,
    telegramGateway: TelegramFileStreamGateway
) {
    private val dataSourceFactory: DataSource.Factory = MultiboxMediaDataSourceFactory(
        context = context,
        telegramGateway = telegramGateway,
        streamCacheManager = null
    )

    fun buildMediaSource(
        bundle: ResolvedPlaybackBundle,
        assHandler: AssHandler,
        uiState: VideoPlayerUiState
    ): MediaSource {
        val assSubtitleParserFactory = AssSubtitleParserFactory(assHandler)
        val baseExtractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .withAssMkvSupport(assSubtitleParserFactory, assHandler)
        val episodeFallbackDurationUs = uiState.episode?.let { ep ->
            ep.progress?.durationMs?.takeIf { it > 0L }?.times(1_000L)
                ?: ep.episode.runtimeMinutes?.takeIf { it > 0 }?.let { it * 60L * C.MICROS_PER_SECOND }
        } ?: 0L
        val audioDurationSec = (bundle.audioStream?.durationSec ?: 0)
            .takeIf { it > 0 }
            ?: bundle.videoStream.durationSec
        val expectedDtsDurationUs = if (audioDurationSec > 0) {
            audioDurationSec.toLong() * C.MICROS_PER_SECOND
        } else {
            episodeFallbackDurationUs
        }
        val extractorsFactory = ExtractorsFactory {
            val base = baseExtractorsFactory.createExtractors().filterNot { it is Ac3Extractor }
            arrayOf(
                RawDtsExtractor(expectedDurationUs = expectedDtsDurationUs),
                SeekableAc3Extractor(),
                *base.toTypedArray()
            )
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setSubtitleParserFactory(assSubtitleParserFactory)

        val subtitleConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()
        val extraSources = mutableListOf<MediaSource>()

        bundle.audioStream?.let { audio ->
            extraSources += mediaSourceFactory.createMediaSource(
                MediaItem.fromUri(resolveStreamUri(audio))
            )
        }

        bundle.subtitleStream?.let { sub ->
            val subUri = resolveStreamUri(sub)
            val lower = sub.fileName.lowercase()
            if (lower.endsWith(".mks") || lower.endsWith(".mkv")) {
                extraSources += mediaSourceFactory.createMediaSource(MediaItem.fromUri(subUri))
            } else {
                val mime = detectSubtitleMimeType(sub.fileName, sub.mimeType.orEmpty())
                subtitleConfigs += MediaItem.SubtitleConfiguration.Builder(subUri)
                    .setMimeType(mime)
                    .setLanguage(sub.lang ?: "und")
                    .setLabel(sub.qualityLabel)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            }
        }

        val videoItem = MediaItem.Builder()
            .setUri(resolveStreamUri(bundle.videoStream))
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
        val sources = listOf(mediaSourceFactory.createMediaSource(videoItem)) + extraSources

        return if (sources.size == 1) {
            sources.first()
        } else {
            MergingMediaSource(true, false, *sources.toTypedArray())
        }
    }

    private fun resolveStreamUri(stream: TelegramMediaStreamEntity): Uri {
        val local = stream.localPath?.let(::File)?.takeIf { it.exists() }
        if (local != null) return local.toUri()
        return TelegramStreamLocator.buildUri(
            chatId = stream.telegramChatId,
            messageId = stream.telegramMessageId,
            fileId = stream.fileId
        ).toUri()
    }

    private fun detectSubtitleMimeType(fileName: String, rawMime: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            rawMime.contains("ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
            rawMime.contains("vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}
