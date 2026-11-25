package dev.streamforge.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.model.AuthState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Root navigation gate derived from session + profile state (single source of truth for auth routing). */
sealed interface AppGate {
    data object Loading : AppGate
    data object SignedOut : AppGate
    data object NeedsProfile : AppGate
    data class Ready(val profileId: String) : AppGate
}

@HiltViewModel
class AppViewModel @Inject constructor(auth: AuthRepository, profiles: ProfileRepository) : ViewModel() {
    val gate: StateFlow<AppGate> = combine(auth.authState, profiles.activeProfile) { a, p ->
        when (a) {
            AuthState.Unknown -> AppGate.Loading
            AuthState.SignedOut, AuthState.SessionExpired -> AppGate.SignedOut
            is AuthState.SignedIn -> if (p == null) AppGate.NeedsProfile else AppGate.Ready(p.id)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppGate.Loading)
}
