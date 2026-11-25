plugins {
    alias(libs.plugins.streamforge.android.feature)
}

android {
    namespace = "dev.streamforge.feature.search"
}

dependencies {
    implementation(libs.paging.compose)
}
