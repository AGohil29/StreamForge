plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(
            mapOf(
                "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                "ktlint_standard_function-expression-body" to "disabled",
                "ktlint_standard_class-signature" to "disabled",
                "ktlint_standard_backing-property-naming" to "disabled",
            ),
        )
    }
    kotlinGradle {
        target("**/*.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get())
    }
}

// ---------------------------------------------------------------------------------------------
// Module boundary enforcement (docs/MODULE_STRUCTURE.md). Fails the build on forbidden edges.
// ---------------------------------------------------------------------------------------------
val moduleEdges: Provider<List<String>> =
    provider {
        subprojects
            .flatMap { p ->
                p.configurations
                    .filter { it.name.endsWith("mplementation") || it.name == "api" || it.name.endsWith("Api") }
                    .flatMap { c ->
                        c.dependencies.withType<ProjectDependency>().map { d -> "${p.path}->${d.path}@${c.name}" }
                    }
            }.distinct()
    }

tasks.register("verifyModuleGraph") {
    group = "verification"
    description = "Fails if a module depends on a module it must not depend on."
    val edges = moduleEdges
    doLast {
        val violations =
            edges.get().mapNotNull { edge ->
                val (from, rest) = edge.split("->")
                val (to, conf) = rest.split("@")
                val isTest = conf.contains("test", ignoreCase = true)
                when {
                    from.startsWith(":feature:") && to.startsWith(":feature:") -> {
                        "$edge: feature modules must not depend on other features"
                    }

                    from.startsWith(":core:") && to.startsWith(":feature:") -> {
                        "$edge: core modules must not depend on features"
                    }

                    from.startsWith(":feature:") && !isTest && to in
                        setOf(
                            ":core:data",
                            ":core:network",
                            ":core:database",
                            ":core:datastore",
                            ":core:mockbackend",
                            ":core:playback:media3",
                            ":core:downloads",
                            ":core:security",
                        )
                    -> {
                        "$edge: features may only use core API modules"
                    }

                    to == ":core:mockbackend" && !conf.startsWith("mock") && !isTest -> {
                        "$edge: mock backend may only be on the mock flavour classpath"
                    }

                    to == ":core:testing" && !isTest -> {
                        "$edge: core:testing is test-only"
                    }

                    from in setOf(":core:model", ":core:domain") && to !in setOf(":core:model", ":core:common") -> {
                        "$edge: pure domain modules must stay framework-free"
                    }

                    else -> {
                        null
                    }
                }
            }
        if (violations.isNotEmpty()) {
            throw GradleException("Module graph violations:\n" + violations.joinToString("\n"))
        }
        logger.lifecycle("verifyModuleGraph: ${edges.get().size} edges checked, 0 violations")
    }
}
