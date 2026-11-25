plugins {
    alias(libs.plugins.streamforge.android.application)
    alias(libs.plugins.streamforge.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "dev.streamforge.app"
    defaultConfig {
        applicationId = "dev.streamforge"
        versionCode = 1
        versionName = "0.1.0"
    }
    buildFeatures.buildConfig = true

    flavorDimensions += "backend"
    productFlavors {
        create("mock") {
            dimension = "backend"
            isDefault = true
            buildConfigField("String", "API_BASE_URL", "\"https://api.streamforge.mock/\"")
            buildConfigField("String", "API_PINS", "\"\"")
        }
        create("remote") {
            dimension = "backend"
            val baseUrl = providers.gradleProperty("streamforgeApiBaseUrl").getOrElse("https://api.streamforge.example/")
            // SPKI pins "sha256/…" comma-separated, supplied at build time (never committed). Empty = no pinning.
            val pins = providers.gradleProperty("streamforgeApiPins").getOrElse("")
            buildConfigField("String", "API_BASE_URL", "\"$baseUrl\"")
            buildConfigField("String", "API_PINS", "\"$pins\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Portfolio build: signed with the debug key so it installs locally. Real releases use a CI secret.
            signingConfig = signingConfigs.getByName("debug")
        }
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles("benchmark-rules.pro")
        }
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(projects.core.network)
    implementation(projects.core.security)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
    implementation(projects.core.navigation)
    implementation(projects.core.analytics)
    implementation(projects.core.playback.api)
    implementation(projects.core.playback.media3)
    implementation(projects.core.downloads)
    "mockImplementation"(projects.core.mockbackend)

    implementation(projects.feature.auth)
    implementation(projects.feature.profiles)
    implementation(projects.feature.home)
    implementation(projects.feature.search)
    implementation(projects.feature.details)
    implementation(projects.feature.player)
    implementation(projects.feature.downloads)
    implementation(projects.feature.mylist)
    implementation(projects.feature.settings)
    implementation(projects.feature.devtools)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.tracing)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.timber)
    implementation(libs.okhttp)
    debugImplementation(libs.okhttp.logging)
    debugImplementation(libs.leakcanary)

    testImplementation(projects.core.testing)
    androidTestImplementation(projects.core.testing)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

baselineProfile {
    // Profiles are generated on a connected device and committed (src/<variant>/generated/baselineProfiles).
    saveInSrc = true
    automaticGenerationDuringBuild = false
}

dependencies {
    "baselineProfile"(projects.benchmarks)
}
