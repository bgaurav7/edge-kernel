pluginManagement {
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
        // edge-kernel-core comes from Maven Central. To build against a core
        // checkout instead, see the includeBuild block below.
        google()
        mavenCentral()
    }
}

rootProject.name = "EdgeKernel"
include(":app")
include(":EdgeKernel")
include(":lab")

// Opt-in local override: build against a core checkout instead of Maven Central.
//   ./gradlew assembleDebug -Pedgekernel.corePath=/path/to/edge-kernel-core
// or set EDGEKERNEL_CORE_PATH. Without it, nothing local is ever read.
val corePath = providers.gradleProperty("edgekernel.corePath")
    .orElse(providers.environmentVariable("EDGEKERNEL_CORE_PATH"))
    .orNull
if (!corePath.isNullOrBlank()) {
    val coreAndroid = file("$corePath/platforms/android")
    require(coreAndroid.resolve("settings.gradle.kts").exists()) {
        "edgekernel.corePath does not point at an edge-kernel-core checkout: $corePath"
    }
    includeBuild(coreAndroid) {
        name = "edge-kernel-core-build"
        dependencySubstitution {
            substitute(module("io.github.bgaurav7.edgekernel:edge-kernel-core")).using(project(":EdgeKernelCore"))
            substitute(module("io.github.bgaurav7.edgekernel:edge-kernel-memory")).using(project(":EdgeKernelMemory"))
            substitute(module("io.github.bgaurav7.edgekernel:edge-kernel-ai")).using(project(":EdgeKernelAI"))
        }
    }
}
