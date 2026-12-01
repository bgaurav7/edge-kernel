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
        // litekernel-core AARs are resolved from the local Maven cache.
        // Publish them once before opening this project:
        //   cd litekernel-core/platforms/android && ./gradlew publishToMavenLocal
        mavenLocal()
        google()
        mavenCentral()
    }
}

rootProject.name = "LiteKernel"
include(":app")
include(":LiteKernel")
