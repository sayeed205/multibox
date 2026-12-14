package com.hitarashi.multibox.utils

import java.io.File

fun MultiboxDirectories.rootDirectory(): File = File(rootDirectoryPath())

fun MultiboxDirectories.musicDirectory(): File = File(musicDirectoryPath())

fun MultiboxDirectories.moviesDirectory(): File = File(moviesDirectoryPath())

fun MultiboxDirectories.showsDirectory(): File = File(showsDirectoryPath())

fun MultiboxDirectories.animeDirectory(): File = File(animeDirectoryPath())

fun MultiboxDirectories.readingsDirectory(): File = File(readingsDirectoryPath())

fun MultiboxDirectories.ensureAllDirectories(): List<File> =
    ensureAllDirectoryPaths().map(::File)

fun MultiboxDirectories.offlineMusicTrackFile(
    artist: String,
    album: String,
    title: String,
    codecLabel: String,
    originalFileName: String,
    mimeType: String?,
    musicDir: File = musicDirectory()
): File = File(
    offlineMusicTrackPath(
        artist = artist,
        album = album,
        title = title,
        codecLabel = codecLabel,
        originalFileName = originalFileName,
        mimeType = mimeType,
        musicDirPath = musicDir.absolutePath
    )
)

fun MultiboxDirectories.offlineVideoStreamFile(
    mediaType: String,
    title: String,
    seasonNumber: Int,
    episodeNumber: Int,
    kind: String,
    lang: String?,
    originalFileName: String,
    mimeType: String?
): File = File(
    offlineVideoStreamPath(
        mediaType = mediaType,
        title = title,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        kind = kind,
        lang = lang,
        originalFileName = originalFileName,
        mimeType = mimeType
    )
)
