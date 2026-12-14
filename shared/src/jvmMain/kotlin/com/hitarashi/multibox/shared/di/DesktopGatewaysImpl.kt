package com.hitarashi.multibox.shared.di

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.database.AlbumEntity
import com.hitarashi.multibox.data.database.ArtistEntity
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.SongArtistCrossRef
import com.hitarashi.multibox.data.database.SongEntity
import com.hitarashi.multibox.data.database.SourceType
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.preferences.AppLanguage
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.update.AppUpdateGateway
import com.hitarashi.multibox.data.update.UpdateChannel
import com.hitarashi.multibox.data.update.UpdateStatus
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.data.worker.SyncProgress
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsPlatformGateway
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val DESKTOP_AUDIO_EXTENSIONS = setOf(
    "mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "alac", "wma"
)

private val DESKTOP_COVER_FILENAMES = listOf(
    "cover.jpg", "cover.jpeg", "cover.png",
    "folder.jpg", "folder.jpeg", "folder.png",
    "albumart.jpg", "front.jpg"
)

internal class DesktopLibrarySyncGateway(
    private val musicDao: MusicDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val json: Json
) : LibrarySyncGateway {

    private val log = Logger.withTag("DesktopLibrarySync")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var activeSyncJob: Job? = null

    private val _isSyncing = MutableStateFlow(false)
    override val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow(SyncProgress())
    override val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()

    private val _syncFailed = MutableSharedFlow<Unit>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val syncFailed: Flow<Unit> = _syncFailed.asSharedFlow()

    override fun sync() {
        launchScan(rebuild = false)
    }

    override fun fullSync(deepScan: Boolean) {
        launchScan(rebuild = deepScan)
    }

    override fun rebuildDatabase() {
        launchScan(rebuild = true)
    }

    override fun forceRefresh() {
        launchScan(rebuild = false)
    }

    private fun launchScan(rebuild: Boolean) {
        activeSyncJob?.cancel()
        activeSyncJob = scope.launch {
            syncMutex.withLock {
                _isSyncing.value = true
                _syncProgress.value = SyncProgress(
                    isRunning = true,
                    phase = SyncProgress.SyncPhase.FETCHING_MEDIASTORE
                )
                runCatching {
                    scanDirectoriesIntoDatabase(rebuild)
                }.onFailure { err ->
                    log.e(err) { "Desktop library scan failed" }
                    _syncFailed.tryEmit(Unit)
                }
                _syncProgress.value = SyncProgress(
                    isRunning = false,
                    isCompleted = true,
                    phase = SyncProgress.SyncPhase.COMPLETING
                )
                _isSyncing.value = false
            }
        }
    }

    private suspend fun scanDirectoriesIntoDatabase(rebuild: Boolean) {
        val configuredDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
            .map(::File)
            .filter { it.isDirectory }
        val roots = configuredDirs.ifEmpty {
            listOfNotNull(
                File(System.getProperty("user.home"), "Music").takeIf { it.isDirectory }
            )
        }
        if (roots.isEmpty()) return

        val blocked = userPreferencesRepository.blockedDirectoriesFlow.first()
        val files = roots.flatMap { root ->
            root.walkTopDown()
                .onEnter { dir -> dir.absolutePath !in blocked && !dir.name.startsWith(".") }
                .filter { it.isFile && it.extension.lowercase() in DESKTOP_AUDIO_EXTENSIONS }
                .toList()
        }.distinctBy { it.absolutePath }

        val existingPaths = if (!rebuild) {
            musicDao.getAllSongsList().associateBy { it.filePath }
        } else {
            emptyMap()
        }

        val total = files.size
        val songs = ArrayList<SongEntity>(total)
        val albumsMap = LinkedHashMap<Long, AlbumEntity>()
        val artistsMap = LinkedHashMap<Long, ArtistEntity>()
        val crossRefs = ArrayList<SongArtistCrossRef>(total)

        files.forEachIndexed { index, file ->
            if (index % 20 == 0 || index == total - 1) {
                _syncProgress.value = SyncProgress(
                    isRunning = true,
                    currentCount = index + 1,
                    totalCount = total,
                    phase = SyncProgress.SyncPhase.PROCESSING_FILES
                )
            }
            val existing = existingPaths[file.absolutePath]
            val parsed = if (existing != null && !rebuild) {
                existing
            } else {
                extractSongEntity(file)
            }
            songs += parsed
            albumsMap.putIfAbsent(
                parsed.albumId,
                AlbumEntity(
                    id = parsed.albumId,
                    title = parsed.albumName,
                    artistName = parsed.artistName,
                    artistId = parsed.artistId,
                    albumArtUriString = parsed.albumArtUriString,
                    songCount = 0,
                    dateAdded = parsed.dateAdded,
                    year = parsed.year,
                    albumArtist = parsed.albumArtist
                )
            )
            artistsMap.putIfAbsent(
                parsed.artistId,
                ArtistEntity(
                    id = parsed.artistId,
                    name = parsed.artistName,
                    trackCount = 0
                )
            )
            crossRefs += SongArtistCrossRef(
                songId = parsed.id,
                artistId = parsed.artistId,
                isPrimary = true
            )
        }

        _syncProgress.value = SyncProgress(
            isRunning = true,
            currentCount = total,
            totalCount = total,
            phase = SyncProgress.SyncPhase.SAVING_TO_DATABASE
        )
        musicDao.rebuildLocalMusicDataWithCrossRefs(
            songs = songs,
            albums = albumsMap.values.toList(),
            artists = artistsMap.values.toList(),
            crossRefs = crossRefs
        )
    }

    private fun extractSongEntity(file: File): SongEntity {
        val probe = probeViaFfprobe(file)
        val folderAlbum = file.parentFile?.name?.takeIf { it.isNotBlank() } ?: "Unknown Album"
        val folderArtist = file.parentFile?.parentFile?.name?.takeIf { it.isNotBlank() } ?: "Unknown Artist"

        val title = probe.title?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension
        val artist = probe.artist?.takeIf { it.isNotBlank() } ?: folderArtist
        val album = probe.album?.takeIf { it.isNotBlank() } ?: folderAlbum
        val albumArtist = probe.albumArtist?.takeIf { it.isNotBlank() } ?: artist

        val songId = stablePositiveId("local_song:${file.absolutePath}")
        val artistId = stablePositiveId("local_artist:${artist.lowercase()}")
        val albumId = stablePositiveId("local_album:${album.lowercase()}:$artistId")
        val artworkPath = findFolderCover(file.parentFile)?.toURI()?.toString()

        return SongEntity(
            id = songId,
            title = title,
            artistName = artist,
            artistId = artistId,
            albumArtist = albumArtist,
            albumArtistId = artistId,
            albumName = album,
            albumId = albumId,
            contentUriString = file.toURI().toString(),
            albumArtUriString = artworkPath,
            duration = probe.durationMs,
            genre = probe.genre,
            filePath = file.absolutePath,
            parentDirectoryPath = file.parentFile?.absolutePath.orEmpty(),
            trackNumber = probe.trackNumber,
            year = probe.year,
            dateAdded = file.lastModified(),
            mimeType = "audio/${file.extension.lowercase()}",
            sourceType = SourceType.LOCAL,
            mediaStoreDateAdded = file.lastModified() / 1000L,
            mediaStoreDateModified = file.lastModified() / 1000L
        )
    }

    private fun findFolderCover(dir: File?): File? {
        dir ?: return null
        return DESKTOP_COVER_FILENAMES.firstNotNullOfOrNull { name ->
            File(dir, name).takeIf { it.isFile }
        }
    }

    private data class ProbeResult(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val albumArtist: String? = null,
        val genre: String? = null,
        val trackNumber: Int = 0,
        val year: Int = 0,
        val durationMs: Long = 0L
    )

    private fun probeViaFfprobe(file: File): ProbeResult {
        return runCatching {
            val process = ProcessBuilder(
                "ffprobe", "-v", "quiet", "-print_format", "json", "-show_format", file.absolutePath
            ).redirectErrorStream(true).start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return ProbeResult()
            }
            if (process.exitValue() != 0) return ProbeResult()
            val rawJson = process.inputStream.bufferedReader().use { it.readText() }
            val format = json.parseToJsonElement(rawJson).jsonObject["format"]?.jsonObject
                ?: return ProbeResult()
            val durationSec = format["duration"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
            val tags = format["tags"]?.jsonObject
            fun tag(vararg keys: String): String? =
                keys.firstNotNullOfOrNull { key ->
                    tags?.entries?.firstOrNull { it.key.equals(key, ignoreCase = true) }
                        ?.value?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                }

            val rawTrack = tag("track")?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            val rawYear = tag("date", "year")?.take(4)?.toIntOrNull() ?: 0
            ProbeResult(
                title = tag("title"),
                artist = tag("artist"),
                album = tag("album"),
                albumArtist = tag("album_artist", "albumartist"),
                genre = tag("genre"),
                trackNumber = rawTrack,
                year = rawYear,
                durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
            )
        }.getOrDefault(ProbeResult())
    }

    private fun stablePositiveId(key: String): Long {
        var h = 1125899906842597L
        key.forEach { ch -> h = 31L * h + ch.code }
        val pos = abs(h)
        return if (pos == 0L) 1L else pos
    }
}

