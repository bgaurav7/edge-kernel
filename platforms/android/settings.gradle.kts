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
        google()
        mavenCentral()
    }
}

rootProject.name = "CortexKernel"
include(":app")
include(":CortexKernel")

// Wire cortexkernel-core AAR modules as composite builds so Gradle resolves
// com.cortexswarm.cortexkernel:CortexKernel* coordinates from source instead
// of a remote Maven repo during local development.
// Prerequisites: cortexkernel-core native build must be complete (see
// cortexkernel-core/README.md for the full NDK + LiteRT-LM + Gluecodium setup).
includeBuild("../../../cortexkernel-core/platforms/android") {
    dependencySubstitution {
        substitute(module("com.cortexswarm.cortexkernel:CortexKernelCore"))
            .using(project(":CortexKernelCore"))
        substitute(module("com.cortexswarm.cortexkernel:CortexKernelMemory"))
            .using(project(":CortexKernelMemory"))
        substitute(module("com.cortexswarm.cortexkernel:CortexKernelAiLiteRtLm"))
            .using(project(":CortexKernelAiLiteRtLm"))
    }
}
