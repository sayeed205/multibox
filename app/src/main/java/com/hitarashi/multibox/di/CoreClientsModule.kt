package com.hitarashi.multibox.di

import com.hitarashi.multibox.BuildConfig
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaCreditsClient
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaMetadataClient
import com.hitarashi.multibox.core.clients.music.AppleMusicClientAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.clients.music.MusicBrainzClientAdapter
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.data.applemusic.AndroidAppleMusicStorefrontProvider
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.video.DataStoreTrackerTokenStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreClientsModule {

    @Binds
    @Singleton
    abstract fun bindMediaMetadataClient(impl: CompositeMediaMetadataClient): MediaMetadataClient

    @Binds
    @Singleton
    abstract fun bindMediaCreditsClient(impl: CompositeMediaCreditsClient): MediaCreditsClient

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
    abstract fun bindSimklScrobbleClient(impl: SimklClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindMdblistScrobbleClient(impl: MdblistClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindAniListScrobbleClient(impl: AniListTrackerClientAdapter): MediaScrobbleClient

    companion object {
        @Provides
        @Singleton
        fun provideMusicBrainzUserAgentProvider(): MusicBrainzUserAgentProvider =
            MusicBrainzUserAgentProvider {
                "Multibox/${BuildConfig.VERSION_NAME} (https://github.com/sayeed205/multibox)"
            }

        @Provides
        @Singleton
        fun provideTraktClientIdProvider(): TraktClientIdProvider =
            TraktClientIdProvider { BuildConfig.TRAKT_CLIENT_ID }

        @Provides
        @Singleton
        fun provideSimklClientIdProvider(): SimklClientIdProvider =
            SimklClientIdProvider { BuildConfig.SIMKL_CLIENT_ID }

        @Provides
        @Singleton
        fun provideMdblistClientIdProvider(): MdblistClientIdProvider =
            MdblistClientIdProvider { BuildConfig.MDBLIST_CLIENT_ID }
    }
}
