package dev.streamforge.app

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.network.di.API_BASE_URL
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Named(API_BASE_URL)
    fun apiBaseUrl(): String = BuildConfig.API_BASE_URL
}
