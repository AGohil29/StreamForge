package dev.streamforge.core.data.di

import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.analytics.QoeRepository
import dev.streamforge.core.common.ApplicationScope
import dev.streamforge.core.common.Dispatcher
import dev.streamforge.core.common.SfDispatcher
import dev.streamforge.core.data.repository.AuthRepositoryImpl
import dev.streamforge.core.data.repository.CatalogRepositoryImpl
import dev.streamforge.core.data.repository.PlaybackProgressRepositoryImpl
import dev.streamforge.core.data.repository.PlaybackRepositoryImpl
import dev.streamforge.core.data.repository.ProfileRepositoryImpl
import dev.streamforge.core.data.repository.QoeRepositoryImpl
import dev.streamforge.core.data.repository.SettingsRepositoryImpl
import dev.streamforge.core.data.repository.WatchlistRepositoryImpl
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.DemoCredentials
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.PlaybackRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun auth(impl: AuthRepositoryImpl): AuthRepository

    @Binds abstract fun profiles(impl: ProfileRepositoryImpl): ProfileRepository

    @Binds abstract fun catalog(impl: CatalogRepositoryImpl): CatalogRepository

    @Binds abstract fun watchlist(impl: WatchlistRepositoryImpl): WatchlistRepository

    @Binds abstract fun progress(impl: PlaybackProgressRepositoryImpl): PlaybackProgressRepository

    @Binds abstract fun playback(impl: PlaybackRepositoryImpl): PlaybackRepository

    @Binds abstract fun settings(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds abstract fun qoe(impl: QoeRepositoryImpl): QoeRepository

    @Binds abstract fun searchHistory(impl: dev.streamforge.core.data.repository.SearchHistoryRepositoryImpl): dev.streamforge.core.domain.repository.SearchHistoryRepository

    @BindsOptionalOf abstract fun demoCredentials(): DemoCredentials

    @BindsOptionalOf abstract fun devControls(): DevControls

    companion object {
        @Provides
        @Dispatcher(SfDispatcher.IO)
        fun io(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Dispatcher(SfDispatcher.DEFAULT)
        fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

        @Provides @Singleton @ApplicationScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
