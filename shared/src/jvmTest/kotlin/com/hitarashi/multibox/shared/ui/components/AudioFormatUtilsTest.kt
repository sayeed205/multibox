package com.hitarashi.multibox.shared.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFormatUtilsTest {

    @Test
    fun `mimeTypeToFormat distinguishes codecs inside m4a container`() {
        assertEquals("m4a", AudioMetaUtils.mimeTypeToFormat("audio/mp4"))
        assertEquals("m4a", AudioMetaUtils.mimeTypeToFormat("audio/m4a"))
        assertEquals("aac", AudioMetaUtils.mimeTypeToFormat("audio/mp4a-latm"))
        assertEquals("aac", AudioMetaUtils.mimeTypeToFormat("audio/aac"))
        assertEquals("alac", AudioMetaUtils.mimeTypeToFormat("audio/alac"))
        assertEquals("flac", AudioMetaUtils.mimeTypeToFormat("audio/flac"))
        assertEquals("ec3", AudioMetaUtils.mimeTypeToFormat("audio/eac3"))
        assertEquals("dolby", AudioMetaUtils.mimeTypeToFormat("audio/eac3-joc"))
        assertEquals("ac3", AudioMetaUtils.mimeTypeToFormat("audio/ac3"))
    }

    @Test
    fun `resolveCodecMime extracts elementary codec over container mime`() {
        assertEquals("audio/alac", AudioMetaUtils.resolveCodecMime("audio/mp4", "alac"))
        assertEquals("audio/aac", AudioMetaUtils.resolveCodecMime("audio/mp4", "mp4a.40.2"))
        assertEquals("audio/aac", AudioMetaUtils.resolveCodecMime("audio/mp4a-latm", null))
        assertEquals("audio/eac3", AudioMetaUtils.resolveCodecMime("audio/mp4", "ec-3"))
        assertEquals("audio/eac3-joc", AudioMetaUtils.resolveCodecMime("audio/eac3-joc", "ec+3, joc"))
        assertEquals("audio/flac", AudioMetaUtils.resolveCodecMime("audio/mp4", "flac"))
        assertEquals("audio/mp4", AudioMetaUtils.resolveCodecMime("audio/mp4", null))
        assertNull(AudioMetaUtils.resolveCodecMime(null, null))
    }
}
