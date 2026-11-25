pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "StreamForge"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":core:common")
include(":core:model")
include(":core:domain")
include(":core:analytics")
include(":core:playback:api")
include(":core:designsystem")
include(":core:security")
include(":core:network")
include(":core:database")
include(":core:datastore")
include(":core:mockbackend")
include(":core:data")
include(":core:navigation")
include(":core:ui")
include(":core:testing")
include(":feature:auth")
include(":feature:profiles")
include(":feature:home")
include(":feature:search")
include(":feature:details")
include(":feature:mylist")
include(":feature:settings")
include(":core:playback:media3")
include(":core:downloads")
include(":feature:player")
include(":feature:downloads")
include(":feature:devtools")
include(":benchmarks")
