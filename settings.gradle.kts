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

rootProject.name = "montaj-pro-studio"

include(
    ":app",
    ":core",
    ":core-ui",
    ":core-media",
    ":core-rendering",
    ":core-audio",
    ":core-data",
    ":core-ai",
    ":feature-home",
    ":feature-import",
    ":feature-editor",
    ":feature-timeline",
    ":feature-effects",
    ":feature-football",
    ":feature-tactics",
    ":feature-text",
    ":feature-audio",
    ":feature-export",
    ":feature-templates",
    ":feature-quran",
    ":feature-settings",
)
