plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.streamforge.core.mockbackend"
}

dependencies {
    implementation(projects.core.network)
    implementation(projects.core.common)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
    testImplementation(libs.okhttp.mockwebserver)
}
