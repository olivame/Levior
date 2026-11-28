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

rootProject.name = "Levior"

include(":app")
include(":core-model")
include(":core-location")
include(":core-data")
include(":core-map-api")
include(":map-maplibre")
include(":core-designsystem")
include(":feature-map")
include(":feature-library")
include(":feature-joystick")
include(":feature-settings")
