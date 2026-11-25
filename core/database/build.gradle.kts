plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.streamforge.room)
}

android {
    namespace = "dev.streamforge.core.database"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    api(libs.room.paging)
    api(libs.paging.common)
}
