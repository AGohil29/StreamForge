plugins {
    alias(libs.plugins.streamforge.android.feature)
}

android {
    namespace = "dev.streamforge.feature.details"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}
