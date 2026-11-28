package com.hitarashi.multibox.data.preferences

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.presentation.components.calculateSupplementaryLyricsSp
import org.junit.jupiter.api.Test

class SupplementaryLyricsScaleTest {

    @Test
    fun `fromStorage falls back to standard and matches stored values`() {
        assertThat(SupplementaryLyricsScale.fromStorage(null)).isEqualTo(SupplementaryLyricsScale.STANDARD)
        assertThat(SupplementaryLyricsScale.fromStorage("unknown")).isEqualTo(SupplementaryLyricsScale.STANDARD)
        assertThat(SupplementaryLyricsScale.fromStorage("compact")).isEqualTo(SupplementaryLyricsScale.COMPACT)
        assertThat(SupplementaryLyricsScale.fromStorage("standard")).isEqualTo(SupplementaryLyricsScale.STANDARD)
        assertThat(SupplementaryLyricsScale.fromStorage("large")).isEqualTo(SupplementaryLyricsScale.LARGE)
    }

    @Test
    fun `calculateSupplementaryLyricsSp applies compact standard and large multipliers`() {
        val baseSp = 26f
        assertThat(calculateSupplementaryLyricsSp(baseSp, SupplementaryLyricsScale.COMPACT))
            .isWithin(0.01f).of(11.05f)
        assertThat(calculateSupplementaryLyricsSp(baseSp, SupplementaryLyricsScale.STANDARD))
            .isWithin(0.01f).of(13.0f)
        assertThat(calculateSupplementaryLyricsSp(baseSp, SupplementaryLyricsScale.LARGE))
            .isWithin(0.01f).of(14.95f)
    }
}
