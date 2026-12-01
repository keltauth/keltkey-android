import org.gradle.api.artifacts.verification.DependencyVerificationMode

// Each group comes from one repository (dependency-verification M6). A new group that exists only on Google Maven (such
// as com.google.android.material) needs a line in both google() filters, here and in the settings.gradle.kts of
// tools/test-apps/probe and tools/test-apps/slot-occupier (M8, M20).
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

// Dependency verification is strict in every build: on the command line, in Android Studio and in CI
// (dependency-verification M1, M21, T18). Gradle's effective mode covers every way of setting it.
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
}

rootProject.name = "KeltKey"
include(":app")
