package dev.streamforge.core.network

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ApiErrorMappingTest {
    @Test fun `http codes map to domain errors`() {
        assertThat(mapHttp(401, null)).isEqualTo(DomainError.Unauthorized)
        assertThat(mapHttp(404, null)).isEqualTo(DomainError.NotFound)
        assertThat(mapHttp(429, """{"error":{"code":"RATE","message":"slow","retry_after":7}}""")).isEqualTo(DomainError.RateLimited(7))
        assertThat(mapHttp(503, """{"error":{"code":"DOWN","message":"x","retryable":false}}""")).isEqualTo(DomainError.Server(503, retryable = false))
        assertThat(mapHttp(403, """{"error":{"code":"KIDS_PROFILE","message":"x"}}""")).isEqualTo(DomainError.Forbidden("KIDS_PROFILE"))
    }

    @Test fun `transport exceptions map to offline and timeout`() = runTest {
        assertThat(apiCall<Unit> { throw SocketTimeoutException() }).isEqualTo(DataResult.Failure(DomainError.Timeout))
        assertThat(apiCall<Unit> { throw IOException("no route") }).isEqualTo(DataResult.Failure(DomainError.Offline))
    }
}
