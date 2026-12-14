package com.hitarashi.multibox.shared.ui.components

import com.hitarashi.multibox.utils.PlaybackSpeedSpec
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatOneDecimal(value: Double): String {
    val roundedTenths = (value * 10.0).roundToInt()
    val sign = if (roundedTenths < 0) "-" else ""
    val absTenths = abs(roundedTenths)
    return "$sign${absTenths / 10}.${absTenths % 10}"
}

object AudioMetaUtils {
    fun mimeTypeToFormat(mimeType: String?): String {
        val normalized = mimeType
            ?.trim()
            ?.lowercase()
            ?.substringBefore(';')
            ?: return "-"

        if (normalized.isBlank()) return "-"

        return when {
            normalized == "audio/mpeg" ||
                normalized == "audio/mp3" ||
                normalized == "audio/x-mp3" ||
                normalized == "audio/mpeg3" -> "mp3"

            normalized == "audio/flac" ||
                normalized == "audio/x-flac" -> "flac"

            normalized == "audio/wav" ||
                normalized == "audio/x-wav" ||
                normalized == "audio/wave" ||
                normalized == "audio/vnd.wave" -> "wav"

            normalized == "audio/ogg" ||
                normalized == "application/ogg" ||
                normalized == "audio/vorbis" ||
                normalized == "audio/x-vorbis" -> "ogg"

            normalized == "audio/opus" ||
                normalized == "audio/x-opus" -> "opus"

            normalized == "audio/mp4" ||
                normalized == "audio/m4a" ||
                normalized == "audio/x-m4a" -> "m4a"

            normalized == "audio/mp4a-latm" ||
                normalized == "audio/aac" ||
                normalized == "audio/aacp" -> "aac"

            normalized == "audio/alac" ||
                normalized == "audio/x-alac" -> "alac"

            normalized == "audio/aiff" ||
                normalized == "audio/x-aiff" ||
                normalized == "audio/aif" ||
                normalized == "audio/x-aifc" -> "aiff"

            normalized == "audio/x-ms-wma" ||
                normalized == "audio/wma" -> "wma"

            normalized == "audio/eac3-joc" -> "dolby"

            normalized == "audio/eac3" -> "ec3"

            normalized == "audio/ac3" -> "ac3"

            normalized == "audio/vnd.dts" ||
                normalized == "audio/vnd.dts.hd" -> "dts"

            normalized == "audio/midi" ||
                normalized == "audio/x-midi" ||
                normalized == "audio/sp-midi" ||
                normalized == "audio/x-mid" -> "midi"

            normalized.contains("alac") -> "alac"
            normalized.contains("eac3-joc") -> "dolby"
            normalized.contains("eac3") -> "ec3"
            normalized.contains("ac3") -> "ac3"
            normalized.contains("mp4a") || normalized.contains("aac") -> "aac"
            normalized.contains("flac") -> "flac"
            normalized.contains("opus") -> "opus"
            normalized.contains("vorbis") || normalized.contains("ogg") -> "ogg"
            normalized.contains("wav") || normalized.contains("wave") -> "wav"
            normalized.contains("mpeg") || normalized.contains("mp3") -> "mp3"
            normalized.contains("aiff") || normalized.contains("aif") -> "aiff"
            normalized.contains("wma") -> "wma"
            normalized.contains("dts") -> "dts"
            normalized.contains("midi") || normalized.contains("x-mid") -> "midi"
            normalized.startsWith("audio/") -> normalized.substringAfter("audio/").ifBlank { "-" }
            else -> "-"
        }
    }

    /**
     * Resolves an elementary codec MIME type from a player/container MIME type and an optional
     * RFC 6381 codec string (such as `"alac"`, `"ec-3"`, `"mp4a.40.2"`), preferring the actual
     * audio codec over generic container MIME types like `"audio/mp4"`.
     */
    fun resolveCodecMime(sampleMimeType: String?, codecs: String?): String? {
        val normSample = sampleMimeType?.trim()?.lowercase()?.substringBefore(';')?.takeIf { it.isNotBlank() }
        val normCodecs = codecs?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        if (normCodecs != null) {
            when {
                normCodecs.contains("alac") -> return "audio/alac"
                normCodecs.contains("joc") -> return "audio/eac3-joc"
                normCodecs.contains("ec-3") || normCodecs.contains("ec+3") || normCodecs.contains("eac3") ->
                    return "audio/eac3"
                normCodecs.contains("ac-3") -> return "audio/ac3"
                normCodecs.contains("flac") -> return "audio/flac"
                normCodecs.contains("opus") -> return "audio/opus"
                normCodecs.contains("vorbis") -> return "audio/vorbis"
                normCodecs.contains("mp4a") -> return "audio/aac"
            }
        }
        return when (normSample) {
            "audio/mp4a-latm" -> "audio/aac"
            else -> normSample ?: sampleMimeType?.takeIf { it.isNotBlank() }
        }
    }
}

