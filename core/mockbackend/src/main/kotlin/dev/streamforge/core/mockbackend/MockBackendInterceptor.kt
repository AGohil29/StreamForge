package dev.streamforge.core.mockbackend

import dev.streamforge.core.domain.repository.BackendFaultConfig
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * In-process backend (ADR-07). Sits last in the OkHttp chain, so every request still travels through
 * the real Retrofit, serialization, auth interceptor, authenticator and error-mapping code. Requests
 * to any other host pass through untouched. Fault injection happens here so the client-side
 * resilience code is exercised exactly as it would be against a misbehaving server.
 */
internal class MockBackendInterceptor(
    private val backend: MockBackend,
    private val faults: () -> BackendFaultConfig,
    private val forcedUnauthorized: AtomicInteger,
) : Interceptor {

    private val artworkCache = ConcurrentHashMap<String, ByteArray>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return when (request.url.host) {
            MockBackend.CDN_HOST -> serveArtwork(request)
            MockBackend.API_HOST -> serveApi(request)
            else -> chain.proceed(request)
        }
    }

    private fun serveApi(request: Request): Response {
        val f = faults()
        val rng = Random(f.seed + request.url.encodedPath.hashCode() + System.nanoTime())
        if (f.offline) throw IOException("Simulated offline (dev tools)")
        val latency = f.latencyMs + if (f.latencyJitterMs > 0) rng.nextLong(f.latencyJitterMs + 1) else 0
        if (latency > 0) Thread.sleep(latency)

        val path = request.url.encodedPath
        val isAuthCall = path.endsWith("/auth/login") || path.endsWith("/auth/refresh")
        if (!isAuthCall && forcedUnauthorized.get() > 0 && forcedUnauthorized.getAndDecrement() > 0) {
            backend.invalidateAccessTokens()
            return respond(request, backend.error(401, "TOKEN_REVOKED", "Simulated token revocation (dev tools)"))
        }
        if (!isAuthCall && f.errorRatePercent > 0 && rng.nextInt(100) < f.errorRatePercent) {
            return respond(request, backend.error(503, "SIMULATED_OUTAGE", "Simulated server error (dev tools)", retryable = true))
        }

        val body = request.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }
        val query = (0 until request.url.querySize).associate { request.url.queryParameterName(it) to (request.url.queryParameterValue(it) ?: "") }
        var result = backend.handle(request.method, path, query, body, request.header("Authorization"))
        if (f.malformedJson && request.method == "GET" && result.code == 200) {
            result = result.copy(body = result.body.take(result.body.length / 2))
        }
        return respond(request, result)
    }

    private fun serveArtwork(request: Request): Response {
        // /art/{kind}/{id}.jpg
        val parts = request.url.pathSegments
        val kind = parts.getOrNull(1)?.let { k -> ArtworkRenderer.Kind.entries.firstOrNull { it.name.equals(k, true) } }
        val id = parts.getOrNull(2)?.removeSuffix(".jpg")
        if (kind == null || id == null) return respond(request, MockResult(404, "", "text/plain"))
        val bytes = artworkCache.getOrPut("$kind/$id") {
            val (title, subtitle) = artworkText(id)
            ArtworkRenderer.render(kind, id, title, subtitle)
        }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("Cache-Control", "public, max-age=604800")
            .body(bytes.toResponseBody("image/jpeg".toMediaType()))
            .build()
    }

    private fun artworkText(id: String): Pair<String, String?> {
        MockCatalog.byId[id]?.let { t -> return t.name to if (t.type == "SERIES") "Series" else t.year.toString() }
        MockCatalog.episodeById(id)?.let { e -> return e.name to "S${e.season} · E${e.number}" }
        return id to null
    }

    private fun respond(request: Request, result: MockResult): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(result.code)
        .message(if (result.code < 400) "OK" else "Error")
        .header("X-StreamForge-Backend", "mock")
        .body(result.body.toResponseBody(result.contentType.toMediaType()))
        .build()
}
