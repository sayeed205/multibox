package com.hitarashi.multibox.shared.presentation.viewmodel

const val UNKNOWN_GENRE_ID = "unknown"

fun encodePercentEncoded(raw: String): String {
    val bytes = raw.encodeToByteArray()
    val out = StringBuilder(bytes.size)
    for (b in bytes) {
        val code = b.toInt() and 0xFF
        val ch = Char(code)
        val unreserved = (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') ||
            ch == '-' || ch == '_' || ch == '.' || ch == '~'
        if (unreserved) {
            out.append(ch)
        } else if (ch == ' ') {
            out.append("%20")
        } else {
            out.append('%')
            out.append((code ushr 4).toString(16).uppercase())
            out.append((code and 0x0F).toString(16).uppercase())
        }
    }
    return out.toString()
}

internal fun decodePercentEncoded(raw: String, decodePlusAsSpace: Boolean = true): String {
    if ('%' !in raw && (!decodePlusAsSpace || '+' !in raw)) return raw
    val bytes = ByteArray(raw.length)
    var byteLen = 0
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        when {
            ch == '+' && decodePlusAsSpace -> {
                bytes[byteLen++] = ' '.code.toByte()
                i++
            }
            ch == '%' && i + 2 < raw.length -> {
                val hi = raw[i + 1].digitToIntOrNull(16)
                val lo = raw[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    bytes[byteLen++] = ((hi shl 4) or lo).toByte()
                    i += 3
                } else {
                    val encoded = ch.toString().encodeToByteArray()
                    encoded.copyInto(bytes, byteLen)
                    byteLen += encoded.size
                    i++
                }
            }
            ch.code < 0x80 -> {
                bytes[byteLen++] = ch.code.toByte()
                i++
            }
            else -> {
                val end = if (ch.isHighSurrogate() && i + 1 < raw.length && raw[i + 1].isLowSurrogate()) i + 2 else i + 1
                val encoded = raw.substring(i, end).encodeToByteArray()
                encoded.copyInto(bytes, byteLen)
                byteLen += encoded.size
                i = end
            }
        }
    }
    return bytes.decodeToString(0, byteLen)
}
