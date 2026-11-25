plugins {
    alias(libs.plugins.streamforge.android.application)
    alias(libs.plugins.streamforge.hilt)
}

android {
    namespace = "dev.streamforge.app"
    defaultConfig {
        applicationId = "dev.streamforge"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
}
