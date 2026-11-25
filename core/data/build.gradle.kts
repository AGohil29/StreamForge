plugins {
    alias(libs.plugins.streamforge.android.library)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.streamforge.core.data"
}

dependencies {
    api(projects.core.domain)
    api(projects.core.analytics)
    implementation(projects.core.network)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.security)
    implementation(libs.paging.runtime)
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
    testImplementation(libs.work.testing)
    testImplementation(libs.paging.testing)
    testImplementation(libs.okhttp.mockwebserver)
}

dependencies {
    testImplementation(projects.core.testing)
    testImplementation(libs.retrofit.kotlinx.serialization)
}
