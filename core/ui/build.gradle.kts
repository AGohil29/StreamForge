plugins {
    alias(libs.plugins.streamforge.android.library.compose)
}

android {
    namespace = "dev.streamforge.core.ui"
}

dependencies {
    api(projects.core.designsystem)
    api(projects.core.model)
    api(libs.coil.compose)
    api(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.window)
}
