plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
}

android {
    namespace = "dev.streamforge.core.datastore"
}

dependencies {
    api(projects.core.domain)
    api(libs.datastore.preferences)
}
