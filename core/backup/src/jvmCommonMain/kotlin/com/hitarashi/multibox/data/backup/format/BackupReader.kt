package com.hitarashi.multibox.data.backup.format

import com.hitarashi.multibox.data.backup.model.BackupManifest
import com.hitarashi.multibox.utils.platformIoDispatcher
import java.io.InputStream
import java.io.Reader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class BackupReader(
    private val openInputStream: (String) -> InputStream?,
    private val json: Json,
    private val formatDetector: BackupFormatDetector,
    private val legacyAdapter: LegacyPayloadAdapter
) : BackupArchiveReader {

    companion object {
        const val MAX_MANIFEST_BYTES = BackupLimits.MAX_MANIFEST_BYTES
        const val MAX_MODULE_PAYLOAD_BYTES = BackupLimits.MAX_MODULE_PAYLOAD_BYTES
        const val MAX_LEGACY_BACKUP_BYTES = BackupLimits.MAX_LEGACY_BACKUP_BYTES
    }

    /**
     * Reads only the manifest from a backup file (efficient for inspection/preview).
     */
    override suspend fun readManifest(uriString: String): Result<BackupManifest> = withContext(platformIoDispatcher) {
        runCatching {
            val format = detectFormatInternal(uriString)

            when (format) {
                BackupFormatDetector.Format.PXPL_V4_ENCRYPTED -> throw BackupEncryptedException()
                BackupFormatDetector.Format.PXPL_V3_ZIP -> {
                    readManifestFromZip(uriString)
                }
                BackupFormatDetector.Format.PXPL_V2_GZIP,
                BackupFormatDetector.Format.LEGACY_GZIP,
                BackupFormatDetector.Format.LEGACY_RAW -> {
                    val rawJson = decompressLegacy(uriString, format)
                    val (manifest, _) = legacyAdapter.adapt(rawJson)
                    manifest
                }
                BackupFormatDetector.Format.UNKNOWN -> {
                    throw IllegalArgumentException("Unrecognized backup file format")
                }
            }
        }
    }

    /**
     * Reads a specific module's JSON payload from the backup.
     */
    override suspend fun readModulePayload(uriString: String, moduleKey: String): Result<String> = withContext(platformIoDispatcher) {
        runCatching {
            val format = detectFormatInternal(uriString)

            when (format) {
                BackupFormatDetector.Format.PXPL_V4_ENCRYPTED -> throw BackupEncryptedException()
                BackupFormatDetector.Format.PXPL_V3_ZIP -> {
                    readEntryFromZip(uriString, "$moduleKey.json", MAX_MODULE_PAYLOAD_BYTES)
                        ?: throw IllegalArgumentException("Module '$moduleKey' not found in backup")
                }
                BackupFormatDetector.Format.PXPL_V2_GZIP,
                BackupFormatDetector.Format.LEGACY_GZIP,
                BackupFormatDetector.Format.LEGACY_RAW -> {
                    val rawJson = decompressLegacy(uriString, format)
                    val (_, modules) = legacyAdapter.adapt(rawJson)
                    modules[moduleKey]
                        ?: throw IllegalArgumentException("Module '$moduleKey' not found in legacy backup")
                }
                BackupFormatDetector.Format.UNKNOWN -> {
                    throw IllegalArgumentException("Unrecognized backup file format")
                }
            }
        }
    }

    /**
     * Reads all module payloads from the backup.
     */
    override suspend fun readAllModulePayloads(uriString: String): Result<Map<String, String>> = withContext(platformIoDispatcher) {
        runCatching {
            val format = detectFormatInternal(uriString)

            when (format) {
                BackupFormatDetector.Format.PXPL_V4_ENCRYPTED -> throw BackupEncryptedException()
                BackupFormatDetector.Format.PXPL_V3_ZIP -> {
                    readAllEntriesFromZip(uriString, MAX_MODULE_PAYLOAD_BYTES)
                }
                BackupFormatDetector.Format.PXPL_V2_GZIP,
                BackupFormatDetector.Format.LEGACY_GZIP,
                BackupFormatDetector.Format.LEGACY_RAW -> {
                    val rawJson = decompressLegacy(uriString, format)
                    val (_, modules) = legacyAdapter.adapt(rawJson)
                    modules
                }
                BackupFormatDetector.Format.UNKNOWN -> {
                    throw IllegalArgumentException("Unrecognized backup file format")
                }
            }
        }
    }

    /**
     * Detects the format of the backup file.
     */
    override suspend fun detectFormat(uriString: String): Result<BackupFormatDetector.Format> = withContext(platformIoDispatcher) {
        runCatching {
            detectFormatInternal(uriString)
        }
    }

    private fun detectFormatInternal(uriString: String): BackupFormatDetector.Format {
        return openInputStream(uriString)?.use { input ->
            val header = formatDetector.readHeader(input)
            formatDetector.detect(header)
        }
            ?: throw IllegalStateException("Unable to open backup file")
    }

    private fun readManifestFromZip(uriString: String): BackupManifest {
        val rawJson = readEntryFromZip(
            uriString = uriString,
            entryName = BackupManifest.MANIFEST_FILENAME,
            maxChars = MAX_MANIFEST_BYTES
        )
            ?: throw IllegalArgumentException("Manifest not found in backup archive")
        return json.decodeFromString<BackupManifest>(rawJson)
    }

    private fun readEntryFromZip(uriString: String, entryName: String, maxChars: Int): String? {
        openInputStream(uriString)?.use { raw ->
            skipFully(raw, BackupFormatDetector.PXPL_MAGIC_SIZE)
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (isSuspiciousEntryName(entry.name)) {
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }
                    if (entry.name == entryName) {
                        return zip.bufferedReader(Charsets.UTF_8).use { reader ->
                            readTextLimited(
                                reader = reader,
                                maxChars = maxChars,
                                sourceLabel = "Backup entry '$entryName'"
                            )
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return null
    }

    private fun readAllEntriesFromZip(uriString: String, maxChars: Int): Map<String, String> {
        val entries = mutableMapOf<String, String>()
        openInputStream(uriString)?.use { raw ->
            skipFully(raw, BackupFormatDetector.PXPL_MAGIC_SIZE)
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!isSuspiciousEntryName(name) &&
                        name != BackupManifest.MANIFEST_FILENAME &&
                        name.endsWith(".json")
                    ) {
                        val key = name.removeSuffix(".json")
                        entries[key] = zip.bufferedReader(Charsets.UTF_8).use { reader ->
                            readTextLimited(
                                reader = reader,
                                maxChars = maxChars,
                                sourceLabel = "Backup entry '$name'"
                            )
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw IllegalStateException("Unable to open backup file")
        return entries
    }

    private fun isSuspiciousEntryName(name: String): Boolean {
        return name.contains("..") ||
            name.contains('/') ||
            name.contains('\\') ||
            name.contains(' ')
    }

    private fun decompressLegacy(uriString: String, format: BackupFormatDetector.Format): String {
        val input = openInputStream(uriString)
            ?: throw IllegalStateException("Unable to open backup file")

        return input.use { raw ->
            val source = when (format) {
                BackupFormatDetector.Format.PXPL_V2_GZIP -> {
                    skipFully(raw, BackupFormatDetector.PXPL_MAGIC_SIZE)
                    GZIPInputStream(raw)
                }
                BackupFormatDetector.Format.LEGACY_GZIP -> {
                    GZIPInputStream(raw)
                }
                BackupFormatDetector.Format.LEGACY_RAW -> raw
                else -> throw IllegalArgumentException("Cannot decompress format: $format")
            }

            source.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).use { reader ->
                    readTextLimited(
                        reader = reader,
                        maxChars = MAX_LEGACY_BACKUP_BYTES,
                        sourceLabel = "Legacy backup payload"
                    )
                }
            }
        }
    }

    private fun readTextLimited(
        reader: Reader,
        maxChars: Int,
        sourceLabel: String
    ): String {
        val buffer = CharArray(DEFAULT_BUFFER_SIZE)
        val builder = StringBuilder(minOf(maxChars, DEFAULT_BUFFER_SIZE))
        var totalChars = 0

        while (true) {
            val read = reader.read(buffer)
            if (read == -1) break

            totalChars += read
            if (totalChars > maxChars) {
                throw IllegalArgumentException(
                    "$sourceLabel exceeds the ${maxChars / (1024 * 1024)}MB in-memory safety limit."
                )
            }

            builder.append(buffer, 0, read)
        }

        return builder.toString()
    }

    private fun skipFully(input: InputStream, byteCount: Int) {
        var remaining = byteCount
        while (remaining > 0) {
            val skipped = input.skip(remaining.toLong())
            if (skipped > 0) {
                remaining -= skipped.toInt()
                continue
            }

            if (input.read() == -1) {
                throw IllegalArgumentException("Backup file is truncated.")
            }
            remaining--
        }
    }
}
