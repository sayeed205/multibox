package com.hitarashi.multibox.data.backup.format

import java.io.InputStream

fun BackupFormatDetector.readHeader(inputStream: InputStream, size: Int = 8): ByteArray {
    val buffer = ByteArray(size)
    val bytesRead = inputStream.read(buffer)
    return if (bytesRead < 0) ByteArray(0) else if (bytesRead < size) buffer.copyOf(bytesRead) else buffer
}
