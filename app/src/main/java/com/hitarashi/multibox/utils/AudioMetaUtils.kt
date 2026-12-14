package com.hitarashi.multibox.utils

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.shared.ui.components.AudioMetaUtils as SharedAudioMetaUtils
import java.io.File
import java.util.Locale
import timber.log.Timber

object AudioMetaUtils {

    /**
     * Returns audio metadata for a given file path.
     * Tries MediaMetadataRetriever first, then falls back to MediaExtractor.
     */
    suspend fun getAudioMetadata(musicDao: MusicDao, id: Long, filePath: String, deepScan: Boolean): AudioMeta {
        val cached = musicDao.getAudioMetadataById(id)
        if (!deepScan && cached != null &&
            cached.mimeType != null &&
            cached.bitrate != null &&
            cached.sampleRate != null
        )
            return cached

        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return AudioMeta(null, null, null)

        var mimeType: String? = null
        var bitrate: Int? = null
        var sampleRate: Int? = null

        MediaMetadataRetrieverPool.withRetriever { retriever ->
            try {
                retriever.setDataSource(filePath)
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
                } else {
                    null
                }
            } catch (e: Exception) {
                Timber.tag("AudioMetaUtils").w("Retriever failed for $filePath: ${e.message}")
            }
        }

        try {
            MediaExtractor().apply {
                setDataSource(filePath)
                for (i in 0 until trackCount) {
                    val format: MediaFormat = getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME)
                    if (trackMime?.startsWith("audio/") == true) {
                        mimeType = if (isGenericContainerMime(mimeType)) trackMime else (mimeType ?: trackMime)
                        sampleRate =
                            sampleRate ?: format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        bitrate = bitrate ?: if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            format.getInteger(MediaFormat.KEY_BIT_RATE)
                        } else null
                        break
                    }
                }
                release()
            }
        } catch (e: Exception) {
            Timber.tag("AudioMetaUtils").w("Extractor failed for $filePath: ${e.message}")
        }

        return AudioMeta(mimeType, bitrate, sampleRate)

    }

    private fun isGenericContainerMime(mimeType: String?): Boolean {
        val normalized = mimeType?.trim()?.lowercase(Locale.ROOT)?.substringBefore(';') ?: return true
        return normalized.isBlank() ||
            normalized == "audio/mp4" ||
            normalized == "audio/m4a" ||
            normalized == "audio/x-m4a" ||
            normalized == "audio/ogg" ||
            normalized == "application/ogg" ||
            normalized == "video/mp4"
    }

    /**
     * MediaStore and MediaMetadataRetriever report Ogg Opus files with the container MIME type
     * (audio/ogg), which is indistinguishable from Ogg Vorbis; the .opus extension disambiguates.
     */
    fun resolveCodecMimeType(mimeType: String?, filePath: String?): String? {
        val normalized = mimeType?.trim()?.lowercase(Locale.ROOT)?.substringBefore(';')
        val isOggContainer = normalized == "audio/ogg" || normalized == "application/ogg"
        val isOpusFile = filePath?.substringAfterLast('.', "")?.equals("opus", ignoreCase = true) == true
        return if (isOggContainer && isOpusFile) "audio/opus" else mimeType
    }

    fun resolveCodecMime(sampleMimeType: String?, codecs: String?): String? =
        SharedAudioMetaUtils.resolveCodecMime(sampleMimeType, codecs)

    fun mimeTypeToFormat(mimeType: String?): String {
        val normalized = mimeType
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.substringBefore(';')
            ?: return "-"

        if (normalized.isBlank()) return "-"

        return when {
            normalized == "audio/amr" ||
                normalized == "audio/amr-wb" ||
                normalized == "audio/3gpp" -> "amr"

            normalized == "audio/evrc" ||
                normalized == "audio/x-evrc" -> "evrc"

            normalized == "audio/qcelp" ||
                normalized == "audio/x-qcelp" -> "qcelp"

            normalized == "audio/x-ima-adpcm" ||
                normalized == "audio/ima-adpcm" -> "ima"

            normalized.contains("amr") -> "amr"
            else -> SharedAudioMetaUtils.mimeTypeToFormat(mimeType)
        }
    }
}
