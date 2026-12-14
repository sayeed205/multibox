package com.hitarashi.multibox.shared.presentation.viewmodel

import com.hitarashi.multibox.data.playlist.nlp.MixMoment
import com.hitarashi.multibox.data.playlist.nlp.MixSuggestion

interface SystemVolumeGateway {
    fun getVolumePercent(): Float
    fun setVolumePercent(percent: Float)
}

interface SmartMixTextProvider {
    fun suggestionRequestText(suggestion: MixSuggestion): String
    fun noMatchesMessage(): String
    fun mixSavedMessage(name: String): String
    fun mixSaveFailedMessage(): String
    fun defaultMixTitle(): String
}

object DefaultSmartMixTextProvider : SmartMixTextProvider {
    private val decadeLabels = listOf("50s", "60s", "70s", "80s", "90s", "2000s", "2010s", "2020s")

    override fun suggestionRequestText(suggestion: MixSuggestion): String = when (suggestion) {
        is MixSuggestion.Recent -> suggestion.text
        is MixSuggestion.Artist -> suggestion.name
        is MixSuggestion.Genre -> suggestion.name
        is MixSuggestion.DecadeGenre -> decadeLabels.getOrNull((suggestion.decade - 1950) / 10)
            ?.let { "$it ${suggestion.genre}" } ?: suggestion.genre
        is MixSuggestion.Moment -> when (suggestion.moment) {
            MixMoment.MORNING -> "Morning mix"
            MixMoment.STUDY -> "Study focus"
            MixMoment.WORKOUT -> "Workout energy"
            MixMoment.FEEL_GOOD -> "Feel-good"
            MixMoment.CHILL_EVENING -> "Chill evening"
            MixMoment.LATE_NIGHT -> "Late night"
            MixMoment.PARTY -> "Party"
        }
    }

    override fun noMatchesMessage(): String = "No matching tracks found for that mix"
    override fun mixSavedMessage(name: String): String = "Saved \"$name\""
    override fun mixSaveFailedMessage(): String = "Could not save mix"
    override fun defaultMixTitle(): String = "Smart Mix"
}
