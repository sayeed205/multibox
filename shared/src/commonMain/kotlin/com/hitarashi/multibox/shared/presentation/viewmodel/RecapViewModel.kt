package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.repository.ArtistImageGateway
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.stats.ListeningRecap
import com.hitarashi.multibox.data.stats.PlaybackStatsRepository
import com.hitarashi.multibox.di.DispatcherProvider
import com.hitarashi.multibox.presentation.recap.RecapSchedule
import com.hitarashi.multibox.presentation.recap.RecapSlide
import com.hitarashi.multibox.presentation.recap.RecapUiModel
import com.hitarashi.multibox.presentation.recap.RecapUiState
import com.hitarashi.multibox.presentation.recap.buildRecapSlides
import com.hitarashi.multibox.presentation.stats.resolveStatsArtistImages
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/**
 * Builds the recap story for the given [year]. The story is a snapshot: plays recorded while it
 * is open do not reshuffle the slides under the reader.
 */
@OptIn(ExperimentalTime::class)
open class RecapViewModel(
    val year: Int,
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val artistImageRepository: ArtistImageGateway,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow<RecapUiState>(RecapUiState.Loading)
    val uiState: StateFlow<RecapUiState> = _uiState.asStateFlow()

    /** The year's most played songs still in the library, most played first. */
    @Volatile
    var topSongsQueue: List<Song> = emptyList()
        private set

    init {
        viewModelScope.launch {
            try {
                load()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Exception) {
                Logger.e(throwable) { "Failed to build the $year recap" }
                _uiState.value = RecapUiState.NotEnoughData(year)
            }
        }
    }

    /**
     * Shows the story as soon as the listening data is in, with each artist's most played cover
     * standing in for their picture, then swaps the pictures in: those can wait on the network.
     */
    private suspend fun load() {
        val songs = withContext(dispatchers.io) { musicRepository.getAllSongsOnce() }
        val recap = playbackStatsRepository.loadRecap(year, songs)
        if (recap == null || recap.summary.totalDurationMs < RecapSchedule.MIN_RECAP_LISTENING_MS) {
            _uiState.value = RecapUiState.NotEnoughData(year)
            return
        }

        val songsById = songs.associateBy { it.id }
        topSongsQueue = recap.summary.songs.mapNotNull { songsById[it.songId] }

        // The recap ends today while the year is still running.
        val lastDay = LocalDate(year, 1, 1).plus((recap.daysInRange - 1).coerceAtLeast(0), DateTimeUnit.DAY)
        val isSoFar = RecapSchedule.isSoFar(year, lastDay)
        val covers = recap.summary.topArtists
            .mapNotNull { artist -> recap.mostPlayedCoverOf(artist.artist, songsById)?.let { artist.artist to it } }
            .toMap()
        val model = buildModel(recap, isSoFar, covers)
        _uiState.value = RecapUiState.Ready(model)

        val shownArtists = model.slides
            .filterIsInstance<RecapSlide.TopArtists>()
            .singleOrNull()
            ?.artists
            ?.map { it.name }
            .orEmpty()
        if (shownArtists.isEmpty()) return
        val pictures = try {
            withContext(dispatchers.io) {
                resolveStatsArtistImages(shownArtists, musicRepository, artistImageRepository)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Exception) {
            // The story is already up with cover stand-ins; keep it rather than failing it.
            Logger.w(throwable) { "Failed to load artist pictures for the $year recap" }
            return
        }
        if (pictures.isNotEmpty()) {
            _uiState.value = RecapUiState.Ready(buildModel(recap, isSoFar, covers + pictures))
        }
    }

    private suspend fun buildModel(
        recap: ListeningRecap,
        isSoFar: Boolean,
        artistImages: Map<String, String>
    ): RecapUiModel {
        val slides = withContext(dispatchers.default) {
            buildRecapSlides(
                recap = recap,
                isSoFar = isSoFar,
                artistImages = artistImages,
                canPlayTopSongs = topSongsQueue.isNotEmpty()
            )
        }
        return RecapUiModel(year = year, isSoFar = isSoFar, slides = slides.toImmutableList())
    }

    companion object {
        /** Navigation argument holding the recap's calendar year. */
        const val YEAR_ARG = "year"

        fun currentYear(): Int =
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
    }
}

/**
 * Cover of the most played track by [artistName], for artists without a picture of their own.
 * Matches the way stats split multi-artist songs into their separate artists.
 */
private fun ListeningRecap.mostPlayedCoverOf(artistName: String, songsById: Map<String, Song>): String? {
    val key = artistName.trim().lowercase()
    return summary.songs.firstNotNullOfOrNull { played ->
        val cover = played.albumArtUri?.takeIf { it.isNotBlank() } ?: return@firstNotNullOfOrNull null
        val song = songsById[played.songId] ?: return@firstNotNullOfOrNull null
        val songArtists = song.artists.map { it.name }.ifEmpty { listOf(song.displayArtist) }
        cover.takeIf { songArtists.any { it.trim().lowercase() == key } }
    }
}
