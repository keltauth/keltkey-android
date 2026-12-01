// The slot occupier app of the device checks (app-check-on-use §15.2). A standalone build, not part of the app build:
// the root settings.gradle.kts does not include it, so the gate, CI and the release builds never build it.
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
    versionCatalogs {
        create("libs") {
            from(files("../../../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "KeltKeySlotOccupier"
include(":app")
