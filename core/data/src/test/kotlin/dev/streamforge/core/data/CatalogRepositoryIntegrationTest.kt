package dev.streamforge.core.data

import android.content.Context
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.repository.CatalogRepositoryImpl
import dev.streamforge.core.database.StreamForgeDatabase
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.SearchQuery
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.testing.TestData
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Repository + Room (in-memory) + real Retrofit/serialization against MockWebServer: verifies the
 * API contract, offline-first reads, stale-while-revalidate and Paging's RemoteMediator.
 */
@RunWith(AndroidJUnit4::class)
class CatalogRepositoryIntegrationTest {
    private val server = MockWebServer()
    private lateinit var db: StreamForgeDatabase
    private lateinit var repo: CatalogRepositoryImpl
    private var now = 1_000_000L
    private val clock = object : Clock {
        override fun nowEpochMs() = now
        override fun elapsedRealtimeMs() = now
    }
    private var homeCalls = 0
    private var failHome = false

    private fun title(id: String, rank: Int) = """{"id":"$id","type":"MOVIE","name":"${id.uppercase()}","year":2024,"maturity_label":"x","maturity_rank":$rank,"poster_url":"p","backdrop_url":"b","genre_ids":["drama"]}"""

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                return when {
                    path == "/v1/home" -> {
                        homeCalls++
                        if (failHome) {
                            MockResponse.Builder().code(503).body("""{"error":{"code":"DOWN","message":"down","retryable":true}}""").build()
                        } else {
                            MockResponse.Builder().code(200).body("""{"featured":${title("hero", 2)},"rails":[{"id":"trending","label":"Trending","type":"TRENDING","items":[${title("a", 1)},${title("b", 4)}]}]}""").build()
                        }
                    }

                    path == "/v1/search" -> {
                        val cursor = request.url.queryParameter("cursor")?.toInt() ?: 0
                        val items = (cursor until minOf(cursor + 20, 45)).joinToString(",") { title("s$it", 1) }
                        val next = if (cursor + 20 < 45) "\"${cursor + 20}\"" else "null"
                        MockResponse.Builder().code(200).body("""{"items":[$items],"next_cursor":$next}""").build()
                    }

                    else -> MockResponse.Builder().code(404).body("{}").build()
                }
            }
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, StreamForgeDatabase::class.java).allowMainThreadQueries().build()
        val api = Retrofit.Builder().baseUrl(server.url("/")).client(OkHttpClient())
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build().create(StreamForgeApi::class.java)
        repo = CatalogRepositoryImpl(api, db.catalogDao(), clock)
    }

    @After fun tearDown() {
        db.close()
        server.close()
    }

    @Test fun `home refresh is skipped inside the TTL and forced refresh bypasses it`() = runTest {
        repo.refreshHome(TestData.adult)
        repo.refreshHome(TestData.adult)
        assertThat(homeCalls).isEqualTo(1)
        repo.refreshHome(TestData.adult, force = true)
        assertThat(homeCalls).isEqualTo(2)
        now += CatalogRepositoryImpl.HOME_TTL_MS + 1
        repo.refreshHome(TestData.adult)
        assertThat(homeCalls).isEqualTo(3)
    }

    @Test fun `cached home survives a failing refresh and is flagged stale after the TTL`() = runTest {
        repo.refreshHome(TestData.adult)
        failHome = true
        now += CatalogRepositoryImpl.HOME_TTL_MS + 1
        val r = repo.refreshHome(TestData.adult)
        assertThat(r).isEqualTo(DataResult.Failure(DomainError.Server(503, retryable = true)))
        val feed = repo.homeFeed(TestData.adult).first()!!
        assertThat(feed.featured?.id).isEqualTo("hero")
        assertThat(feed.rails.single().items.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(feed.isStale).isTrue()
    }

    @Test fun `search pages through the RemoteMediator and filters by maturity in Room`() = runTest {
        val items = repo.search(SearchQuery("s"), maxMaturityRank = 4).asSnapshot { appendScrollWhile { true } }
        assertThat(items).hasSize(45)
        assertThat(items.first().id).isEqualTo("s0")
        // Kids profile: same cache, rank filter applied in the DAO query.
        val kids = repo.search(SearchQuery("s"), maxMaturityRank = 0).asSnapshot()
        assertThat(kids).isEmpty()
    }
}