object PlaybackSpeedUtils {
    const val MIN_HUNDREDTHS = PlaybackSpeedSpec.MIN_HUNDREDTHS
    const val MAX_HUNDREDTHS = PlaybackSpeedSpec.MAX_HUNDREDTHS
    const val DEFAULT_HUNDREDTHS = PlaybackSpeedSpec.DEFAULT_HUNDREDTHS
    const val FINE_STEP_HUNDREDTHS = PlaybackSpeedSpec.FINE_STEP_HUNDREDTHS

    const val MIN_SPEED = PlaybackSpeedSpec.MIN_SPEED
    const val MAX_SPEED = PlaybackSpeedSpec.MAX_SPEED
    const val DEFAULT_SPEED = PlaybackSpeedSpec.DEFAULT_SPEED
    const val SLIDER_STEPS = PlaybackSpeedSpec.SLIDER_STEPS
    val PRESETS: List<Float> = PlaybackSpeedSpec.PRESETS
    const val MAX_INPUT_LENGTH = 5

    private const val ARABIC_DECIMAL_SEPARATOR = '٫'
    private val INPUT_PATTERN = Regex("""^\d{0,2}([.,]\d{0,2})?$""")

    fun toHundredths(speed: Float): Int = PlaybackSpeedSpec.toHundredths(speed)
    fun normalize(speed: Float): Float = PlaybackSpeedSpec.normalize(speed)

    fun snapToFineStep(speed: Float): Float {
        if (!speed.isFinite()) return DEFAULT_SPEED
        val stepsPerUnit = 100f / FINE_STEP_HUNDREDTHS
        val ticks = (speed.coerceIn(MIN_SPEED, MAX_SPEED) * stepsPerUnit).roundToInt()
        return (ticks * FINE_STEP_HUNDREDTHS).coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS) / 100f
    }

    fun stepBy(speed: Float, direction: Int): Float {
        val hundredths = toHundredths(speed)
        val step = FINE_STEP_HUNDREDTHS
        val next = if (direction > 0) {
            (hundredths / step + 1) * step
        } else {
            ((hundredths + step - 1) / step - 1) * step
        }
        return next.coerceIn(MIN_HUNDREDTHS, MAX_HUNDREDTHS) / 100f
    }

    fun canStep(speed: Float, direction: Int): Boolean {
        val hundredths = toHundredths(speed)
        return if (direction > 0) hundredths < MAX_HUNDREDTHS else hundredths > MIN_HUNDREDTHS
    }

    fun matches(a: Float, b: Float): Boolean = toHundredths(a) == toHundredths(b)

    fun isNormal(speed: Float): Boolean = toHundredths(speed) == DEFAULT_HUNDREDTHS

    fun parse(input: String): Float? {
        val cleaned = input.trim().trimEnd('×', 'x', 'X').trim()
            .map { char ->
                when {
                    char == ARABIC_DECIMAL_SEPARATOR -> '.'
                    char.isDigit() -> '0' + char.digitToInt()
                    else -> char
                }
            }
            .joinToString("")
        if (cleaned.none { it in '0'..'9' } || !INPUT_PATTERN.matches(cleaned)) return null
        val normalized = cleaned.replace(',', '.')
        val parts = normalized.split('.')
        val whole = (parts.getOrNull(0)?.takeIf { it.isNotEmpty() }?.toIntOrNull()) ?: 0
        val fracRaw = parts.getOrNull(1).orEmpty()
        val frac = when (fracRaw.length) {
            0 -> 0
            1 -> fracRaw.toInt() * 10
            2 -> fracRaw.toInt()
            else -> return null
        }
        val hundredths = whole * 100 + frac
        return if (hundredths in MIN_HUNDREDTHS..MAX_HUNDREDTHS) hundredths / 100f else null
    }

    fun isEditableInput(text: String): Boolean {
        if (text.length > MAX_INPUT_LENGTH) return false
        var separators = 0
        for (char in text) {
            when {
                char.isDigit() -> Unit
                char == '.' || char == ',' || char == ARABIC_DECIMAL_SEPARATOR -> separators++
                else -> return false
            }
        }
        return separators <= 1
    }

    fun formatCompact(speed: Float, decimalSeparator: Char = '.'): String {
        val hundredths = toHundredths(speed)
        val whole = hundredths / 100
        val fraction = hundredths % 100
        return when {
            fraction == 0 -> "$whole"
            fraction % 10 == 0 -> "$whole$decimalSeparator${fraction / 10}"
            else -> "$whole$decimalSeparator${fraction.toString().padStart(2, '0')}"
        }
    }

    fun formatFixed(speed: Float, decimalSeparator: Char = '.'): String {
        val hundredths = toHundredths(speed)
        return "${hundredths / 100}$decimalSeparator${(hundredths % 100).toString().padStart(2, '0')}"
    }
}
