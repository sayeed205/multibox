package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.model.media.MediaStreamKind
import com.hitarashi.multibox.core.model.media.ParsedMediaCaption
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import kotlin.math.roundToLong

object VideoStreamPresenter {
    const val SUB_OFF_SENTINEL = "off"
    private const val TRACK_PREFIX = "track:"

    fun deriveQualityLabel(
        parsed: ParsedMediaCaption,
        height: Int,
        fileName: String
    ): String {
        val langTag = parsed.lang?.takeUnless { it == "und" }?.uppercase()
        return when (parsed.kind) {
            MediaStreamKind.VIDEO -> {
                val res = parsed.res?.takeIf { it.isNotBlank() } ?: when {
                    height >= 2000 || fileName.contains("2160p", ignoreCase = true) -> "2160p"
                    height >= 1400 || fileName.contains("1440p", ignoreCase = true) -> "1440p"
                    height >= 1000 || fileName.contains("1080p", ignoreCase = true) -> "1080p"
                    height >= 700 || fileName.contains("720p", ignoreCase = true) -> "720p"
                    height > 0 -> "${height}p"
                    else -> "Video"
                }
                val codec = prettyCodecName(parsed.codec) ?: when {
                    fileName.contains("hevc", true) || fileName.contains("x265", true) -> "HEVC"
                    fileName.contains("av1", true) -> "AV1"
                    fileName.contains("x264", true) || fileName.contains("h264", true) -> "H.264"
                    else -> null
                }
                val bitSuffix = parsed.bitDepth?.takeIf { it >= 10 }?.let { "${it}-bit" }
                val techSpec = listOfNotNull(codec, bitSuffix, parsed.hdr).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(res, techSpec, parsed.group).joinToString(" · ")
            }
            MediaStreamKind.AUDIO -> {
                val codec = prettyCodecName(parsed.codec)
                    ?: fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotBlank() }
                val formatSpec = listOfNotNull(codec, parsed.channels).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(langTag, formatSpec, parsed.title, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { "Audio" }
            }
            MediaStreamKind.SUBTITLE -> {
                val langsList = (if (parsed.langs.isNotEmpty()) parsed.langs else listOfNotNull(parsed.lang))
                    .map { it.uppercase() }
                    .distinct()
                    .takeUnless { it.singleOrNull() == "UND" }
                    .orEmpty()
                val langsPart = langsList.takeIf { it.isNotEmpty() }?.joinToString(", ")

                val singleLang = langsList.size <= 1
                val subNames = parsed.subs.map { entry ->
                    val stripped = if (singleLang) entry.substringAfter(": ", entry) else entry
                    stripped.trim()
                }.filter { it.isNotBlank() }

                val subsSummary = when {
                    subNames.isNotEmpty() && subNames.size <= 3 -> subNames.joinToString(", ")
                    subNames.isNotEmpty() -> {
                        val extra = subNames.size - 3
                        "${subNames.take(3).joinToString(", ")} (+$extra)"
                    }
                    else -> parsed.title?.takeUnless {
                        Regex("""\d+\s+subs,\s+\d+\s+fonts""", RegexOption.IGNORE_CASE).matches(it)
                    }
                }
                listOfNotNull(langsPart, subsSummary, parsed.group).distinct().joinToString(" · ").ifBlank {
                    val ext = fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotBlank() }
                    listOfNotNull(langTag, ext).joinToString(" ").ifBlank { "Subtitles" }
                }
            }
        }
    }

    fun deriveNotificationTrackSummary(
        parsed: ParsedMediaCaption,
        height: Int,
        fileName: String
    ): String {
        val langFull = prettyLanguageName(parsed.lang)
        return when (parsed.kind) {
            MediaStreamKind.VIDEO -> deriveQualityLabel(parsed, height, fileName)
            MediaStreamKind.AUDIO -> {
                val codec = prettyCodecName(parsed.codec)
                    ?: fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotBlank() }
                val formatSpec = listOfNotNull(codec, parsed.channels).joinToString(" ")
                    .takeIf { it.isNotBlank() }
                listOfNotNull(langFull, formatSpec, parsed.title, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { "Audio" }
            }
            MediaStreamKind.SUBTITLE -> {
                val langsList = (if (parsed.langs.isNotEmpty()) parsed.langs else listOfNotNull(parsed.lang))
                    .mapNotNull(::prettyLanguageName)
                    .distinct()
                val langsPart = langsList.takeIf { it.isNotEmpty() }?.joinToString(", ")
                val singleLang = langsList.size <= 1
                val subNames = parsed.subs.map { entry ->
                    if (singleLang) entry.substringAfter(": ", entry).trim() else entry.trim()
                }.filter { it.isNotBlank() }
                val subsSummary = when {
                    subNames.isNotEmpty() && subNames.size <= 3 -> subNames.joinToString(", ")
                    subNames.isNotEmpty() -> "${subNames.take(3).joinToString(", ")} (+${subNames.size - 3})"
                    else -> parsed.title?.takeUnless {
                        Regex("""\d+\s+subs,\s+\d+\s+fonts""", RegexOption.IGNORE_CASE).matches(it)
                    }
                }
                listOfNotNull(langsPart, subsSummary, parsed.group)
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { deriveQualityLabel(parsed, height, fileName) }
            }
        }
    }

    fun trackPreferenceKey(stream: TelegramMediaStreamEntity): String {
        return "$TRACK_PREFIX${stream.telegramMessageId}|${stream.lang.orEmpty()}|${stream.qualityLabel}"
    }

    fun formatAudioChipLabel(stream: TelegramMediaStreamEntity): String {
        val parts = stream.qualityLabel.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 3 && parts[2].startsWith(parts[1], ignoreCase = true)) {
            return (listOf(parts[0]) + parts.drop(2)).joinToString(" · ")
        }
        return stream.qualityLabel
    }

    fun formatSubtitleChipLabel(stream: TelegramMediaStreamEntity): String {
        val packGroup = stream.fontTitle?.takeIf {
            it.isNotBlank() && !it.contains("subs,", ignoreCase = true)
        }
        return if (packGroup != null && !stream.qualityLabel.contains(packGroup, ignoreCase = true)) {
            "$packGroup · ${stream.qualityLabel}"
        } else {
            stream.qualityLabel
        }
    }

    fun formatStreamFileSize(bytes: Long): String? {
        if (bytes <= 0L) return null
        val kib = 1024.0
        val mib = kib * 1024.0
        val gib = mib * 1024.0
        return when {
            bytes >= gib -> "${formatDecimal(bytes / gib, 2)} GB"
            bytes >= 100.0 * mib -> "${formatDecimal(bytes / mib, 0)} MB"
            bytes >= mib -> "${formatDecimal(bytes / mib, 1)} MB"
            bytes >= kib -> "${formatDecimal(bytes / kib, 0)} KB"
            else -> "$bytes B"
        }
    }

    fun presentVideoStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
        val parts = stream.qualityLabel.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
        val resolutionPart = parts.firstOrNull { Regex("""\d{3,4}p|4k|uhd""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            ?: stream.height.takeIf { it > 0 }?.let { "${it}p" }
        val remaining = parts.filter { it != resolutionPart }
        val primaryParts = buildList {
            resolutionPart?.let(::add)
            if (remaining.isNotEmpty()) {
                add(remaining.first())
            } else if (resolutionPart == null) {
                add(stream.qualityLabel.ifBlank { "Video" })
            }
        }
        val groupParts = remaining.drop(1)
        val supporting = buildList {
            groupParts.forEach(::add)
            if (stream.width > 0 && stream.height > 0) {
                add("${stream.width}×${stream.height}")
            }
            estimateBitrateLabel(stream.fileSizeBytes, stream.durationSec)?.let(::add)
        }.joinToString(" • ").takeIf { it.isNotEmpty() }

        return StreamTrackPresentation(
            primaryLabel = primaryParts.joinToString(" · "),
            supportingText = supporting,
            sizeLabel = formatStreamFileSize(stream.fileSizeBytes)
        )
    }

    fun presentAudioStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
        val label = formatAudioChipLabel(stream)
        val isCommentary = isCommentaryStream(stream)
        val langHint = stream.lang
            ?.trim()
            ?.uppercase()
            ?.takeIf { code -> code.isNotEmpty() && code != "UND" && !label.contains(code, ignoreCase = true) }
        val bitrate = estimateBitrateLabel(stream.fileSizeBytes, stream.durationSec)
        val supporting = buildList {
            if (isCommentary) add("Commentary track")
            langHint?.let(::add)
            bitrate?.let(::add)
        }.joinToString(" • ").takeIf { it.isNotEmpty() }

        return StreamTrackPresentation(
            primaryLabel = label,
            supportingText = supporting,
            sizeLabel = formatStreamFileSize(stream.fileSizeBytes),
            isSecondary = isCommentary
        )
    }

    fun presentSubtitleStream(stream: TelegramMediaStreamEntity): StreamTrackPresentation {
        val label = formatSubtitleChipLabel(stream)
        val isCommentary = isCommentaryStream(stream)
        val isForced = stream.qualityLabel.contains("forced", ignoreCase = true) ||
            stream.fileName.contains("forced", ignoreCase = true)
        val isSdh = isHearingImpairedLabel(stream.qualityLabel) || isHearingImpairedLabel(stream.fontTitle)
        val langHint = stream.lang
            ?.trim()
            ?.uppercase()
            ?.takeIf { code -> code.isNotEmpty() && code != "UND" && !label.contains(code, ignoreCase = true) }
        val supporting = buildList {
            if (isCommentary) add("Commentary")
            if (isForced) add("Forced")
            if (isSdh && !label.contains("SDH", ignoreCase = true)) add("SDH")
            langHint?.let(::add)
        }.joinToString(" • ").takeIf { it.isNotEmpty() }

        return StreamTrackPresentation(
            primaryLabel = label,
            supportingText = supporting,
            sizeLabel = formatStreamFileSize(stream.fileSizeBytes),
            isSecondary = isCommentary
        )
    }

    fun formatWatchCtaSubtitle(
        bundle: ResolvedPlaybackBundle,
        runtimeMinutes: Int?,
        remainingMinutes: Long?,
        hasResume: Boolean
    ): String {
        return buildList {
            if (hasResume && remainingMinutes != null && remainingMinutes > 0L) {
                add("${remainingMinutes}m left")
            } else {
                runtimeMinutes?.let { add("${it}m") }
            }
            val videoSpec = presentVideoStream(bundle.videoStream)
            val qualityText = listOfNotNull(videoSpec.primaryLabel, videoSpec.sizeLabel)
                .joinToString(" • ")
                .takeIf { it.isNotBlank() }
            qualityText?.let(::add)
            bundle.audioStream?.lang?.let { add(it.uppercase()) }
            bundle.subtitleStream?.lang?.let { add("SUB:${it.uppercase()}") }
        }.joinToString(" · ")
    }

    fun resolvePlaybackBundleSync(
        episodeGroup: MediaEpisodeGroup,
        title: MediaTitleWithStreams
    ): ResolvedPlaybackBundle? {
        val videos = episodeGroup.videoStreams
        if (videos.isEmpty()) return null
        val stickyPrefs = episodeGroup.progress ?: title.latestProgress

        val chosenVideo = stickyPrefs?.preferredVideoQuality?.let { prefQuality ->
            videos.firstOrNull { it.qualityLabel.equals(prefQuality, ignoreCase = true) }
        } ?: videos.maxWithOrNull(compareBy<TelegramMediaStreamEntity> { it.height }.thenBy { it.fileSizeBytes })
            ?: videos.first()

        val chosenAudio = stickyPrefs?.preferredAudioLang?.let { prefAudio ->
            matchPreferredStream(episodeGroup.audioStreams, prefAudio)
        } ?: episodeGroup.audioStreams.firstOrNull { !isCommentaryStream(it) }
            ?: episodeGroup.audioStreams.firstOrNull()

        val chosenSub = when (val prefSub = stickyPrefs?.preferredSubLang) {
            SUB_OFF_SENTINEL -> null
            null -> defaultSubtitleStream(episodeGroup.subtitleStreams)
            else -> matchPreferredStream(episodeGroup.subtitleStreams, prefSub)
                ?: defaultSubtitleStream(episodeGroup.subtitleStreams)
        }

        return ResolvedPlaybackBundle(
            episodeKey = episodeGroup.episode.episodeKey,
            videoStream = chosenVideo,
            audioStream = chosenAudio,
            subtitleStream = chosenSub
        )
    }

    fun isCommentaryStream(stream: TelegramMediaStreamEntity): Boolean =
        isCommentaryLabel(stream.qualityLabel) || isCommentaryLabel(stream.fontTitle)

    private fun defaultSubtitleStream(streams: List<TelegramMediaStreamEntity>): TelegramMediaStreamEntity? =
        streams.firstOrNull {
            (it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true)) &&
                !isCommentaryStream(it)
        } ?: streams.firstOrNull {
            it.lang.equals("en", ignoreCase = true) || it.lang.equals("eng", ignoreCase = true)
        } ?: streams.firstOrNull { !isCommentaryStream(it) }
            ?: streams.firstOrNull()

    fun isHearingImpairedLabel(label: String?): Boolean =
        label?.let {
            it.contains("SDH", ignoreCase = true) ||
                it.contains("(HI)", ignoreCase = true) ||
                it.contains("Hearing", ignoreCase = true)
        } == true

    private fun matchPreferredStream(
        streams: List<TelegramMediaStreamEntity>,
        pref: String
    ): TelegramMediaStreamEntity? {
        if (streams.isEmpty()) return null
        if (pref.startsWith(TRACK_PREFIX)) {
            val parts = pref.removePrefix(TRACK_PREFIX).split("|", limit = 3)
            val msgId = parts.getOrNull(0)?.toLongOrNull()
            val prefLang = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
            val prefLabel = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            val prefIsCommentary = prefLabel?.let(::isCommentaryLabel) == true
            return msgId?.let { id -> streams.firstOrNull { it.telegramMessageId == id } }
                ?: prefLabel?.let { lbl -> streams.firstOrNull { it.qualityLabel.equals(lbl, ignoreCase = true) } }
                ?: prefLang?.let { lang ->
                    streams.firstOrNull {
                        it.lang.equals(lang, ignoreCase = true) && isCommentaryStream(it) == prefIsCommentary
                    } ?: streams.firstOrNull { it.lang.equals(lang, ignoreCase = true) }
                }
        }
        if (pref.startsWith("msg:")) {
            val msgId = pref.removePrefix("msg:").toLongOrNull()
            return streams.firstOrNull { it.telegramMessageId == msgId }
        }
        return streams.firstOrNull { it.qualityLabel.equals(pref, ignoreCase = true) }
            ?: streams.firstOrNull { it.lang.equals(pref, ignoreCase = true) && !isCommentaryStream(it) }
            ?: streams.firstOrNull { it.lang.equals(pref, ignoreCase = true) }
    }

    private fun estimateBitrateLabel(bytes: Long, durationSec: Int): String? {
        if (bytes <= 0L || durationSec <= 0) return null
        val bps = (bytes * 8.0) / durationSec
        return when {
            bps >= 1_000_000.0 -> "${formatDecimal(bps / 1_000_000.0, 1)} Mbps"
            bps >= 1_000.0 -> "${formatDecimal(bps / 1_000.0, 0)} kbps"
            else -> null
        }
    }

    private fun formatDecimal(value: Double, decimals: Int): String {
        if (decimals <= 0) return value.roundToLong().toString()
        var factor = 1L
        repeat(decimals) { factor *= 10L }
        val scaled = (value * factor).roundToLong()
        val whole = scaled / factor
        val frac = (scaled % factor).let { if (it < 0) -it else it }.toString().padStart(decimals, '0')
        return "$whole.$frac"
    }

    private fun prettyCodecName(rawCodec: String?): String? {
        return when (rawCodec?.trim()?.lowercase()) {
            null, "" -> null
            "hevc", "h265", "x265" -> "HEVC"
            "h264", "avc", "x264" -> "H.264"
            "av1" -> "AV1"
            "vp9" -> "VP9"
            "opus" -> "Opus"
            "aac" -> "AAC"
            "eac3" -> "DDP"
            "ac3" -> "AC3"
            "truehd", "mlp" -> "TrueHD"
            "dts", "dca" -> "DTS"
            "flac" -> "FLAC"
            "vorbis" -> "Vorbis"
            "subrip", "srt" -> "SRT"
            "ass", "ssa" -> "ASS"
            "mks" -> "MKS"
            else -> rawCodec.trim().uppercase()
        }
    }

    private fun prettyLanguageName(code: String?): String? {
        val norm = code?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "und" }
            ?: return null
        return LANGUAGE_DISPLAY_NAMES[norm]
            ?: platformLanguageDisplayName(norm)
            ?: norm.uppercase()
    }

    private fun isCommentaryLabel(label: String?): Boolean =
        label?.contains("commentary", ignoreCase = true) == true

    private val LANGUAGE_DISPLAY_NAMES = mapOf(
        "jpn" to "Japanese", "ja" to "Japanese",
        "eng" to "English", "en" to "English", "enm" to "English",
        "spa" to "Spanish", "es" to "Spanish",
        "por" to "Portuguese", "pt" to "Portuguese",
        "fra" to "French", "fre" to "French", "fr" to "French",
        "deu" to "German", "ger" to "German", "de" to "German",
        "ita" to "Italian", "it" to "Italian",
        "rus" to "Russian", "ru" to "Russian",
        "ara" to "Arabic", "ar" to "Arabic",
        "kor" to "Korean", "ko" to "Korean",
        "zho" to "Chinese", "chi" to "Chinese", "zh" to "Chinese",
        "ben" to "Bengali", "bn" to "Bengali",
        "hin" to "Hindi", "hi" to "Hindi"
    )
}
