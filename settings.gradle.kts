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

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "WrapKit"

include(":app")
include(":core:model")
include(":core:i18n")
include(":core:security")
include(":core:designsystem")
include(":core:storage")
include(":core:catalog")
include(":core:ui-workbench")
include(":engines:pure")
include(":engines:platform")
include(":benchmark")
