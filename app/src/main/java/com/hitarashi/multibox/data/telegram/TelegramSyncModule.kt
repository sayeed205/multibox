package com.hitarashi.multibox.data.telegram

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class TelegramSyncModule {

    @Binds
    @IntoSet
    abstract fun bindMusicCatalogSyncAdapter(impl: MusicCatalogSyncAdapter): CatalogSyncAdapter

    @Binds
    @IntoSet
    abstract fun bindVideoCatalogSyncAdapter(impl: VideoCatalogSyncAdapter): CatalogSyncAdapter

    @Binds
    @IntoSet
    abstract fun bindReadingsCatalogSyncAdapter(impl: ReadingsCatalogSyncAdapter): CatalogSyncAdapter
}
