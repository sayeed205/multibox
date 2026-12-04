package com.hitarashi.multibox.di

import com.hitarashi.multibox.BuildConfig
import com.hitarashi.multibox.core.clients.AniListClientIdProvider
import com.hitarashi.multibox.core.clients.AppleMusicCatalogClient
import com.hitarashi.multibox.core.clients.AppleMusicDeveloperTokenStore
import com.hitarashi.multibox.core.clients.AppleMusicStorefrontProvider
import com.hitarashi.multibox.core.clients.BangumiOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.ComicVineApiKeyProvider
import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.MalClientIdProvider
import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MetronCredentials
import com.hitarashi.multibox.core.clients.MetronCredentialsProvider
import com.hitarashi.multibox.core.clients.MusicBrainzClient
import com.hitarashi.multibox.core.clients.MusicBrainzUserAgentProvider
import com.hitarashi.multibox.core.clients.ProviderOAuthCredentials
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ShikimoriOAuthCredentialsProvider
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.TrackerTokenStore
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaCreditsClient
import com.hitarashi.multibox.core.clients.metadata.CompositeMediaMetadataClient
import com.hitarashi.multibox.core.clients.music.AppleMusicClientAdapter
import com.hitarashi.multibox.core.clients.music.ListenBrainzClientAdapter
import com.hitarashi.multibox.core.clients.music.MusicBrainzClientAdapter
import com.hitarashi.multibox.core.clients.reading.CompositeReadingMetadataClient
import com.hitarashi.multibox.core.clients.tracker.AniListTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.BangumiTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.KitsuTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MalTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaDexTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MangaUpdatesTrackerClientAdapter
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.ShikimoriTrackerClientAdapter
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
    abstract fun bindReadingMetadataClient(impl: CompositeReadingMetadataClient): ReadingMetadataClient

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

    @Binds
    @IntoSet
    abstract fun bindMalScrobbleClient(impl: MalTrackerClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindKitsuScrobbleClient(impl: KitsuTrackerClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindMangaUpdatesScrobbleClient(impl: MangaUpdatesTrackerClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindShikimoriScrobbleClient(impl: ShikimoriTrackerClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindBangumiScrobbleClient(impl: BangumiTrackerClientAdapter): MediaScrobbleClient

    @Binds
    @IntoSet
    abstract fun bindMangaDexScrobbleClient(impl: MangaDexTrackerClientAdapter): MediaScrobbleClient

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

        @Provides
        @Singleton
        fun provideAniListClientIdProvider(): AniListClientIdProvider =
            AniListClientIdProvider { BuildConfig.ANILIST_CLIENT_ID }

        @Provides
        @Singleton
        fun provideMalClientIdProvider(): MalClientIdProvider =
            MalClientIdProvider { BuildConfig.MAL_CLIENT_ID }

        @Provides
        @Singleton
        fun provideShikimoriOAuthCredentialsProvider(): ShikimoriOAuthCredentialsProvider =
            ShikimoriOAuthCredentialsProvider {
                ProviderOAuthCredentials(
                    clientId = BuildConfig.SHIKIMORI_CLIENT_ID,
                    clientSecret = BuildConfig.SHIKIMORI_CLIENT_SECRET
                )
            }

        @Provides
        @Singleton
        fun provideBangumiOAuthCredentialsProvider(): BangumiOAuthCredentialsProvider =
            BangumiOAuthCredentialsProvider {
                ProviderOAuthCredentials(
                    clientId = BuildConfig.BANGUMI_CLIENT_ID,
                    clientSecret = BuildConfig.BANGUMI_CLIENT_SECRET
                )
            }

        @Provides
        @Singleton
        fun provideComicVineApiKeyProvider(): ComicVineApiKeyProvider =
            ComicVineApiKeyProvider { BuildConfig.COMICVINE_API_KEY }

        @Provides
        @Singleton
        fun provideMetronCredentialsProvider(): MetronCredentialsProvider =
            MetronCredentialsProvider {
                MetronCredentials(
                    username = BuildConfig.METRON_USERNAME,
                    password = BuildConfig.METRON_PASSWORD
                )
            }
    }
}
