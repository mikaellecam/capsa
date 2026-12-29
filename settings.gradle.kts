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

rootProject.name = "Capsa"

include(":app")
include(":core:model")
include(":core:security")
include(":core:database")
include(":core:designsystem")
include(":source:local")
include(":source:server")
include(":feature:library")
include(":feature:reader-book")
include(":feature:reader-image")
include(":feature:discover")
include(":feature:rankings")