internal class DesktopAppUpdateGateway(
    private val preferences: UserPreferencesRepository
) : AppUpdateGateway {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val installedVersionName: String = "desktop"
    override val installedChannel: UpdateChannel = UpdateChannel.ALPHA
    override val selectedChannel: Flow<UpdateChannel> =
        preferences.updateChannelFlow.map { it ?: installedChannel }
    override val autoCheckEnabled: Flow<Boolean> =
        preferences.updateAutoCheckFlow.map { it ?: false }
    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.UpToDate(installedChannel))
    override val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    override fun checkNow() {
        _status.value = UpdateStatus.UpToDate(installedChannel)
    }

    override fun setChannel(channel: UpdateChannel) {
        scope.launch { preferences.setUpdateChannel(channel) }
    }

    override fun setAutoCheck(enabled: Boolean) {
        scope.launch { preferences.setUpdateAutoCheck(enabled) }
    }

    override fun downloadAndInstall() = Unit
    override fun cancel() = Unit
    override fun dismiss() {
        _status.value = UpdateStatus.Idle
    }
}

internal class DesktopSettingsPlatformGateway : SettingsPlatformGateway {
    override val pcmFloatOutputSupported: Boolean = true
    override val bitPerfectUsbOutputSupported: Boolean = false

    override fun currentLanguageTag(): String {
        val tag = Locale.getDefault().toLanguageTag()
        return AppLanguage.normalize(tag)
    }

