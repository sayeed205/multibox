package com.hitarashi.multibox.presentation.viewmodel

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.toArtist
import com.hitarashi.multibox.data.media.AudioMetadataReader
import com.hitarashi.multibox.data.model.Artist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.musicbrainz.MusicBrainzMatch
import com.hitarashi.multibox.data.musicbrainz.MusicBrainzRepository
import com.hitarashi.multibox.utils.AudioMeta
import com.hitarashi.multibox.utils.AudioMetaUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@HiltViewModel
class SongInfoBottomSheetViewModel @Inject constructor(
    private val musicDao: MusicDao,
    private val musicBrainzRepository: MusicBrainzRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    data class SongLocationInfo(
        @StringRes val labelRes: Int,
        val value: String,
        val isCloud: Boolean,
    )

    enum class ToneTarget {
        Ringtone,
        Notification,
        Alarm,
    }

    sealed interface ToneActionResult {
        data class Success(val message: String) : ToneActionResult
        data class NeedsSystemWritePermission(val message: String) : ToneActionResult
        data class Error(val message: String) : ToneActionResult
    }

    sealed interface MusicBrainzUiState {
        data object Idle : MusicBrainzUiState
        data object Loading : MusicBrainzUiState
        data class Results(val matches: List<MusicBrainzMatch>) : MusicBrainzUiState
        data class Error(val message: String) : MusicBrainzUiState
        data object Applied : MusicBrainzUiState
    }

    private val _audioMeta = MutableStateFlow<AudioMeta?>(null)
    private val _resolvedArtists = MutableStateFlow<ImmutableList<Artist>>(persistentListOf())
    private val _musicBrainzState = MutableStateFlow<MusicBrainzUiState>(MusicBrainzUiState.Idle)
    private val _telegramTrack = MutableStateFlow<AppleMusicTrackWithVariants?>(null)
    private var telegramTrackObserveJob: Job? = null
    val resolvedArtists: StateFlow<ImmutableList<Artist>> = _resolvedArtists.asStateFlow()

    val audioMeta: StateFlow<AudioMeta?> = _audioMeta.asStateFlow()
    val musicBrainzState: StateFlow<MusicBrainzUiState> = _musicBrainzState.asStateFlow()
    val telegramTrack: StateFlow<AppleMusicTrackWithVariants?> = _telegramTrack.asStateFlow()
    val downloadStates: StateFlow<Map<TelegramVariantKey, TelegramDownloadState>> =
        telegramDownloadManager.downloadStates

    fun bindSong(song: Song) {
        _musicBrainzState.value = MusicBrainzUiState.Idle
        telegramTrackObserveJob?.cancel()
        if (!song.contentUriString.startsWith("tg://", ignoreCase = true)) {
            _telegramTrack.value = null
            return
        }
        val songId = song.id.toLongOrNull() ?: return
        telegramTrackObserveJob = viewModelScope.launch {
            telegramDownloadManager.observeTrackBySongId(songId).collect { observed ->
                _telegramTrack.value = observed ?: telegramDownloadManager.findTrackBySongId(songId)
            }
        }
    }

    fun downloadTelegramTrack(song: Song, codec: String? = null) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            val track = _telegramTrack.value ?: telegramDownloadManager.findTrackBySongId(songId)
                ?: return@launch
            telegramDownloadManager.enqueueDownload(track.appleTrackId, codec)
            _telegramTrack.value = telegramDownloadManager.findTrackBySongId(songId)
        }
    }

    fun cancelTelegramDownload(trackId: String, codec: String) {
        telegramDownloadManager.cancelDownload(trackId, codec)
    }

    fun deleteTelegramDownload(song: Song, trackId: String, codec: String) {
        val songId = song.id.toLongOrNull() ?: return
        viewModelScope.launch {
            telegramDownloadManager.deleteDownload(trackId, codec)
            _telegramTrack.value = telegramDownloadManager.findTrackBySongId(songId)
        }
    }

    fun searchMusicBrainz(song: Song) {
        if (_musicBrainzState.value is MusicBrainzUiState.Loading) return
        viewModelScope.launch {
            _musicBrainzState.value = MusicBrainzUiState.Loading
            _musicBrainzState.value = runCatching { musicBrainzRepository.search(song) }
                .fold(
                    onSuccess = { MusicBrainzUiState.Results(it) },
                    onFailure = {
                        MusicBrainzUiState.Error(
                            it.localizedMessage
                                ?: appContext.getString(R.string.musicbrainz_search_failed_fallback)
                        )
                    }
                )
        }
    }

    fun applyMusicBrainzMatch(song: Song, match: MusicBrainzMatch) {
        viewModelScope.launch {
            _musicBrainzState.value = MusicBrainzUiState.Loading
            _musicBrainzState.value = runCatching {
                musicBrainzRepository.apply(song, match)
            }.fold(
                onSuccess = { MusicBrainzUiState.Applied },
                onFailure = {
                    MusicBrainzUiState.Error(
                        it.localizedMessage
                            ?: appContext.getString(R.string.musicbrainz_save_failed_fallback)
                    )
                }
            )
        }
    }

    fun dismissMusicBrainz() {
        _musicBrainzState.value = MusicBrainzUiState.Idle
    }

    fun loadArtistsForSong(song: Song) {
        val refs = song.artists
        if (refs.isEmpty() || refs.size < 2) {
            _resolvedArtists.value = persistentListOf()
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ids = refs.map { it.id }.filter { it > 0L }.distinct()
            val entitiesById = if (ids.isNotEmpty()) {
                musicDao.getArtistsByIds(ids).associateBy { it.id }
            } else {
                emptyMap()
            }
            val resolved = refs.map { ref ->
                entitiesById[ref.id]?.toArtist()
                    ?: Artist(id = ref.id, name = ref.name, songCount = 0)
            }
            _resolvedArtists.value = resolved.toImmutableList()
        }
    }

    suspend fun readSourceUrl(song: Song): String? = withContext(Dispatchers.IO) {
        song.path.takeIf { it.isNotBlank() }?.let(::File)?.takeIf(File::isFile)?.let { file ->
            return@withContext AudioMetadataReader.readSourceUrl(appContext, Uri.fromFile(file))
        }
        val uri = song.contentUriString.toUri()
        if (uri.scheme == "content" || uri.scheme == "file") {
            AudioMetadataReader.readSourceUrl(appContext, uri)
        } else {
            null
        }
    }

    fun loadAudioMeta(song: Song) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val meta = AudioMetaUtils.getAudioMetadata(
                musicDao = musicDao,
                id = song.id.toLongOrNull() ?: -1L,
                filePath = song.path,
                deepScan = false
            )
            _audioMeta.value = meta
        }
    }

    fun getSongLocationInfo(song: Song): SongLocationInfo {
        if (song.contentUriString.startsWith("tg://", ignoreCase = true)) {
            val localFile = song.path.takeIf { it.isNotBlank() && File(it).exists() }
            if (localFile != null) {
                return SongLocationInfo(
                    labelRes = R.string.song_info_label_path,
                    value = localFile,
                    isCloud = false,
                )
            }
            return SongLocationInfo(
                labelRes = R.string.song_info_label_provider,
                value = "Telegram Music Channel",
                isCloud = true,
            )
        }
        return SongLocationInfo(
            labelRes = R.string.song_info_label_path,
            value = song.path,
            isCloud = false,
        )
    }

    fun hasSystemWritePermission(): Boolean {
        return Settings.System.canWrite(appContext)
    }

    fun createSystemWriteSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = "package:${appContext.packageName}".toUri()
        }
    }

    fun setSongAsTone(song: Song, target: ToneTarget, onComplete: (ToneActionResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                setSongAsToneInternal(song, target)
            }
            onComplete(result)
        }
    }

    fun isSongEditable(song: Song): Boolean {
        if (song.path.isNotBlank()) {
            val file = File(song.path)
            return file.exists() && file.isFile
        }

        val uri = song.contentUriString
        return uri.startsWith("content://") || uri.startsWith("file://")
    }

    private suspend fun setSongAsToneInternal(song: Song, target: ToneTarget): ToneActionResult {
        val ringtoneUri = runCatching { resolveMediaStoreAudioUri(song) }.getOrNull()
            ?: return ToneActionResult.Error(
                appContext.getString(R.string.song_info_ringtone_missing_file)
            )

        if (!Settings.System.canWrite(appContext)) {
            return ToneActionResult.NeedsSystemWritePermission(
                appContext.getString(R.string.song_info_ringtone_permission_prompt)
            )
        }

        return runCatching {
            markAsToneCandidate(ringtoneUri, target)
            RingtoneManager.setActualDefaultRingtoneUri(
                appContext,
                target.ringtoneManagerType,
                ringtoneUri,
            )
            ToneActionResult.Success(
                appContext.getString(
                    R.string.song_info_tone_success,
                    song.title,
                    appContext.getString(target.successLabelResId),
                )
            )
        }.getOrElse { throwable ->
            ToneActionResult.Error(
                appContext.getString(
                    R.string.song_info_ringtone_failed,
                    throwable.localizedMessage ?: throwable.javaClass.simpleName
                )
            )
        }
    }

    private suspend fun resolveMediaStoreAudioUri(song: Song): Uri? {
        song.id.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { id ->
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            }
            ?.takeIf(::mediaStoreAudioExists)
            ?.let { return it }

        song.contentUriString
            .takeIf { it.startsWith("content://") }
            ?.toUri()
            ?.takeIf { it.authority == MediaStore.AUTHORITY }
            ?.let { return it }

        findMediaStoreAudioUriByPath(song.path)?.let { return it }

        val file = File(song.path)
        if (!file.exists()) return null

        return scanAudioFile(file, song.mimeType)
            ?.takeIf { it.authority == MediaStore.AUTHORITY }
            ?: findMediaStoreAudioUriByPath(song.path)
    }

    private fun findMediaStoreAudioUriByPath(path: String): Uri? {
        if (path.isBlank()) return null
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.Audio.Media.DATA} = ?"
        val selectionArgs = arrayOf(path)

        return runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        }.getOrNull()
    }

    private suspend fun scanAudioFile(file: File, mimeType: String?): Uri? =
        suspendCancellableCoroutine { continuation ->
            val mimeTypes = mimeType
                ?.takeIf { it.isNotBlank() }
                ?.let { arrayOf(it) }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(file.absolutePath),
                mimeTypes,
            ) { _, uri ->
                if (continuation.isActive) {
                    continuation.resume(uri)
                }
            }
        }

    private fun mediaStoreAudioExists(uri: Uri): Boolean {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media._ID),
                null,
                null,
                null,
            )?.use { cursor ->
                cursor.moveToFirst()
            } == true
        }.getOrDefault(false)
    }

    private fun markAsToneCandidate(uri: Uri, target: ToneTarget) {
        runCatching {
            val values = ContentValues().apply {
                when (target) {
                    ToneTarget.Ringtone -> put(MediaStore.Audio.Media.IS_RINGTONE, true)
                    ToneTarget.Notification -> put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                    ToneTarget.Alarm -> put(MediaStore.Audio.Media.IS_ALARM, true)
                }
            }
            appContext.contentResolver.update(uri, values, null, null)
        }
    }

    private val ToneTarget.ringtoneManagerType: Int
        get() = when (this) {
            ToneTarget.Ringtone -> RingtoneManager.TYPE_RINGTONE
            ToneTarget.Notification -> RingtoneManager.TYPE_NOTIFICATION
            ToneTarget.Alarm -> RingtoneManager.TYPE_ALARM
        }

    private val ToneTarget.successLabelResId: Int
        get() = when (this) {
            ToneTarget.Ringtone -> R.string.song_info_tone_ringtone_label
            ToneTarget.Notification -> R.string.song_info_tone_notification_label
            ToneTarget.Alarm -> R.string.song_info_tone_alarm_label
        }
}
