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
        maven("https://api.mapbox.com/downloads/v2/releases/maven") {
            content { includeGroupByRegex("com\\.mapbox.*") }
        }
    }
}

rootProject.name = "LastTrack"

include(":app")
include(":core:model", ":core:parser", ":core:data", ":core:map")
include(":map:google", ":map:arcgis")
include(":feature:explore")
