plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
}

android {
    namespace = "dev.streamforge.core.playback.media3"
}

dependencies {
    api(projects.core.playback.api)
    implementation(projects.core.domain)
    implementation(projects.core.analytics)
    implementation(projects.core.network)
    api(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.database)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.timber)
    implementation(libs.androidx.tracing)
    testImplementation(libs.media3.test.utils)
    testImplementation(libs.media3.test.utils.robolectric)
}
