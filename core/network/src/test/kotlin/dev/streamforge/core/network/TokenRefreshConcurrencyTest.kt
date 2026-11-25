package dev.streamforge.core.network

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.common.Clock
import dev.streamforge.core.network.auth.AuthInterceptor
import dev.streamforge.core.network.auth.SessionEventBus
import dev.streamforge.core.network.auth.TokenRefresher
import dev.streamforge.core.security.SessionTokens
import dev.streamforge.core.security.TokenStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Interview question #6: "How do you handle concurrent token refresh?"
 * 20 requests fail with 401 at the same time; exactly one refresh must reach the server and all 20
 * must succeed with the new token.
 */
class TokenRefreshConcurrencyTest {

    private val server = MockWebServer()
    private val refreshCalls = AtomicInteger()

    @Volatile private var validToken = "access-1"

    private class InMemoryStore(initial: SessionTokens?) : TokenStore {
        val state = MutableStateFlow(initial)
        override val tokens: Flow<SessionTokens?> = state
        override suspend fun current() = state.value
        override suspend fun save(tokens: SessionTokens) {
            state.value = tokens
        }
        override suspend fun clear() {
            state.value = null
        }
    }

    private val clock = object : Clock {
        override fun nowEpochMs() = 1_000_000L
        override fun elapsedRealtimeMs() = 0L
    }

    private fun tokens(access: String) = SessionTokens(access, "refresh-1", accessTokenExpiresAtEpochMs = 10_000_000L, "acc", "e@x.io", "E")

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path.endsWith("/v1/auth/refresh") -> {
                        refreshCalls.incrementAndGet()
                        Thread.sleep(150) // widen the race window
                        validToken = "access-2"
                        MockResponse.Builder().code(200).body(
                            """{"access_token":"access-2","refresh_token":"refresh-2","expires_in":900,"account":{"id":"acc","email":"e@x.io","display_name":"E"}}""",
                        ).build()
                    }

                    request.headers["Authorization"] == "Bearer $validToken" -> MockResponse.Builder().code(200).body("{}").build()

                    else -> MockResponse.Builder().code(401).body("""{"error":{"code":"TOKEN_EXPIRED","message":"expired"}}""").build()
                }
            }
        }
        server.start()
        validToken = "access-2-not-yet" // server rejects the token clients currently hold
    }

    @After fun tearDown() = server.close()

    private fun buildClient(store: TokenStore, events: SessionEventBus): Pair<OkHttpClient, TokenRefresher> {
        val authApi = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthApi::class.java)
        val refresher = TokenRefresher(authApi, store, events, clock)
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(store, refresher, clock))
            .build()
        return client to refresher
    }

    @Test
    fun `twenty concurrent 401s trigger exactly one refresh`() {
        val store = InMemoryStore(tokens("access-1"))
        val (client, refresher) = buildClient(store, SessionEventBus())
        val pool = Executors.newFixedThreadPool(20)
        val start = CountDownLatch(1)
        val successes = AtomicInteger()
        repeat(20) {
            pool.execute {
                start.await()
                client.newCall(Request.Builder().url(server.url("/v1/home")).build()).execute().use {
                    if (it.code == 200) successes.incrementAndGet()
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue()

        assertThat(refreshCalls.get()).isEqualTo(1)
        assertThat(refresher.refreshCount.value).isEqualTo(1)
        assertThat(successes.get()).isEqualTo(20)
        assertThat(runBlocking { store.current() }?.accessToken).isEqualTo("access-2")
    }

    @Test
    fun `rejected refresh token clears the session and emits expiry`() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder().code(401).body("{}").build()
        }
        val store = InMemoryStore(tokens("access-1"))
        val events = SessionEventBus()
        var expired = false
        val job = Thread {
            runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(5_000) {
                    events.sessionExpired.collect {
                        expired = true
                        throw kotlinx.coroutines.CancellationException()
                    }
                }
            }
        }.apply { start() }
        Thread.sleep(100)
        val (client, _) = buildClient(store, events)
        client.newCall(Request.Builder().url(server.url("/v1/home")).build()).execute().close()
        job.join(5_000)

        assertThat(runBlocking { store.current() }).isNull()
        assertThat(expired).isTrue()
    }
}

/**
 * Regression for the on-device bug: when the 401 comes from an application interceptor (the mock
 * backend), the refresh-and-retry must still happen.
 */
class InterceptorBackendRefreshTest {
    @Test
    fun `401 from an in-process interceptor triggers refresh and retry`() {
        var valid = "a2"
        var refreshes = 0
        val fakeBackend = okhttp3.Interceptor { chain ->
            val req = chain.request()
            val (code, body) = when {
                req.url.encodedPath.endsWith("/v1/auth/refresh") -> {
                    refreshes++
                    200 to """{"access_token":"a2","refresh_token":"r2","expires_in":900,"account":{"id":"acc","email":"e@x.io","display_name":"E"}}"""
                }

                req.header("Authorization") == "Bearer $valid" -> 200 to "{}"

                else -> 401 to "{}"
            }
            okhttp3.Response.Builder().request(req).protocol(okhttp3.Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody()).build()
        }
        val clock = object : Clock {
            override fun nowEpochMs() = 0L
            override fun elapsedRealtimeMs() = 0L
        }
        val store = object : TokenStore {
            var t: SessionTokens? = SessionTokens("a1", "r1", 10_000_000, "acc", "e@x.io", "E")
            override val tokens: Flow<SessionTokens?> get() = MutableStateFlow(t)
            override suspend fun current() = t
            override suspend fun save(tokens: SessionTokens) {
                t = tokens
            }
            override suspend fun clear() {
                t = null
            }
        }
        val authApi = Retrofit.Builder().baseUrl("https://api.test/")
            .client(OkHttpClient.Builder().addInterceptor(fakeBackend).build())
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build().create(AuthApi::class.java)
        val refresher = TokenRefresher(authApi, store, SessionEventBus(), clock)
        val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(store, refresher, clock)).addInterceptor(fakeBackend).build()

        val code = client.newCall(Request.Builder().url("https://api.test/v1/home").build()).execute().use { it.code }

        assertThat(code).isEqualTo(200)
        assertThat(refreshes).isEqualTo(1)
        assertThat(valid).isEqualTo("a2")
    }
}
