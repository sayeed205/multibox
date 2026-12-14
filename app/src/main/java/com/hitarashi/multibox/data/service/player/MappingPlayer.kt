package com.hitarashi.multibox.data.service.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.hitarashi.multibox.data.provider.SharedArtworkContentProvider
import com.hitarashi.multibox.utils.MediaItemBuilder

/**
 * Rewrites app-internal artwork URIs on outgoing media items to shareable content URIs, so
 * external session consumers (system media surfaces, notification listeners, etc.) can load
 * the artwork instead of receiving an unreadable custom scheme.
 */
@OptIn(UnstableApi::class)
class MappingPlayer(
    val innerPlayer: Player,
    private val context: Context
) : ForwardingPlayer(innerPlayer) {

    private fun mapMediaItem(mediaItem: MediaItem?, publishesToSession: Boolean = false): MediaItem? {
        if (mediaItem == null) return null
        val metadata = mediaItem.mediaMetadata
        val artworkUri = metadata.artworkUri ?: return mediaItem
        val exposedArtworkUri = MediaItemBuilder.externalControllerArtworkUri(
            context = context,
            rawArtworkUri = artworkUri.toString()
        ) ?: return mediaItem
        if (publishesToSession) publish(exposedArtworkUri)
        val hasRawArtworkBytes = metadata.artworkData != null
        if (exposedArtworkUri == artworkUri && !hasRawArtworkBytes) return mediaItem

        // Clear any embedded artworkData bytes once a shareable artworkUri is published so
        // oversized raw ID3/MP4/Vorbis pictures are never pushed over Binder/Bluetooth AVRCP.
        val mappedMetadata = metadata.buildUpon()
            .setArtworkUri(exposedArtworkUri)
            .setArtworkData(null, null)
            .build()
        return mediaItem.buildUpon()
            .setMediaMetadata(mappedMetadata)
            .build()
    }

    /** The current item's artwork reaches System UI through the platform session metadata. */
    private fun publish(exposedArtworkUri: Uri) {
        SharedArtworkContentProvider.publishSessionArtwork(context.packageName, exposedArtworkUri.toString())
    }

    override fun getCurrentMediaItem(): MediaItem? {
        return mapMediaItem(super.getCurrentMediaItem(), publishesToSession = true)
    }

    override fun getMediaItemAt(index: Int): MediaItem {
        return mapMediaItem(super.getMediaItemAt(index))!!
    }

    override fun getMediaMetadata(): MediaMetadata {
        val metadata = super.getMediaMetadata()
        val artworkUri = metadata.artworkUri ?: return metadata
        val exposedArtworkUri = MediaItemBuilder.externalControllerArtworkUri(
            context = context,
            rawArtworkUri = artworkUri.toString()
        ) ?: return metadata
        publish(exposedArtworkUri)
        val hasRawArtworkBytes = metadata.artworkData != null
        if (exposedArtworkUri == artworkUri && !hasRawArtworkBytes) return metadata

        return metadata.buildUpon()
            .setArtworkUri(exposedArtworkUri)
            .setArtworkData(null, null)
            .build()
    }

    private var cachedSourceTimeline: Timeline? = null
    private var cachedMappedTimeline: Timeline? = null

    override fun getCurrentTimeline(): Timeline {
        val timeline = super.getCurrentTimeline()
        if (timeline.isEmpty) return timeline
        cachedSourceTimeline?.let { source ->
            val mapped = cachedMappedTimeline
            if (source === timeline && mapped != null) {
                return mapped
            }
        }
        val mapped = object : Timeline() {
            private val cachedWindowItems = arrayOfNulls<MediaItem>(timeline.windowCount)

            override fun getWindowCount(): Int = timeline.windowCount
            override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window {
                val w = timeline.getWindow(windowIndex, window, defaultPositionProjectionUs)
                val mappedItem = if (windowIndex in cachedWindowItems.indices) {
                    cachedWindowItems[windowIndex] ?: (mapMediaItem(w.mediaItem) ?: MediaItem.EMPTY).also {
                        cachedWindowItems[windowIndex] = it
                    }
                } else {
                    mapMediaItem(w.mediaItem) ?: MediaItem.EMPTY
                }
                w.mediaItem = mappedItem
                return w
            }
            override fun getPeriodCount(): Int = timeline.periodCount
            override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
                return timeline.getPeriod(periodIndex, period, setIds)
            }
            override fun getIndexOfPeriod(periodUid: Any): Int = timeline.getIndexOfPeriod(periodUid)
            override fun getUidOfPeriod(periodIndex: Int): Any = timeline.getUidOfPeriod(periodIndex)
        }
        cachedSourceTimeline = timeline
        cachedMappedTimeline = mapped
        return mapped
    }
}
