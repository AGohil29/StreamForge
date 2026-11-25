plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.streamforge.core.network"
}

dependencies {
    api(projects.core.domain)
    api(projects.core.security)
    api(libs.okhttp)
    api(libs.retrofit)
    api(libs.kotlinx.serialization.json)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.timber)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)
}
