package com.hitarashi.multibox.presentation.navigation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.presentation.viewmodel.PlayerViewModel

internal object AppleMusicLinkNavigator {

    suspend fun resolveRoute(
        rawUrl: String,
        appleCatalogRepository: AppleCatalogRepository,
        playerViewModel: PlayerViewModel? = null
    ): String? {
        val target = AppleMusicLinkParser.parse(rawUrl) ?: return null
        return resolveRoute(target, appleCatalogRepository, playerViewModel)
    }

    suspend fun resolveRoute(
        target: AppleMusicLinkTarget,
        appleCatalogRepository: AppleCatalogRepository,
        playerViewModel: PlayerViewModel? = null
    ): String? = when (target) {
        is AppleMusicLinkTarget.Song -> {
            val albumId = target.albumId ?: appleCatalogRepository.resolveAlbumIdForTrack(target.trackId)
            if (!albumId.isNullOrBlank()) {
                Screen.AlbumDetail.createAppleRoute(albumId, highlightTrackId = target.trackId)
            } else {
                Screen.AppleLinkFallback.createRoute(
                    url = target.rawUrl,
                    reason = "Could not locate parent album on Apple Music."
                )
            }
        }
        is AppleMusicLinkTarget.Album -> Screen.AlbumDetail.createAppleRoute(
            appleAlbumId = target.albumId,
            highlightTrackId = target.highlightTrackId
        )
        is AppleMusicLinkTarget.Artist -> Screen.ArtistDetail.createAppleRoute(target.artistId)
        is AppleMusicLinkTarget.Playlist -> Screen.ApplePlaylistDetail.createRoute(
            playlistId = target.playlistId,
            storefront = target.storefront
        )
        is AppleMusicLinkTarget.Curator -> Screen.AppleCuratorDetail.createRoute(
            curatorId = target.curatorId,
            storefront = target.storefront
        )
        is AppleMusicLinkTarget.Station -> Screen.AppleStationDetail.createRoute(
            stationId = target.stationId,
            storefront = target.storefront
        )
        is AppleMusicLinkTarget.Charts -> Screen.AppleCharts.createRoute(
            genreId = target.genreId,
            classical = target.isClassical,
            storefront = target.storefront
        )
        is AppleMusicLinkTarget.Search -> {
            if (target.query.isNotBlank()) {
                playerViewModel?.performSearch(target.query)
            }
            Screen.Search.route
        }
        is AppleMusicLinkTarget.Unsupported -> Screen.AppleLinkFallback.createRoute(
            url = target.rawUrl,
            reason = target.reason
        )
    }

    fun targetDescription(target: AppleMusicLinkTarget): String = when (target) {
        is AppleMusicLinkTarget.Song -> if (target.isClassical) "Classical Track" else "Apple Music Song"
        is AppleMusicLinkTarget.Album -> if (target.isClassical) "Classical Album" else "Apple Music Album"
        is AppleMusicLinkTarget.Artist -> if (target.isClassical) "Classical Artist / Composer" else "Apple Music Artist"
        is AppleMusicLinkTarget.Playlist -> if (target.isClassical) "Classical Playlist" else "Apple Music Playlist"
        is AppleMusicLinkTarget.Curator -> "Apple Music Curator / Editorial"
        is AppleMusicLinkTarget.Station -> "Apple Music Radio Station"
        is AppleMusicLinkTarget.Charts -> if (target.isClassical) "Apple Music Classical" else "Apple Music Charts & Genres"
        is AppleMusicLinkTarget.Search -> "Search \"${target.query}\""
        is AppleMusicLinkTarget.Unsupported -> target.reason
    }

    fun openExternally(context: Context, rawUrl: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, "Open in browser").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
