plugins {
    alias(libs.plugins.streamforge.android.feature)
}

android {
    namespace = "dev.streamforge.feature.player"
}

dependencies {
    implementation(projects.core.playback.api)
    implementation(libs.media3.ui.compose)
    implementation(libs.androidx.activity.compose)
}
