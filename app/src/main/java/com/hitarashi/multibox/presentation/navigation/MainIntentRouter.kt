package com.hitarashi.multibox.presentation.navigation

import android.content.Intent
import android.net.Uri
import android.os.Build
import com.hitarashi.multibox.MainActivityIntentContract
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface MainIntentCommand {
    data object ShuffleAll : MainIntentCommand
    data class OpenPlaylist(val playlistId: String) : MainIntentCommand
    data object OpenUpdates : MainIntentCommand
    data class OpenDeepLink(val key: MultiboxNavKey) : MainIntentCommand
    data object ShowPlayer : MainIntentCommand
    data class HandleViewUri(val uri: Uri, val clearIntentPayload: Boolean = true) : MainIntentCommand
    data class PlaySharedAudio(val uri: Uri) : MainIntentCommand
    data class PlaySongFromWidget(val songId: String, val showPlayer: Boolean) : MainIntentCommand
}

class MainIntentRouter {
    private val _pendingPlaylistNavigation = MutableStateFlow<String?>(null)
    val pendingPlaylistNavigation: StateFlow<String?> = _pendingPlaylistNavigation.asStateFlow()

    private val _pendingUpdatesNavigation = MutableStateFlow(false)
    val pendingUpdatesNavigation: StateFlow<Boolean> = _pendingUpdatesNavigation.asStateFlow()

    private val _pendingDeepLinkKey = MutableStateFlow<MultiboxNavKey?>(null)
    val pendingDeepLinkKey: StateFlow<MultiboxNavKey?> = _pendingDeepLinkKey.asStateFlow()

    fun consumePlaylistNavigation() {
        _pendingPlaylistNavigation.value = null
    }

    fun consumeUpdatesNavigation() {
        _pendingUpdatesNavigation.value = false
    }

    fun consumeDeepLinkKey() {
        _pendingDeepLinkKey.value = null
    }

    fun emitDeepLinkKey(key: MultiboxNavKey) {
        _pendingDeepLinkKey.value = key
    }

    fun routeIntent(intent: Intent?): MainIntentCommand? {
        if (intent == null) return null
        val command = parseIntent(intent)
        when (command) {
            is MainIntentCommand.OpenPlaylist -> _pendingPlaylistNavigation.value = command.playlistId
            MainIntentCommand.OpenUpdates -> _pendingUpdatesNavigation.value = true
            is MainIntentCommand.OpenDeepLink -> _pendingDeepLinkKey.value = command.key
            MainIntentCommand.ShuffleAll,
            MainIntentCommand.ShowPlayer,
            is MainIntentCommand.HandleViewUri,
            is MainIntentCommand.PlaySharedAudio,
            is MainIntentCommand.PlaySongFromWidget,
            null -> Unit
        }
        return command
    }

    fun parseIntent(intent: Intent): MainIntentCommand? {
        val direct = resolveActionCommand(
            action = intent.action,
            playlistId = intent.getStringExtra(MainActivityIntentContract.EXTRA_PLAYLIST_ID),
            titleKey = intent.getStringExtra(MainActivityIntentContract.EXTRA_TITLE_KEY),
            episodeKey = intent.getStringExtra(MainActivityIntentContract.EXTRA_EPISODE_KEY),
            albumId = intent.getLongExtra(MainActivityIntentContract.EXTRA_ALBUM_ID, 0L),
            showPlayerExtra = intent.getBooleanExtra("ACTION_SHOW_PLAYER", false),
            songIdExtra = intent.getStringExtra("song_id")
        )
        if (direct != null) return direct

        return when {
            intent.action == Intent.ACTION_VIEW && intent.data != null ->
                MainIntentCommand.HandleViewUri(intent.data!!)
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("audio/") == true ->
                resolveStreamUri(intent)?.let { MainIntentCommand.PlaySharedAudio(it) }
            else -> null
        }
    }

    private fun resolveStreamUri(intent: Intent): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { return it }
        } else {
            @Suppress("DEPRECATION")
            val legacyUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (legacyUri != null) return legacyUri
        }
        intent.clipData?.let { clipData ->
            if (clipData.itemCount > 0) {
                return clipData.getItemAt(0).uri
            }
        }
        return intent.data
    }

    companion object {
        const val ACTION_PLAY_SONG = "com.hitarashi.multibox.ACTION_PLAY_SONG"

        fun resolveActionCommand(
            action: String?,
            playlistId: String? = null,
            titleKey: String? = null,
            episodeKey: String? = null,
            albumId: Long = 0L,
            showPlayerExtra: Boolean = false,
            songIdExtra: String? = null
        ): MainIntentCommand? = when {
            action == MainActivityIntentContract.ACTION_SHUFFLE_ALL -> MainIntentCommand.ShuffleAll
            action == MainActivityIntentContract.ACTION_OPEN_PLAYLIST ->
                playlistId?.takeIf { it.isNotBlank() }?.let(MainIntentCommand::OpenPlaylist)
            action == MainActivityIntentContract.ACTION_OPEN_UPDATES -> MainIntentCommand.OpenUpdates
            action == MainActivityIntentContract.ACTION_OPEN_VIDEO_DETAIL ->
                titleKey?.takeIf { it.isNotBlank() }?.let {
                    MainIntentCommand.OpenDeepLink(
                        MultiboxNavKey.VideoDetail(titleKey = it, highlightEpisodeKey = episodeKey)
                    )
                }
            action == MainActivityIntentContract.ACTION_PLAY_VIDEO ->
                if (!titleKey.isNullOrBlank() && !episodeKey.isNullOrBlank()) {
                    MainIntentCommand.OpenDeepLink(
                        MultiboxNavKey.VideoPlayer(titleKey = titleKey, episodeKey = episodeKey)
                    )
                } else {
                    null
                }
            action == MainActivityIntentContract.ACTION_OPEN_ALBUM ->
                if (albumId != 0L) {
                    MainIntentCommand.OpenDeepLink(
                        MultiboxNavKey.AlbumDetail(albumId = albumId.toString())
                    )
                } else {
                    null
                }
            showPlayerExtra && action != ACTION_PLAY_SONG -> MainIntentCommand.ShowPlayer
            action == ACTION_PLAY_SONG ->
                songIdExtra?.takeIf { it.isNotBlank() }?.let {
                    MainIntentCommand.PlaySongFromWidget(songId = it, showPlayer = showPlayerExtra)
                }
            else -> null
        }
    }
}
