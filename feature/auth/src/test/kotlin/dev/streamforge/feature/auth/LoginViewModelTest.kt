package dev.streamforge.feature.auth

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.domain.usecase.ValidateCredentialsUseCase
import dev.streamforge.core.model.AuthState
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.testing.FakeAuthRepository
import dev.streamforge.core.testing.MainDispatcherRule
import org.junit.Rule
import org.junit.Test

class LoginViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val auth = FakeAuthRepository()

    @Test fun `invalid email is rejected locally without calling the server`() {
        val vm = LoginViewModel(auth, ValidateCredentialsUseCase())
        vm.onEmailChange("not-an-email")
        vm.onPasswordChange("longenough")
        vm.submit()
        assertThat(vm.state.value.emailError).isEqualTo("Enter a valid email")
        assertThat(auth.loginCalls).isEmpty()
    }

    @Test fun `wrong credentials surface a friendly message and keep the email`() {
        auth.nextLoginResult = DataResult.Failure(DomainError.Unauthorized)
        val vm = LoginViewModel(auth, ValidateCredentialsUseCase())
        vm.onEmailChange("a@b.io")
        vm.onPasswordChange("password-1")
        vm.submit()
        assertThat(vm.state.value.generalError).isEqualTo("Email or password is incorrect.")
        assertThat(vm.state.value.email).isEqualTo("a@b.io")
        assertThat(vm.state.value.isLoading).isFalse()
    }

    @Test fun `successful login clears the password and signs in`() {
        val vm = LoginViewModel(auth, ValidateCredentialsUseCase())
        vm.onEmailChange("a@b.io")
        vm.onPasswordChange("password-1")
        vm.submit()
        assertThat(vm.state.value.password).isEmpty()
        assertThat(auth.state.value).isInstanceOf(AuthState.SignedIn::class.java)
    }

    @Test fun `expired session is announced once and acknowledged`() {
        auth.state.value = AuthState.SessionExpired
        val vm = LoginViewModel(auth, ValidateCredentialsUseCase())
        assertThat(vm.state.value.sessionExpired).isTrue()
        assertThat(auth.state.value).isEqualTo(AuthState.SignedOut)
    }
}
