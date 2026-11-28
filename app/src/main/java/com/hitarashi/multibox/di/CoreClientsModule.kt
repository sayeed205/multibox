package com.hitarashi.multibox.di

import com.hitarashi.multibox.BuildConfig
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.TmdbApiKeyProvider
import com.hitarashi.multibox.core.clients.TmdbImageUrlProvider
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaMetadataClient
import com.hitarashi.multibox.core.clients.music.AppleMusicClientAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.clients.music.MusicBrainzClientAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.data.applemusic.AndroidAppleMusicStorefrontProvider
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.video.DataStoreTrackerTokenStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.first
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreClientsModule {

    @Binds
    @Singleton
    abstract fun bindMediaMetadataClient(impl: CompositeMediaMetadataClient): MediaMetadataClient

    @Binds
    @Singleton
    abstract fun bindTrackerTokenStore(impl: DataStoreTrackerTokenStore): TrackerTokenStore

    @Binds
    @Singleton
    abstract fun bindAppleMusicCatalogClient(impl: AppleMusicClientAdapter): AppleMusicCatalogClient

    @Binds
    @Singleton
    abstract fun bindAppleMusicDeveloperTokenStore(
        impl: AppleMusicTokenStore
    ): AppleMusicDeveloperTokenStore

    @Binds
    @Singleton
    abstract fun bindAppleMusicStorefrontProvider(
        impl: AndroidAppleMusicStorefrontProvider
    ): AppleMusicStorefrontProvider

    @Binds
    @Singleton
    abstract fun bindMusicBrainzClient(impl: MusicBrainzClientAdapter): MusicBrainzClient

    @Binds
    @Singleton
    abstract fun bindListenBrainzClient(impl: ListenBrainzClientAdapter): ListenBrainzClient

    @Binds
    @IntoSet
    abstract fun bindTraktScrobbleClient(impl: TraktClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindAniListScrobbleClient(impl: AniListTrackerClientAdapter): MediaScrobbleClient

    companion object {
        @Provides
        @Singleton
        fun provideTmdbApiKeyProvider(
            userPreferencesRepository: UserPreferencesRepository
        ): TmdbApiKeyProvider = TmdbApiKeyProvider {
            userPreferencesRepository.tmdbApiKeyFlow.first()
        }

        @Provides
        @Singleton
        fun provideTmdbImageUrlProvider(): TmdbImageUrlProvider = TmdbImageUrlProvider()

        @Provides
        @Singleton
        fun provideMusicBrainzUserAgentProvider(): MusicBrainzUserAgentProvider =
            MusicBrainzUserAgentProvider {
                "Multibox/${BuildConfig.VERSION_NAME} (https://github.com/sayeed205/multibox)"
            }
    }
}
