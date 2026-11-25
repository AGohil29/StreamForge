package dev.streamforge.core.network.auth

import dev.streamforge.core.domain.repository.SessionEvents
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionEventBus @Inject constructor() : SessionEvents {
    private val expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val sessionExpired: Flow<Unit> = expired.asSharedFlow()
    fun emitExpired() {
        expired.tryEmit(Unit)
    }
}
