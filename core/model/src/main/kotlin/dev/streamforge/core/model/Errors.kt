package dev.streamforge.core.model

/** Domain-level error taxonomy. Data sources map transport errors into these. */
sealed interface DomainError {
    val retryable: Boolean

    data object Offline : DomainError {
        override val retryable = true
    }
    data object Timeout : DomainError {
        override val retryable = true
    }
    data object Unauthorized : DomainError {
        override val retryable = false
    }
    data class Forbidden(val reason: String?) : DomainError {
        override val retryable = false
    }
    data object NotFound : DomainError {
        override val retryable = false
    }
    data class RateLimited(val retryAfterSeconds: Long?) : DomainError {
        override val retryable = true
    }
    data class Server(val code: Int, override val retryable: Boolean) : DomainError
    data class Validation(val field: String, val message: String) : DomainError {
        override val retryable = false
    }
    data class Serialization(val detail: String) : DomainError {
        override val retryable = false
    }
    data class Unknown(val detail: String?) : DomainError {
        override val retryable = true
    }
}

sealed interface DataResult<out T> {
    data class Success<T>(val value: T) : DataResult<T>
    data class Failure(val error: DomainError) : DataResult<Nothing>
}

inline fun <T, R> DataResult<T>.map(transform: (T) -> R): DataResult<R> = when (this) {
    is DataResult.Success -> DataResult.Success(transform(value))
    is DataResult.Failure -> this
}

fun <T> DataResult<T>.getOrNull(): T? = (this as? DataResult.Success)?.value

enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }

data class NetworkStatus(val isOnline: Boolean, val transport: NetworkTransport, val isMetered: Boolean) {
    companion object {
        val Unknown = NetworkStatus(isOnline = true, transport = NetworkTransport.OTHER, isMetered = false)
    }
}
