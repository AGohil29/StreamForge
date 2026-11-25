package dev.streamforge.app

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.CertificatePinner
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Remote flavour: pin the API host's SPKI (primary + backup) when pins are supplied at build time
 * (-PstreamforgeApiPins=sha256/…,sha256/…). Media CDNs and licence servers are never pinned (D10).
 * Rotation: ship the new key as the backup pin first, then rotate the server certificate.
 */
@Module
@InstallIn(SingletonComponent::class)
object FlavorModule {
    @Provides @Singleton
    fun certificatePinner(): CertificatePinner {
        val pins = BuildConfig.API_PINS.split(',').map { it.trim() }.filter { it.startsWith("sha256/") }
        if (pins.isEmpty()) return CertificatePinner.DEFAULT
        val host = BuildConfig.API_BASE_URL.toHttpUrl().host
        return CertificatePinner.Builder().apply { pins.forEach { add(host, it) } }.build()
    }
}
