package dev.streamforge.core.domain.usecase

import dev.streamforge.core.model.DomainError
import javax.inject.Inject

/** Client-side validation only; the server remains the authority. */
class ValidateCredentialsUseCase @Inject constructor() {
    operator fun invoke(email: String, password: String): DomainError.Validation? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> DomainError.Validation("email", "Enter your email")
            trimmed.length > 254 || !EMAIL.matches(trimmed) -> DomainError.Validation("email", "Enter a valid email")
            password.isEmpty() -> DomainError.Validation("password", "Enter your password")
            password.length < 8 -> DomainError.Validation("password", "Password must be at least 8 characters")
            password.length > 128 -> DomainError.Validation("password", "Password is too long")
            else -> null
        }
    }

    private companion object {
        val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }
}
