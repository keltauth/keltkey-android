package app.keltkey.buildlogic

// The release version rules of app/build.gradle.kts (play-release-build M5, T6).
// JDK and Kotlin stdlib only: the app's unit tests compile this file too (app/build.gradle.kts, sourceSets "test").
// They know nothing of the tag scheme: the workflow's version.py owns it, and a local release build may use any valid
// version.

/** Google Play's highest versionCode. */
const val MAX_VERSION_CODE = 2_100_000_000

private val VERSION_CODE_PATTERN = Regex("^[1-9][0-9]{0,9}$")
private val VERSION_NAME_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,49}$")

/** null, or "RELEASE_VERSION_CODE ‹value› is not a versionCode: a whole number from 1 to 2100000000, without leading zeros." */
fun releaseVersionCodeProblem(value: String): String? =
    if (VERSION_CODE_PATTERN.matches(value) && value.toLong() <= MAX_VERSION_CODE) {
        null
    } else {
        "RELEASE_VERSION_CODE $value is not a versionCode: a whole number from 1 to 2100000000, without leading zeros."
    }

/** null, or "RELEASE_VERSION_NAME ‹value› is not a version name: 1 to 50 letters, digits, ., _ and -, starting with a letter or digit." */
fun releaseVersionNameProblem(value: String): String? =
    if (VERSION_NAME_PATTERN.matches(value)) {
        null
    } else {
        "RELEASE_VERSION_NAME $value is not a version name: 1 to 50 letters, digits, ., _ and -, starting with a letter or digit."
    }
