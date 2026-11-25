plugins {
    alias(libs.plugins.streamforge.android.feature)
}

android {
    namespace = "dev.streamforge.feature.devtools"
}

dependencies {
    implementation(projects.core.analytics)
    implementation(projects.core.playback.api)
}
