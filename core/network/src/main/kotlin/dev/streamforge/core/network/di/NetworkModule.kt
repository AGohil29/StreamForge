package dev.streamforge.core.network.di

import android.content.Context
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.common.Clock
import dev.streamforge.core.common.SystemClock
import dev.streamforge.core.domain.repository.NetworkMonitor
import dev.streamforge.core.domain.repository.SessionEvents
import dev.streamforge.core.network.AuthApi
import dev.streamforge.core.network.ConnectivityNetworkMonitor
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.auth.AuthInterceptor
import dev.streamforge.core.network.auth.SessionEventBus
import dev.streamforge.core.network.auth.TokenAuthenticator
import java.util.Optional
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.CertificatePinner
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Mock flavour binds the in-process backend here; remote flavour leaves it absent. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class BackendInterceptor

/** Debug builds bind a redacting HTTP logger here. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class DebugInterceptor

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApiClient

/** For media segments/manifests and DRM licenses: no auth header, no backend interception. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class MediaClient

/** For artwork (Coil): may be served by the mock CDN in the mock flavour. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ImageClient

const val API_BASE_URL = "apiBaseUrl"

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    @BindsOptionalOf @BackendInterceptor abstract fun backendInterceptor(): Interceptor
    @BindsOptionalOf @DebugInterceptor abstract fun debugInterceptor(): Interceptor
    @BindsOptionalOf abstract fun certificatePinner(): CertificatePinner
    @Binds abstract fun sessionEvents(impl: SessionEventBus): SessionEvents

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

        @Provides @Singleton fun json(): Json = json

        @Provides @Singleton fun clock(): Clock = SystemClock()

        @Provides @Singleton
        fun networkMonitor(@ApplicationContext context: Context): NetworkMonitor = ConnectivityNetworkMonitor(context)

        @Provides @Singleton
        fun baseClient(@DebugInterceptor debug: Optional<Interceptor>): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .apply { debug.ifPresent { addInterceptor(it) } }
            .build()

        @Provides @Singleton @ApiClient
        fun apiClient(
            base: OkHttpClient,
            auth: AuthInterceptor,
            authenticator: TokenAuthenticator,
            pinner: Optional<CertificatePinner>,
            @BackendInterceptor backend: Optional<Interceptor>,
        ): OkHttpClient = base.newBuilder()
            .addInterceptor(auth)
            .authenticator(authenticator)
            .apply { pinner.ifPresent { certificatePinner(it) } }
            .apply { backend.ifPresent { addInterceptor(it) } } // last: sees the authed request
            .build()

        @Provides @Singleton @MediaClient
        fun mediaClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        @Provides @Singleton @ImageClient
        fun imageClient(base: OkHttpClient, @BackendInterceptor backend: Optional<Interceptor>): OkHttpClient =
            base.newBuilder().apply { backend.ifPresent { addInterceptor(it) } }.build()

        @Provides @Singleton
        fun retrofit(@ApiClient client: OkHttpClient, @Named(API_BASE_URL) baseUrl: String, json: Json): Retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

        @Provides @Singleton fun api(retrofit: Retrofit): StreamForgeApi = retrofit.create(StreamForgeApi::class.java)

        @Provides @Singleton
        fun authApi(
            base: OkHttpClient,
            @Named(API_BASE_URL) baseUrl: String,
            json: Json,
            pinner: Optional<CertificatePinner>,
            @BackendInterceptor backend: Optional<Interceptor>,
        ): AuthApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(
                base.newBuilder()
                    .apply { pinner.ifPresent { certificatePinner(it) } }
                    .apply { backend.ifPresent { addInterceptor(it) } }
                    .build(),
            )
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthApi::class.java)
    }
}
