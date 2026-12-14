package com.hitarashi.multibox.data.listenbrainz

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

internal actual fun restrictCredentialFilePermissions(filePath: String) {
    val file = File(filePath)
    if (!file.exists()) return
    runCatching {
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setExecutable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }
    runCatching {
        Files.setPosixFilePermissions(
            file.toPath(),
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        )
    }
}
