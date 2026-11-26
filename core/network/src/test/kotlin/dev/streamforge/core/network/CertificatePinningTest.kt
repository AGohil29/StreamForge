package dev.streamforge.core.network

import com.google.common.truth.Truth.assertThat
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * D10: API pinning is validated here (the mock flavour never opens TLS to the API host).
 * Shows a matching pin succeeds, a rotated key fails closed, and a backup pin makes rotation safe.
 */
class CertificatePinningTest {
    private val server = MockWebServer()
    private val root = HeldCertificate.Builder().certificateAuthority(0).commonName("StreamForge Test Root").build()
    private val currentKey = HeldCertificate.Builder().signedBy(root).addSubjectAlternativeName("localhost").build()
    private val nextKey = HeldCertificate.Builder().signedBy(root).addSubjectAlternativeName("localhost").build()
    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build()

    private fun serveWith(cert: HeldCertificate) {
        val serverCerts = HandshakeCertificates.Builder().heldCertificate(cert, root.certificate).build()
        server.useHttps(serverCerts.sslSocketFactory())
        server.enqueue(MockResponse.Builder().code(200).body("ok").build())
        server.start()
    }

    private fun client(vararg pins: HeldCertificate) = OkHttpClient.Builder()
        .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
        .certificatePinner(CertificatePinner.Builder().apply { pins.forEach { add("localhost", CertificatePinner.pin(it.certificate)) } }.build())
        .connectTimeout(5, TimeUnit.SECONDS)
        .build()

    private fun call(c: OkHttpClient) = c.newCall(Request.Builder().url(server.url("/v1/home")).build()).execute().use { it.code }

    @Before fun setUp() = Unit

    @After fun tearDown() = server.close()

    @Test fun `matching pin succeeds`() {
        serveWith(currentKey)
        assertThat(call(client(currentKey))).isEqualTo(200)
    }

    @Test fun `server key rotated without a shipped backup pin fails closed`() {
        serveWith(nextKey)
        // OkHttp may try another localhost route after the pin failure; the pin failure is then suppressed.
        val e = assertThrows(java.io.IOException::class.java) { call(client(currentKey)) }
        val chain = generateSequence<Throwable>(e) { it.cause }.flatMap { sequenceOf(it) + it.suppressed.asSequence() }
        assertThat(chain.any { it is SSLPeerUnverifiedException }).isTrue()
    }

    @Test fun `backup pin shipped ahead of rotation keeps clients working`() {
        serveWith(nextKey)
        assertThat(call(client(currentKey, nextKey))).isEqualTo(200)
    }
}
