package dev.streamforge.core.security

/** Removes credentials and personal data from strings before they reach any log sink. */
object LogRedaction {
    private val bearer = Regex("(?i)bearer\\s+[A-Za-z0-9._~+/-]+=*")
    private val jwt = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val tokenParam = Regex("(?i)(access_token|refresh_token|token|password)=([^&\\s\"]+)")
    private val jsonSecret = Regex("(?i)\"(access_token|refresh_token|password)\"\\s*:\\s*\"[^\"]*\"")

    fun redact(input: String): String = input
        .replace(bearer, "Bearer <redacted>")
        .replace(jwt, "<jwt>")
        .replace(jsonSecret) { "\"${it.groupValues[1]}\":\"<redacted>\"" }
        .replace(tokenParam) { "${it.groupValues[1]}=<redacted>" }
        .replace(email, "<email>")
}
