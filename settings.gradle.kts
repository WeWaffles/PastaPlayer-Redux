pluginManagement {
    repositories {
        google()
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

rootProject.name = "PastaPlayer"
include(":app")
// The PC version: the same app, for Windows (and Linux and Mac).
include(":desktop")
// The TV app: a second screen for the other two.
include(":tv")
