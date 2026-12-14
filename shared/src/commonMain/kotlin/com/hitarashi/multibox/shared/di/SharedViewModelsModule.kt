package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.AccountOverviewViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AccountsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AlbumDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ArtistSettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AudioBookmarksViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.AudioOutputViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.DailyMixStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultM3uSyncGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.DeviceCapabilitiesViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.DuplicateSongsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.EqualizerViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.GenreDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.HomeDiscoveryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.FolderNavigationStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryTabsStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ListeningStatsTracker
import com.hitarashi.multibox.shared.presentation.viewmodel.LyricsStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.MainViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.MultiSelectionStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PersonDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistDismissUndoStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistSelectionStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.QueueStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingReaderViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingsHubViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.RecapEntryViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.RecapViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SearchStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.screens.music.AppleChartsViewModel
import com.hitarashi.multibox.shared.ui.screens.music.AppleCuratorDetailViewModel
import com.hitarashi.multibox.shared.ui.screens.music.ApplePlaylistDetailViewModel
import com.hitarashi.multibox.shared.ui.screens.music.AppleStationDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.StatsViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TelegramBackfillViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TelegramCatalogViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.TransitionViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.UpdatesViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoHubViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.VideoPlayerViewModel
import kotlinx.coroutines.flow.flowOf
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val sharedViewModelsModule: Module = module {
    single { ArtworkColorSchemeProvider { null } }

    viewModel {
        AccountOverviewViewModel(
            telegramAuthGateway = get(),
            botBindingStore = get(),
            traktAuthCoordinator = get(),
            externalTrackerCoordinator = get(),
            userPreferencesRepository = get()
        )
    }

    viewModel {
        AccountsViewModel(
            listenBrainzRepository = get(),
            listenBrainzPreferences = get(),
            trackerPreferencesRepository = get(),
            userPreferencesRepository = get(),
            telegramAuthGateway = get(),
            appleCatalogRepository = get(),
            telegramBotCoordinator = get(),
            traktAuthCoordinator = get(),
            externalTrackerCoordinator = get(),
            scrobbleCoordinator = get()
        )
    }

    viewModel {
        TelegramBackfillViewModel(
            backfillCoordinator = get()
        )
    }

    viewModel {
        TelegramCatalogViewModel(
            telegramAuthGateway = get(),
            catalogRepository = get(),
            botBindingStore = get(),
            codecSupport = get(),
            downloadManager = get(),
            userPreferencesRepository = get()
        )
    }

    viewModel {
        VideoHubViewModel(
            videoCatalogRepository = get(),
            botBindingStore = get(),
            telegramAuthGateway = get(),
            traktAuthCoordinator = get(),
            externalTrackerCoordinator = get(),
            userPreferencesRepository = get(),
            backfillCoordinator = get()
        )
    }

    viewModel { params ->
        val titleKey: String = params.get()
        val fixedSeasonNumber: Int? = params.getOrNull()
        val fixedEpisodeKey: String? = params.getOrNull()
        val initialHighlightEpisodeKey: String? = params.getOrNull()
        VideoDetailViewModel(
            titleKey = titleKey,
            fixedSeasonNumber = fixedSeasonNumber,
            fixedEpisodeKey = fixedEpisodeKey,
            initialHighlightEpisodeKey = initialHighlightEpisodeKey,
            videoCatalogRepository = get(),
            personCreditsRepository = get(),
            videoDownloadManager = get(),
            colorSchemeProvider = get()
        )
    }

    viewModel { params ->
        val personKey: String = params.get()
        val fallbackName: String = params.getOrNull() ?: "Person"
        val fallbackHeadshotUrl: String? = params.getOrNull()
        PersonDetailViewModel(
            personKey = personKey,
            fallbackName = fallbackName,
            fallbackHeadshotUrl = fallbackHeadshotUrl,
            personCreditsRepository = get(),
            colorSchemeProvider = get()
        )
    }

    viewModel {
        ReadingsHubViewModel(
            readingsRepository = get(),
            readingMetadataClient = get(),
            botBindingStore = get(),
            telegramBotCoordinator = get(),
            userPreferencesRepository = get(),
            backfillCoordinator = get()
        )
    }

    viewModel { params ->
        val seriesKey: String = params.get()
        ReadingDetailViewModel(
            seriesKey = seriesKey,
            readingsRepository = get()
        )
    }

    viewModel { params ->
        val seriesKey: String = params.get()
        val chapterKey: String = params.get()
        ReadingReaderViewModel(
            seriesKey = seriesKey,
            initialChapterKey = chapterKey,
            readingsRepository = get(),
            telegramGateway = get()
        )
    }

    viewModel {
        HomeDiscoveryViewModel(
            appleCatalogRepository = get(),
            musicRepository = get(),
            userPreferencesRepository = get(),
            librarySyncGateway = get()
        )
    }

    viewModel {
        AudioBookmarksViewModel(
            bookmarkRepository = get(),
            musicRepository = get()
        )
    }

    viewModel { params ->
        val playlistId: String? = params.getOrNull()
        TransitionViewModel(
            transitionRepository = get(),
            playlistId = playlistId
        )
    }

    single { LibraryTabsStateHolder() }
    single { FolderNavigationStateHolder() }

    viewModel {
        UpdatesViewModel(
            updateManager = get()
        )
    }

    viewModel {
        DuplicateSongsViewModel(
            musicRepository = get()
        )
    }

    viewModel {
        ArtistSettingsViewModel(
            userPreferencesRepository = get(),
            syncManager = get()
        )
    }

    viewModel {
        MainViewModel(
            syncManager = get(),
            musicRepository = get(),
            userPreferencesRepository = get(),
            telegramAuthGateway = get()
        )
    }

    viewModel { params ->
        val rawGenreId: String? = params.getOrNull()
        GenreDetailViewModel(
            musicRepository = get(),
            rawGenreId = rawGenreId,
            dispatchers = get()
        )
    }

    viewModel {
        StatsViewModel(
            playbackStatsRepository = get(),
            musicRepository = get(),
            artistImageRepository = get(),
            dispatchers = get()
        )
    }

    viewModel {
        RecapEntryViewModel(
            playbackStatsRepository = get(),
            userPreferencesRepository = get(),
            dispatchers = get()
        )
    }

    viewModel { params ->
        val year: Int = params.getOrNull() ?: RecapViewModel.currentYear()
        RecapViewModel(
            year = year,
            playbackStatsRepository = get(),
            musicRepository = get(),
            artistImageRepository = get(),
            dispatchers = get()
        )
    }

    single {
        SearchStateHolder(
            musicRepository = get(),
            userPreferencesRepository = get(),
            appleCatalogRepository = get()
        )
    }

    single {
        DailyMixStateHolder(
            dailyMixManager = get(),
            userPreferencesRepository = get(),
            musicRepository = get()
        )
    }

    single {
        SmartMixStateHolder(
            generator = get(),
            musicRepository = get(),
            dailyMixManager = get(),
            playlistPreferencesRepository = get(),
            dailyMixStateHolder = get(),
            mixPreferences = get(),
            scope = get(),
            textProvider = get()
        )
    }

    viewModel {
        SmartMixViewModel(
            holder = get()
        )
    }

    viewModel { params ->
        val albumId: String? = params.getOrNull()
        val highlightTrackId: String? = params.getOrNull()
        AlbumDetailViewModel(
            musicRepository = get(),
            appleCatalogRepository = get(),
            telegramDownloadManager = get(),
            albumId = albumId,
            rawHighlightTrackId = highlightTrackId
        )
    }

    viewModel { params ->
        val artistId: String? = params.getOrNull()
        ArtistDetailViewModel(
            musicRepository = get(),
            artistImageRepository = get(),
            userPreferencesRepository = get(),
            appleCatalogRepository = get(),
            telegramDownloadManager = get(),
            colorSchemeProvider = get(),
            artistIdFlow = flowOf(artistId)
        )
    }

    viewModel {
        EqualizerViewModel(
            equalizerManager = get(),
            equalizerPreferencesRepository = get(),
            autoEqRepository = get(),
            appScope = get(),
            systemVolumeGateway = get()
        )
    }

    single { QueueStateHolder() }

    single { PlaylistSelectionStateHolder() }

    single { MultiSelectionStateHolder() }

    single {
        LibraryStateHolder(
            musicRepository = get(),
            userPreferencesRepository = get()
        )
    }

    viewModel {
        LibraryViewModel(
            libraryStateHolder = get()
        )
    }

    single {
        LyricsStateHolder(
            musicRepository = get(),
            userPreferencesRepository = get()
        )
    }

    single {
        ListeningStatsTracker(
            dailyMixManager = get(),
            playbackStatsRepository = get(),
            scrobbleManager = get()
        )
    }

    single { PlaylistDismissUndoStateHolder() }

    viewModel {
        AudioOutputViewModel(
            audioOutputGateway = get()
        )
    }

    viewModel {
        SetupViewModel(
            userPreferencesRepository = get(),
            themePreferencesRepository = get(),
            librarySyncGateway = get(),
            backupGateway = get(),
            telegramAuthGateway = get(),
            telegramBotCoordinator = get(),
            permissionsGateway = get(),
            textProvider = get()
        )
    }

    viewModel {
        SettingsViewModel(
            userPreferencesRepository = get(),
            themePreferencesRepository = get(),
            librarySyncGateway = get(),
            lyricsRepository = get(),
            musicRepository = get(),
            backupGateway = get(),
            telegramAutoDownloadCoordinator = get(),
            platformGateway = get(),
            textProvider = get(),
            appScope = get()
        )
    }

    viewModel {
        DeviceCapabilitiesViewModel(
            musicDao = get(),
            userPreferencesRepository = get()
        )
    }

    viewModel {
        val gateway = getOrNull<M3uSyncGateway>() ?: DefaultM3uSyncGateway(
            preferences = get(),
            scope = get()
        )
        M3uSyncViewModel(gateway = gateway)
    }

    viewModel {
        PlaylistViewModel(
            playlistPreferencesRepository = get(),
            musicRepository = get(),
            appleCatalogRepository = get(),
            dailyMixManager = get(),
            platformGateway = get()
        )
    }

    viewModel { (titleKey: String, episodeKey: String) ->
        VideoPlayerViewModel(
            titleKeyRaw = titleKey,
            episodeKeyRaw = episodeKey,
            videoCatalogRepository = get(),
            videoPlayerEngine = get()
        )
    }

    viewModel {
        MashupViewModel(
            musicRepository = get(),
            deckControllerFactory = get()
        )
    }

    viewModel {
        SharedPlayerViewModel(
            audioPlayerEngine = get(),
            musicRepository = get(),
            userPreferencesRepository = get(),
            themePreferencesRepository = get(),
            audioOutputGateway = get(),
            syncGateway = get(),
            listeningStatsTracker = get(),
            dailyMixStateHolder = get(),
            lyricsStateHolder = get(),
            queueStateHolder = get(),
            playlistDismissUndoStateHolder = get(),
            searchStateHolder = get(),
            libraryStateHolder = get(),
            libraryTabsStateHolder = get(),
            folderNavigationStateHolder = get(),
            multiSelectionStateHolder = get(),
            playlistSelectionStateHolder = get(),
            equalizerManager = get(),
            telegramDownloadManager = get(),
            appleCatalogRepository = get(),
            colorSchemeProvider = get()
        )
    }

    viewModel { (playlistId: String, storefront: String?) ->
        ApplePlaylistDetailViewModel(
            appleCatalogRepository = get(),
            musicRepository = get(),
            telegramDownloadManager = get(),
            playlistIdRaw = playlistId,
            storefrontRaw = storefront
        )
    }

    viewModel { (curatorId: String, storefront: String?) ->
        AppleCuratorDetailViewModel(
            appleCatalogRepository = get(),
            curatorIdRaw = curatorId,
            storefrontRaw = storefront
        )
    }

    viewModel { (genreId: String?, classical: Boolean, storefront: String?) ->
        AppleChartsViewModel(
            appleCatalogRepository = get(),
            genreIdRaw = genreId,
            classical = classical,
            storefrontRaw = storefront
        )
    }

    viewModel { (stationId: String, storefront: String?) ->
        AppleStationDetailViewModel(
            appleCatalogRepository = get(),
            stationIdRaw = stationId,
            storefrontRaw = storefront
        )
    }
}
