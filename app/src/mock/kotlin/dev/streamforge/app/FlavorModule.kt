package dev.streamforge.app

/**
 * Mock flavour: the in-process backend (core:mockbackend) contributes the backend interceptor,
 * demo credentials and DevControls through its own Hilt module. No TLS reaches the API host, so no
 * pinning is configured here (D10) — pinning logic is covered by CertificatePinningTest instead.
 */
internal object FlavorModule