    override fun applyLanguage(normalizedTag: String) {
        val target = if (normalizedTag == AppLanguage.SYSTEM.tag || normalizedTag.isBlank()) {
            Locale.getDefault()
        } else {
            Locale.forLanguageTag(normalizedTag)
        }
        Locale.setDefault(target)
    }

    override suspend fun getPreviewColorScheme(
        albumArtUri: String,
        paletteStyle: AlbumArtPaletteStyle,
        colorAccuracyLevel: Int
    ): ColorSchemePair? = null

    override suspend fun setFolderArtworkEnabled(enabled: Boolean) = Unit
    override fun updateAlbumArtCacheLimitMb(limitMb: Int) = Unit
    override fun testCrashMessage(): String = "Desktop diagnostics test triggered."
}

internal class DesktopPlaylistPlatformGateway(
    private val appFilesDirPath: String
) : PlaylistPlatformGateway {
    private val log = Logger.withTag("DesktopPlaylist")

    override suspend fun saveCoverImage(
        imageUri: String,
        uniqueId: String,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float
    ): String? = withContext(Dispatchers.IO) {
        val src = File(imageUri.removePrefix("file://"))
        if (!src.isFile) return@withContext null
        val coversDir = File(appFilesDirPath, "playlist_covers").apply { mkdirs() }
        val ext = src.extension.takeIf { it.isNotBlank() } ?: "jpg"
        val dest = File(coversDir, "${uniqueId}_cover.$ext")
        src.copyTo(dest, overwrite = true)
        dest.toURI().toString()
    }

    override fun deleteManagedCoverImage(path: String) {
        runCatching {
            val file = File(path.removePrefix("file://"))
            if (file.isFile && file.parentFile?.name == "playlist_covers") {
                file.delete()
            }
        }
    }

    override suspend fun parseM3u(uri: String): Pair<String, List<String>> = withContext(Dispatchers.IO) {
        val file = File(uri.removePrefix("file://"))
        if (!file.isFile) return@withContext "Imported Playlist" to emptyList()
        val entries = mutableListOf<String>()
        var playlistName = file.nameWithoutExtension.ifBlank { "Imported Playlist" }
        file.forEachLine { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val custom = line.substringAfter(':').trim()
                    if (custom.isNotBlank()) playlistName = custom
                }
                line.startsWith("#") -> Unit
                else -> {
                    val resolved = File(line)
                    val candidate = if (resolved.isAbsolute) resolved else File(file.parentFile, line)
                    entries += if (candidate.exists()) candidate.absolutePath else line
                }
            }
        }
        playlistName to entries
    }

    override suspend fun exportM3u(playlist: Playlist, songs: List<Song>, uri: String) {
        withContext(Dispatchers.IO) {
            val out = File(uri.removePrefix("file://")).apply { parentFile?.mkdirs() }
            val text = buildM3uContent(playlist, songs)
            out.writeText(text)
        }
    }

    override suspend fun exportPlaylistsAsM3u(playlistsWithSongs: List<Pair<Playlist, List<Song>>>) {
        withContext(Dispatchers.IO) {
            val exportDir = File(appFilesDirPath, "exported_playlists").apply { mkdirs() }
            playlistsWithSongs.forEach { (playlist, songs) ->
                val safeName = playlist.name.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { playlist.id }
                File(exportDir, "$safeName.m3u").writeText(buildM3uContent(playlist, songs))
            }
        }
    }

    override suspend fun showMessage(message: String) {
        log.i { message }
    }

    private fun buildM3uContent(playlist: Playlist, songs: List<Song>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${playlist.name}")
        songs.forEach { song ->
            val sec = (song.duration / 1000L).coerceAtLeast(-1L)
            appendLine("#EXTINF:$sec,${song.artist} - ${song.title}")
            appendLine(song.path.ifBlank { song.contentUriString })
        }
    }
}
