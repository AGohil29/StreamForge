plugins {
    alias(libs.plugins.streamforge.android.library.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "dev.streamforge.core.designsystem"
}

dependencies {
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.animation)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}

roborazzi {
    // Goldens are committed so CI can run verifyRoborazziDebug.
    outputDir.set(file("src/test/screenshots"))
}
