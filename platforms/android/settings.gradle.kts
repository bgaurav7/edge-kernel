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
        // cortexkernel-core AARs are resolved from the local Maven cache.
        // Publish them once before opening this project:
        //   cd cortexkernel-core/platforms/android && ./gradlew publishToMavenLocal
        mavenLocal()
        google()
        mavenCentral()
    }
}

rootProject.name = "CortexKernel"
include(":app")
include(":CortexKernel")
