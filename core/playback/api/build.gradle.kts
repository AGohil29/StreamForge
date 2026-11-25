plugins {
    alias(libs.plugins.streamforge.android.library)
}

android {
    namespace = "dev.streamforge.core.playback.api"
}

dependencies {
    api(projects.core.model)
    api(libs.media3.common)
    api(libs.kotlinx.coroutines.core)
}
