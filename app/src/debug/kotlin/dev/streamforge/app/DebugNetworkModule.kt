package dev.streamforge.app

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.network.di.DebugInterceptor
import dev.streamforge.core.security.LogRedaction
import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor
import timber.log.Timber

@Module
@InstallIn(SingletonComponent::class)
object DebugNetworkModule {
    @Provides @DebugInterceptor
    fun logging(): Interceptor = HttpLoggingInterceptor { Timber.tag("HTTP").d(LogRedaction.redact(it)) }.apply {
        level = HttpLoggingInterceptor.Level.BASIC
        redactHeader("Authorization")
    }
}
