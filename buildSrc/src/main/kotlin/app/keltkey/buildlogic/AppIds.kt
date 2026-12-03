package app.keltkey.buildlogic

// The app id rules of app/build.gradle.kts (fork-ready-builds T4; post-build-signing M12, M13, T1).
// JDK and Kotlin stdlib only: the app's unit tests compile this file too (app/build.gradle.kts, sourceSets "test").
// The values are public, so messages may print them.

val APP_ID_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
const val APP_ID_RULE = "two or more segments, each starting with a letter, only letters, digits and _."
const val RESERVED_RULE = "may not start with localhost.; those are the app ids of key-less builds."

/** The release app id without a valid APPLICATION_ID; no release task packages it (post-build-signing M13). */
const val RELEASE_PLACEHOLDER = "localhost.keltkey.unset"

/** null, or why [value] cannot be APPLICATION_ID. Only `localhost.` is reserved (post-build-signing M13). */
fun appIdProblem(value: String): String? = when {
    !APP_ID_PATTERN.matches(value) -> "APPLICATION_ID $value is not an app id: $APP_ID_RULE"
    value.startsWith("localhost.") -> "APPLICATION_ID $RESERVED_RULE"
    else -> null
}

/** The same rules for a list folder's name: null, [APP_ID_RULE] or "it [RESERVED_RULE]". */
fun folderNameProblem(value: String): String? = when {
    !APP_ID_PATTERN.matches(value) -> APP_ID_RULE
    value.startsWith("localhost.") -> "it $RESERVED_RULE"
    else -> null
}

/**
 * The app id of a key-less build (fork-ready-builds M8; post-build-signing M12): `localhost.keltkey.pr‹n›.k‹khash7›`
 * when [prNumber] is not null (a GitHub Actions pull request), else `localhost.keltkey.k‹khash7›`.
 */
fun keyLessApplicationId(khash7: String, prNumber: String?): String =
    if (prNumber != null) "localhost.keltkey.pr$prNumber.k$khash7" else "localhost.keltkey.k$khash7"

/** The name of a key-less build: "‹product› PR #‹n›" or "‹product› ‹khash7›". */
fun keyLessAppName(productName: String, khash7: String, prNumber: String?): String =
    if (prNumber != null) "$productName PR #$prNumber" else "$productName $khash7"
