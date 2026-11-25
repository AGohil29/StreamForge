plugins {
    alias(libs.plugins.streamforge.jvm.library)
}

dependencies {
    api(projects.core.model)
    api(projects.core.common)
    api(libs.paging.common)
    testImplementation(libs.mockk)
}
