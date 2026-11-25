plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.streamforge.core.security"
}

dependencies {
    implementation(projects.core.common)
    implementation(libs.tink.android)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
}
