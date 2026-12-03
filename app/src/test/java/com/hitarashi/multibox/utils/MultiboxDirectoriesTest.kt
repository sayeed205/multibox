package com.hitarashi.multibox.utils

import android.os.Environment
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MultiboxDirectoriesTest {

    @TempDir
    lateinit var downloadsDir: File

    @AfterEach
    fun tearDown() {
        unmockkStatic(Environment::class)
    }

    @Test
    fun `constructs and creates Download Multibox directory tree`() {
        mockkStatic(Environment::class)
        every { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) } returns downloadsDir

        assertThat(MultiboxDirectories.rootDirectory()).isEqualTo(File(downloadsDir, "Multibox"))
        assertThat(MultiboxDirectories.musicDirectory()).isEqualTo(File(downloadsDir, "Multibox/Music"))
        assertThat(MultiboxDirectories.moviesDirectory()).isEqualTo(File(downloadsDir, "Multibox/Movies"))
        assertThat(MultiboxDirectories.showsDirectory()).isEqualTo(File(downloadsDir, "Multibox/Shows"))
        assertThat(MultiboxDirectories.animeDirectory()).isEqualTo(File(downloadsDir, "Multibox/Anime"))
        assertThat(MultiboxDirectories.readingsDirectory()).isEqualTo(File(downloadsDir, "Multibox/Readings"))

        val created = MultiboxDirectories.ensureAllDirectories()
        assertThat(created).hasSize(6)
        assertThat(created.all { it.exists() && it.isDirectory }).isTrue()
    }

    @Test
    fun `isInsideMultiboxRoot distinguishes Multibox storage from unrelated phone paths`() {
        assertThat(MultiboxDirectories.isInsideMultiboxRoot(null)).isFalse()
        assertThat(MultiboxDirectories.isInsideMultiboxRoot("  ")).isFalse()
        assertThat(MultiboxDirectories.isInsideMultiboxRoot("/storage/emulated/0/Music/song.flac")).isFalse()
        assertThat(MultiboxDirectories.isInsideMultiboxRoot("/storage/emulated/0/Download/Other/song.flac")).isFalse()

        assertThat(MultiboxDirectories.isInsideMultiboxRoot("/storage/emulated/0/Download/Multibox")).isTrue()
        assertThat(MultiboxDirectories.isInsideMultiboxRoot("/storage/emulated/0/Download/Multibox/Music/song.m4a")).isTrue()
        assertThat(MultiboxDirectories.isInsideMultiboxRoot("""C:\Download\Multibox\Movies\clip.mkv""")).isTrue()
    }
}
