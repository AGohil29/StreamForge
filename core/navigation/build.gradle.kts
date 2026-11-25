plugins {
    alias(libs.plugins.streamforge.android.library.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.streamforge.core.navigation"
}

dependencies {
    api(libs.androidx.navigation3.runtime)
    api(libs.kotlinx.serialization.json)
}
