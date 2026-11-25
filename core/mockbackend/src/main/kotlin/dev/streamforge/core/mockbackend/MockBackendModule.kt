package dev.streamforge.core.mockbackend

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.common.Clock
import dev.streamforge.core.domain.repository.BackendFaultConfig
import dev.streamforge.core.domain.repository.DemoCredentials
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.domain.repository.MediaFaultConfig
import dev.streamforge.core.network.auth.TokenRefresher
import dev.streamforge.core.network.di.BackendInterceptor
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import okhttp3.Interceptor


@Singleton
class MockDevControls @Inject constructor(
    private val refresher: Provider<TokenRefresher>,
) : DevControls {
    internal val forcedUnauthorized = AtomicInteger(0)
    internal var backend: MockBackend? = null

    private val _backend = MutableStateFlow(BackendFaultConfig())
    private val _media = MutableStateFlow(MediaFaultConfig())
    override val isAvailable: Boolean = true
    override val backendFaults: StateFlow<BackendFaultConfig> = _backend
    override val mediaFaults: StateFlow<MediaFaultConfig> = _media
    override val tokenRefreshCount: StateFlow<Int> get() = refresher.get().refreshCount

    override fun updateBackend(transform: (BackendFaultConfig) -> BackendFaultConfig) {
        _backend.update(transform)
        forcedUnauthorized.set(_backend.value.forceUnauthorizedNext)
    }

    override fun updateMedia(transform: (MediaFaultConfig) -> MediaFaultConfig) = _media.update(transform)

    override fun expireAccessTokenNow() {
        backend?.invalidateAccessTokens()
        refresher.get().forceExpireLocally()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object MockBackendModule {

    @Provides @Singleton
    fun demoCredentials() = DemoCredentials(MockBackend.DEMO_EMAIL, MockBackend.DEMO_PASSWORD)

    @Provides @Singleton
    fun devControls(impl: MockDevControls): DevControls = impl

    @Provides @Singleton @BackendInterceptor
    fun backendInterceptor(
        @ApplicationContext context: Context,
        json: Json,
        clock: Clock,
        controls: MockDevControls,
    ): Interceptor {
        val backend = MockBackend(
            store = MockStateStore(File(context.noBackupFilesDir, "mock_backend_state.json"), json),
            json = json,
            clock = clock,
            faults = { controls.backendFaults.value },
        )
        controls.backend = backend
        return MockBackendInterceptor(backend, { controls.backendFaults.value }, controls.forcedUnauthorized)
    }
}
