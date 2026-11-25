package dev.streamforge.core.model

data class Account(val id: String, val email: String, val displayName: String)

data class ProfilePreferences(
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val subtitlesEnabled: Boolean = false,
    val autoplayNext: Boolean = true,
    val cellularDataSaver: Boolean = true,
)

data class Profile(
    val id: String,
    val name: String,
    val avatarSeed: Int,
    val isKids: Boolean,
    val maxMaturityRank: Int,
    val preferences: ProfilePreferences,
) {
    companion object {
        const val MAX_PROFILES = 5
    }
}

sealed interface AuthState {
    data object Unknown : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val account: Account) : AuthState

    /** Refresh token rejected or revoked; UI must return to login and explain why. */
    data object SessionExpired : AuthState
}
