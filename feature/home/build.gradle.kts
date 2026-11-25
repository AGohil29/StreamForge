plugins {
    alias(libs.plugins.streamforge.android.feature)
}

android {
    namespace = "dev.streamforge.feature.home"
}

dependencies {
    implementation(projects.core.playback.api)
}
