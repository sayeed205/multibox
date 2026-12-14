package com.hitarashi.multibox.data.telegram

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class TelegramBackfillModelsTest {

    @Test
    fun bannerVisibilityRespectsExperienceScope() {
        val musicProgress = TelegramBackfillProgress(
            phase = TelegramBackfillPhase.SCANNING,
            completedChannels = 1,
            totalChannels = 3,
            currentChannelTitle = "Multibox - Music",
            currentChannelPurpose = "Music"
        )

        assertThat(musicProgress.isBannerVisibleFor(TelegramBackfillScope.ALL)).isTrue()
        assertThat(musicProgress.isBannerVisibleFor(TelegramBackfillScope.MUSIC)).isTrue()
        assertThat(musicProgress.isBannerVisibleFor(TelegramBackfillScope.VIDEO)).isFalse()
        assertThat(musicProgress.isBannerVisibleFor(TelegramBackfillScope.READINGS)).isFalse()

        val pausedMultiProgress = TelegramBackfillProgress(
            phase = TelegramBackfillPhase.PAUSED,
            currentChannelPurpose = null,
            channelDetails = listOf(
                TelegramChannelBackfillItem(1L, "Music", "Music", 100, completed = false),
                TelegramChannelBackfillItem(2L, "Anime", "Anime Video", 50, completed = true)
            )
        )

        assertThat(pausedMultiProgress.isBannerVisibleFor(TelegramBackfillScope.MUSIC)).isTrue()
        assertThat(pausedMultiProgress.isBannerVisibleFor(TelegramBackfillScope.VIDEO)).isFalse()
        assertThat(pausedMultiProgress.isBannerVisibleFor(TelegramBackfillScope.READINGS)).isFalse()
    }
}
