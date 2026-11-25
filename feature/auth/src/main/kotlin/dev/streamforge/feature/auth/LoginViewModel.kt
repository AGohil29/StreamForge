package dev.streamforge.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.usecase.ValidateCredentialsUseCase
import dev.streamforge.core.model.AuthState
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val generalError: String? = null,
    val isLoading: Boolean = false,
    val sessionExpired: Boolean = false,
) {
    val canSubmit: Boolean get() = !isLoading && email.isNotBlank() && password.isNotEmpty()
}

/** Navigation after success is driven by the app shell observing AuthState (single source of truth). */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val validate: ValidateCredentialsUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (auth.authState.first() == AuthState.SessionExpired) {
                _state.update { it.copy(sessionExpired = true) }
                auth.acknowledgeSessionExpired()
            }
        }
    }

    fun onEmailChange(value: String) = _state.update { it.copy(email = value.take(254), emailError = null, generalError = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value.take(128), passwordError = null, generalError = null) }

    fun submit() {
        val s = _state.value
        if (s.isLoading) return
        validate(s.email, s.password)?.let { v ->
            _state.update { if (v.field == "email") it.copy(emailError = v.message) else it.copy(passwordError = v.message) }
            return
        }
        run { auth.login(s.email, s.password) }
    }

    fun useDemoAccount() = run { auth.loginWithDemoAccount() }

    private fun run(block: suspend () -> DataResult<Unit>) {
        _state.update { it.copy(isLoading = true, generalError = null, sessionExpired = false) }
        viewModelScope.launch {
            val result = block()
            _state.update { st ->
                when (result) {
                    is DataResult.Success -> st.copy(isLoading = false, password = "")
                    is DataResult.Failure -> st.copy(isLoading = false, generalError = result.error.toMessage())
                }
            }
        }
    }

    private fun DomainError.toMessage(): String = when (this) {
        DomainError.Unauthorized -> "Email or password is incorrect."
        DomainError.Offline -> "You're offline. Check your connection and try again."
        DomainError.Timeout -> "The server took too long to respond. Try again."
        is DomainError.Forbidden -> if (reason == "DEMO_UNAVAILABLE") "The demo account isn't available in this build." else "Sign-in isn't allowed for this account."
        is DomainError.RateLimited -> "Too many attempts. Wait a moment and try again."
        is DomainError.Server -> "StreamForge is having trouble right now. Try again shortly."
        else -> "Something went wrong. Try again."
    }
}
