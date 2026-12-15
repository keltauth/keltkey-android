import org.gradle.api.artifacts.verification.DependencyVerificationMode

// The slot occupier app of the device checks (app-check-on-use §15.2). A standalone build, not part of the app build:
// the root settings.gradle.kts does not include it, so the gate and the release builds never build it; build-apk.yml
// builds it only for a pull request with a build-system change (test-app-verification M1).
// The repository filters are the same as in the root settings.gradle.kts (dependency-verification M6, M20). Gradle
// reads gradle/verification-metadata.xml and gradle.properties from this folder, not from the repository root, so the
// test app's own file verifies its dependencies; docs/scripts/update-verification-metadata.sh writes it
// (test-app-verification M1, T1).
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

// Dependency verification is strict in every build of this test app, as in the app's build (dependency-verification
// M1, M21, T18; test-app-verification M1, T1). Gradle's effective mode covers every way of setting it.
// --write-verification-metadata keeps the mode strict, so the generation passes this check.
val dependencyVerificationMode = gradle.startParameter.dependencyVerificationMode
if (dependencyVerificationMode != DependencyVerificationMode.STRICT) {
    throw GradleException(
        "Dependency verification must be strict (dependency-verification M1), but this build runs with " +
            "--dependency-verification=${dependencyVerificationMode.name.lowercase()}. Remove the option or the " +
            "property org.gradle.dependency.verification wherever it is set (command line, gradle.properties of " +
            "the project or of the Gradle user home, GRADLE_OPTS, JAVA_OPTS) and run again."
    )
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
