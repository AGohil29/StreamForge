package dev.streamforge.core.network

import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.network.dto.ApiErrorDto
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

internal val ErrorJson = Json { ignoreUnknownKeys = true }

/** Centralised transport → domain error mapping. Every repository network call goes through here. */
suspend fun <T> apiCall(block: suspend () -> T): DataResult<T> = try {
    DataResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    DataResult.Failure(mapHttp(e.code(), e.response()?.errorBody()?.string()))
} catch (e: SocketTimeoutException) {
    DataResult.Failure(DomainError.Timeout)
} catch (e: IOException) {
    DataResult.Failure(DomainError.Offline)
} catch (e: SerializationException) {
    DataResult.Failure(DomainError.Serialization(e.message ?: "malformed response"))
} catch (e: IllegalArgumentException) {
    // kotlinx.serialization reports some decoding failures as IllegalArgumentException.
    DataResult.Failure(DomainError.Serialization(e.message ?: "malformed response"))
}

fun mapHttp(code: Int, body: String?): DomainError {
    val parsed = body?.let { runCatching { ErrorJson.decodeFromString(ApiErrorDto.serializer(), it).error }.getOrNull() }
    return when (code) {
        401 -> DomainError.Unauthorized
        403 -> DomainError.Forbidden(parsed?.code)
        404 -> DomainError.NotFound
        422, 400 -> DomainError.Validation(field = parsed?.code ?: "request", message = parsed?.message ?: "Invalid request")
        429 -> DomainError.RateLimited(parsed?.retryAfterSeconds)
        in 500..599 -> DomainError.Server(code, retryable = parsed?.retryable ?: true)
        else -> DomainError.Unknown("HTTP $code")
    }
}
