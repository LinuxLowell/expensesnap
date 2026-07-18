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
        // Tesseract4Android (on-device OCR) and MPAndroidChart (dashboard
        // pie chart) are published via JitPack only.
        maven("https://jitpack.io") {
            content {
                includeGroupByRegex("cz\\.adaptech.*")
                includeGroup("com.github.PhilJay")
            }
        }
    }
}

rootProject.name = "ExpenseSnap"
include(":app")
