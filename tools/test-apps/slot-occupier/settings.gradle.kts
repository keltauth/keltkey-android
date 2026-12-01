// The slot occupier app of the device checks (app-check-on-use §15.2). A standalone build, not part of the app build:
// the root settings.gradle.kts does not include it, so the gate, CI and the release builds never build it.
// The repository filters are the same as in the root settings.gradle.kts (dependency-verification M6, M20). Dependency
// verification is not enabled for this build: Gradle reads gradle/verification-metadata.xml and gradle.properties from
// this folder, not from the repository root.
pluginManagement {
    repositories {
        // dependency-verification M6: these groups only from Google Maven, and Google Maven only for them.
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
            }
        }
        // The AboutLibraries plugins are only on the Gradle Plugin Portal.
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter {
                includeGroup("com.mikepenz.aboutlibraries.plugin")
                includeGroup("com.mikepenz.aboutlibraries.plugin.android")
            }
        }
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
            }
        }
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
