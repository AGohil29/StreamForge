plugins {
    alias(libs.plugins.streamforge.android.library)
}

android {
    namespace = "dev.streamforge.core.testing"
}

dependencies {
    api(projects.core.domain)
    api(projects.core.playback.api)
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
    api(libs.truth)
    api(libs.turbine)
    api(libs.paging.common)
}
