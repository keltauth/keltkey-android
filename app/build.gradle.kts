import app.keltkey.buildlogic.ArtifactFiles
import app.keltkey.buildlogic.LicenseFileException
import app.keltkey.buildlogic.isLicenseFile
import app.keltkey.buildlogic.isNoticeFile
import app.keltkey.buildlogic.originalLicenses
import app.keltkey.buildlogic.readArchiveEntries
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuildConfigField
import com.android.build.api.variant.ResValue
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.inject.Inject
import org.gradle.process.ExecOperations
import org.gradle.api.flow.BuildWorkResult
import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.services.ServiceReference
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.aboutlibraries.android)
}

// Optional dev signing key for dev builds (see TECHNICAL.md). All four variables or none.
// Error messages name missing variables only, never their values.
val devKeystore: Map<String, String?> = listOf(
    "KELTKEY_DEV_KEYSTORE_FILE",
    "KELTKEY_DEV_KEYSTORE_PASSWORD",
    "KELTKEY_DEV_KEY_ALIAS",
    "KELTKEY_DEV_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull?.takeIf(String::isNotBlank) }

val devKeystoreMissing = devKeystore.filterValues { it == null }.keys
if (devKeystoreMissing.isNotEmpty() && devKeystoreMissing.size < devKeystore.size) {
    throw GradleException(
        "Dev signing is partially configured. Missing environment variables: " +
            devKeystoreMissing.joinToString(", ") + ". Set all four KELTKEY_DEV_* variables or none.",
    )
}
val useDevKeystore = devKeystoreMissing.isEmpty()
// fork-ready-builds T1: the keystore's bytes are a declared configuration input, so a changed keystore reconfigures.
val devKeystoreBytes: ByteArray? = if (!useDevKeystore) null else {
    providers.fileContents(objects.fileProperty().fileValue(file(devKeystore.getValue("KELTKEY_DEV_KEYSTORE_FILE")!!)))
        .asBytes.orNull ?: throw GradleException("The file named by KELTKEY_DEV_KEYSTORE_FILE does not exist.")
}

// Developer variables (signed-build-policy M1, M9, M11): trimmed, blank = unset, otherwise as given. No validation.
fun buildVariable(name: String): String? =
    providers.environmentVariable(name).orNull?.trim()?.takeIf(String::isNotEmpty)

val developerName: String? = buildVariable("DEVELOPER_NAME")
val developerEmail: String? = buildVariable("DEVELOPER_EMAIL")
val developerMissing: List<String> =
    listOf("DEVELOPER_NAME" to developerName, "DEVELOPER_EMAIL" to developerEmail).filter { it.second == null }.map { it.first }

// signed-build-policy T16: one line naming the unset variables, never a value. Only the signature decides at run time
// whether the policy or the stub is shown, so the message claims neither.
if (developerMissing.isNotEmpty()) {
    val lacking = when {
        developerMissing.size == 2 -> "name and contact"
        developerName == null -> "name"
        else -> "contact"
    }
    val message = "Not set: " + developerMissing.joinToString(", ") + ". Where this build shows the privacy policy, " +
        "its developer sentence has no $lacking. A release build fails without both " +
        "(see TECHNICAL.md, Developer and signed builds)."
    if (developerMissing.size == 1 || useDevKeystore) logger.warn(message) else logger.lifecycle(message)
}

// The app id (fork-ready-builds M7, T4): no default; required and validated for an own key and for a release build.
// The value is public, so messages may print it.
val applicationIdVariable: String? = buildVariable("APPLICATION_ID")
val appIdPattern = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
val appIdRule = "two or more segments, each starting with a letter, only letters, digits and _."
val reservedRule = "may not start with localhost. or invalid.; those are the app ids of builds signed with the default debug key."
fun appIdProblem(value: String): String? = when {
    !appIdPattern.matches(value) -> "APPLICATION_ID $value is not an app id: $appIdRule"
    value.startsWith("localhost.") || value.startsWith("invalid.") -> "APPLICATION_ID $reservedRule"
    else -> null
}
// The same rules for a list folder's name (§4.6, T8).
fun folderNameProblem(value: String): String? = when {
    !appIdPattern.matches(value) -> appIdRule
    value.startsWith("localhost.") || value.startsWith("invalid.") -> "it $reservedRule"
    else -> null
}
val validApplicationId: String? = applicationIdVariable?.takeIf { appIdProblem(it) == null }

// The build switch (release-without-logging M1, M23, T1): on or off for dev and release builds alike; unset is on for
// dev builds, and a release build needs it (checkReleaseVariables). Any other value fails every build.
val loggingVariable: String? = buildVariable("LOGGING")
if (loggingVariable != null && loggingVariable != "on" && loggingVariable != "off") {
    throw GradleException("LOGGING must be on or off.")
}
val devLogging: Boolean = loggingVariable != "off"
val releaseLogging: Boolean = loggingVariable == "on"

// fork-ready-builds M7, T5; signed-build-policy M10; release-without-logging M23: a release build exists only for the
// Play upload, so it needs a valid APPLICATION_ID, both developer variables and LOGGING.
val checkReleaseVariables = tasks.register("checkReleaseVariables") {
    group = "verification"
    description = "Fails a release build without a valid APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL and LOGGING " +
        "(fork-ready-builds M7, T5; signed-build-policy M10; release-without-logging M23)."
    val missing = listOfNotNull("APPLICATION_ID".takeIf { applicationIdVariable == null }) + developerMissing +
        listOfNotNull("LOGGING".takeIf { loggingVariable == null })
    val invalid = applicationIdVariable?.let(::appIdProblem)
    doLast {
        if (missing.isNotEmpty() || invalid != null) {
            val problems = listOfNotNull(missing.takeIf { it.isNotEmpty() }?.let { "Not set: " + it.joinToString(", ") + "." }, invalid)
            throw GradleException(
                "A release build needs APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL and LOGGING. " + problems.joinToString(" ") +
                    " See TECHNICAL.md, Developer and signed builds.",
            )
        }
    }
}
tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach { dependsOn(checkReleaseVariables) }
tasks.named { it == "preReleaseBuild" }.configureEach { mustRunAfter(checkReleaseVariables) }

// The certificate lists (signed-build-policy M6, M8, T1, T2; fork-ready-builds M10, T8): one folder per app id under
// app/signing-certificates/, each with debug.txt and release.txt. Play Console format in the files, lowercase hex
// without colons in BuildConfig. Every folder is checked in every build; a broken one is a source error.
val playConsoleFingerprint = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){31}$")
fun certificateList(folder: String, type: String): List<String> {
    val path = "app/signing-certificates/$folder/$type.txt"
    val text = providers.fileContents(layout.projectDirectory.file("signing-certificates/$folder/$type.txt")).asText.orNull
        ?: throw GradleException("$path is missing.")
    val lines = mutableMapOf<String, Int>()                                  // fingerprint → first line number
    text.lines().forEachIndexed { index, raw ->
        val line = raw.trim()
        val number = index + 1
        if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
        if (!playConsoleFingerprint.matches(line)) {
            throw GradleException(
                "$path line $number is not a SHA-256 fingerprint in Play Console format (AA:BB:…, 32 bytes).",
            )
        }
        lines[line]?.let { throw GradleException("$path line $number repeats line $it.") }
        lines[line] = number
    }
    return lines.keys.toList()
}
// Folder name → (debug list, release list). A fingerprint may be in several folders; entries whose name starts with
// "." (such as .DS_Store) are skipped (fork-ready-builds §4.6).
val certificateEntries =
    (layout.projectDirectory.dir("signing-certificates").asFile.listFiles() ?: emptyArray()).filterNot { it.name.startsWith(".") }
val certificateLists: Map<String, Pair<List<String>, List<String>>> =
    certificateEntries.sortedBy { it.name }.associate { entry ->
        val folder = entry.name
        if (!entry.isDirectory) {
            throw GradleException("app/signing-certificates/$folder must be in a folder named after an app id.")
        }
        folderNameProblem(folder)?.let { throw GradleException("app/signing-certificates/$folder is not named after an app id: $it") }
        val debugList = certificateList(folder, "debug")
        val releaseList = certificateList(folder, "release")
        debugList.firstOrNull { it in releaseList }?.let {
            throw GradleException(
                "$it is on both the debug and the release list of app/signing-certificates/$folder; a certificate " +
                    "belongs to one build type (signed-build-policy M6).",
            )
        }
        folder to (debugList to releaseList)
    }
fun normalised(list: List<String>): String = list.joinToString(",") { it.replace(":", "").lowercase() }

// The signing certificate (fork-ready-builds §4.1, T1): read at configuration time from the build's keystore. The
// default debug keystore's file, password and alias come from AGP's own debug signing configuration, never from
// literals. Messages name the variable or "the default debug keystore", never a password.
fun certificateSha256(bytes: ByteArray, password: String, alias: String, keystore: String, aliasName: String): ByteArray {
    val store = listOf("PKCS12", "JKS").firstNotNullOfOrNull { type ->
        runCatching { KeyStore.getInstance(type).apply { load(ByteArrayInputStream(bytes), password.toCharArray()) } }.getOrNull()
    } ?: throw GradleException("$keystore cannot be loaded as a PKCS12 or JKS keystore with its password.")
    val certificate = store.getCertificate(alias) ?: throw GradleException("$keystore has no certificate for $aliasName.")
    return MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
}
// fork-ready-builds T3: the key hash, ‹khash7›.
fun khash7(sha256: ByteArray): String = sha256.joinToString("") { "%02x".format(it) }.take(7)
fun playConsoleFormat(sha256: ByteArray): String = sha256.joinToString(":") { "%02X".format(it) }

// The build kind (fork-ready-builds §4.2, T2), decided once, in the order of §4.2.
sealed interface BuildKind {
    object Pending : BuildKind                                    // key-less, debug.keystore missing (§4.5)
    data class KeyLess(val khash7: String) : BuildKind              // M8
    data class Listed(val applicationId: String) : BuildKind       // M9
}
val debugSigning = android.signingConfigs.getByName("debug")       // set before android {} (fork-ready-builds §4.8, fact 1)
val buildKind: BuildKind = if (!useDevKeystore) {
    val storeFile = debugSigning.storeFile ?: throw GradleException("AGP's debug signing configuration names no default debug keystore.")
    val bytes = providers.fileContents(objects.fileProperty().fileValue(storeFile)).asBytes.orNull
    if (bytes == null) {
        BuildKind.Pending
    } else {
        val password = debugSigning.storePassword ?: throw GradleException("The default debug keystore has no password in AGP's debug signing configuration.")
        val alias = debugSigning.keyAlias ?: throw GradleException("The default debug keystore has no key alias in AGP's debug signing configuration.")
        BuildKind.KeyLess(khash7(certificateSha256(bytes, password, alias, "The default debug keystore", "its key alias")))
    }
} else {
    val alias = devKeystore.getValue("KELTKEY_DEV_KEY_ALIAS")!!
    val sha256 = certificateSha256(
        devKeystoreBytes!!, devKeystore.getValue("KELTKEY_DEV_KEYSTORE_PASSWORD")!!, alias,
        "The keystore named by KELTKEY_DEV_KEYSTORE_FILE", "KELTKEY_DEV_KEY_ALIAS",
    )
    // M8: a keystore with the default key's alias (androiddebugkey, ignoring case) gives a key-less build of that key.
    if (debugSigning.keyAlias?.let { alias.equals(it, ignoreCase = true) } == true) {
        BuildKind.KeyLess(khash7(sha256))
    } else {
        val id = applicationIdVariable
            ?: throw GradleException("APPLICATION_ID is not set. A build signed with your own key needs it (see FORKING.md).")
        appIdProblem(id)?.let { throw GradleException(it) }
        val fingerprint = playConsoleFormat(sha256)
        if (fingerprint !in certificateLists[id]?.first.orEmpty()) {
            throw GradleException(
                "The signing certificate $fingerprint is not on app/signing-certificates/$id/debug.txt. " +
                    "Add this line there if this is your key (see FORKING.md).",
            )
        }
        BuildKind.Listed(id)
    }
}
if (buildKind !is BuildKind.Listed && applicationIdVariable != null) {
    logger.lifecycle("APPLICATION_ID is ignored by the debug build: it is signed with the default debug key (see FORKING.md).")
}

// The pull request number: validated in the build id below; with GITHUB_ACTIONS it names a key-less debug build (M8).
val githubActions: Boolean = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
val prNumber: String? = buildVariable("PR_NUMBER")

// The build id of the build line (signed-build-policy M19, T18, T19): empty outside GitHub Actions. The parts are
// validated by pattern, so they need no escaping; messages name the variable, never its value.
val buildId: String = if (!githubActions) {
    ""
} else {
    val repository = buildVariable("GITHUB_REPOSITORY")
    if (repository == null || !Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repository)) {
        throw GradleException("GITHUB_REPOSITORY is not <owner>/<repo>.")
    }
    val prHeadSha = buildVariable("PR_HEAD_SHA")
    if ((prNumber == null) != (prHeadSha == null)) throw GradleException("PR_NUMBER and PR_HEAD_SHA must be set together.")
    fun commit(name: String): String {
        val value = buildVariable(name)
        if (value == null || !Regex("^[0-9a-f]{40}$").matches(value)) {
            throw GradleException("$name is not a 40-character commit id.")
        }
        return value.take(7)
    }
    if (prNumber != null) {
        if (!Regex("^[1-9][0-9]*$").matches(prNumber)) throw GradleException("PR_NUMBER is not a pull request number.")
        "$repository#$prNumber (${commit("PR_HEAD_SHA")})"
    } else {
        "$repository@${commit("GITHUB_SHA")}"
    }
}

// signed-build-policy T4: every character safe in a Java string literal. \n and \r must not become \u000a / \u000d,
// which javac turns into line terminators before it parses the literal (JLS §3.3).
fun javaString(value: String): String = buildString {
    append('"')
    for (c in value) when (c) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        in ' '..'~' -> append(c)
        else -> append("\\u%04x".format(c.code))
    }
    append('"')
}

// The product name is defined once, in values/strings.xml; app_name derives from it (setup-settings-info-tabs M20, T14).
val productName: String = providers
    .fileContents(layout.projectDirectory.file("src/main/res/values/strings.xml")).asText.get()
    .let { Regex("""<string name="product_name" translatable="false">([A-Za-z0-9 ]+)</string>""").find(it)?.groupValues?.get(1) }
    ?: throw GradleException("values/strings.xml needs <string name=\"product_name\" translatable=\"false\"> with letters, digits and spaces only.")

android {
    namespace = "app.keltkey"
    // API 37.1 (platforms;android-37.1): Compose 1.13 requires compiling against 37.1 or later. targetSdk stays 37.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // release-without-logging T16: unit tests run on the dev build type (AGP creates them only for testBuildType).
    testBuildType = "dev"

    defaultConfig {
        // fork-ready-builds M7, T5: the release app id; without a valid APPLICATION_ID a placeholder that no release
        // task packages (checkReleaseVariables fails first). Dev ids are set per variant below (T6).
        applicationId = validApplicationId ?: "invalid.keltkey.unset"
        minSdk = 34
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.0"
        // signed-build-policy M1, M19, T3: empty when unset or local.
        buildConfigField("String", "DEVELOPER_NAME", javaString(developerName ?: ""))
        buildConfigField("String", "DEVELOPER_EMAIL", javaString(developerEmail ?: ""))
        buildConfigField("String", "BUILD_ID", javaString(buildId))
    }

    signingConfigs {
        if (useDevKeystore) {
            create("dev") {
                storeFile = file(devKeystore.getValue("KELTKEY_DEV_KEYSTORE_FILE")!!)
                storePassword = devKeystore.getValue("KELTKEY_DEV_KEYSTORE_PASSWORD")
                keyAlias = devKeystore.getValue("KELTKEY_DEV_KEY_ALIAS")
                keyPassword = devKeystore.getValue("KELTKEY_DEV_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // release-without-logging M21, T16: the dev build type replaces AGP's debug variant, which is disabled below.
        // initWith keeps the default debug signing key as the key-less fallback.
        create("dev") {
            initWith(getByName("debug"))
            signingConfigs.findByName("dev")?.let { signingConfig = it }
            // Pseudolocales for layout/i18n testing: en-XA (accented, expanded text) and
            // ar-XB (RTL, mirrored text), generated for dev builds only. Both are selectable as
            // system language under Developer options; ar-XB also per app in the per-app language
            // picker (it is listed in res/xml/locales_config.xml).
            isPseudoLocalesEnabled = true
            // release-without-logging M22: since AGP 8.4 R8 only shrinks a debuggable build, so the dev build without
            // logging is not debuggable and uses R8 with the rules of a release build without logging.
            isDebuggable = devLogging
            isMinifyEnabled = !devLogging
            if (!devLogging) {
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-no-logging.pro")
            }
        }
        release {
            // release-without-logging M2, T3: R8 for release builds (and the dev build without logging, M22), without
            // obfuscation and resource shrinking;
            // a release build without logging also removes every android.util.Log call (proguard-no-logging.pro).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (!releaseLogging) proguardFiles("proguard-no-logging.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        resValues = true
        // BuildConfig.DEBUG guards the self-test fault switch (strongbox-self-test T16), and carries the developer, the
        // build id and the certificate lists (signed-build-policy T3), the key hash (fork-ready-builds T10) and
        // whether the build writes log messages (release-without-logging T2).
        buildConfig = true
    }

    // OkHttp's copy of the Public Suffix List (MPL-2.0) is not shipped: KeltKey uses no OkHttp feature that reads it
    // (cookies, HttpUrl.topPrivateDomain). checkDevAssets and checkReleaseAssets fail the build if it is packaged.
    androidResources {
        ignoreAssetsPatterns += "!PublicSuffixDatabase.list"
    }

    // The JDK-only license-file logic of CollectLicenseTexts (buildSrc) is unit-tested with the app's tests.
    sourceSets {
        getByName("test") {
            kotlin.directories.add(rootProject.file("buildSrc/src/main/kotlin").path)
        }
    }
}

// Per-variant values (fork-ready-builds §4.4, T6, T10): the dev values depend on the signing certificate. The
// commit hash goes only into BUILD_ID, never into the app id (M8).
val releaseCertificates: String = validApplicationId?.let { certificateLists[it]?.second }?.let(::normalised) ?: ""
// release-without-logging M21, T16: AGP's debug variant is replaced by the dev build type.
androidComponents.beforeVariants(androidComponents.selector().withBuildType("debug")) { it.enable = false }
androidComponents.onVariants { variant ->
    var appName = productName
    var policyCertificates = ""
    var signingKeyId = ""
    if (variant.buildType == "dev") {
        when (val kind = buildKind) {
            is BuildKind.KeyLess -> {
                signingKeyId = kind.khash7
                if (githubActions && prNumber != null) {
                    variant.applicationId.set("invalid.keltkey.pr$prNumber.k${kind.khash7}")
                    appName = "$productName PR #$prNumber"
                } else {
                    variant.applicationId.set("localhost.keltkey.k${kind.khash7}")
                    appName = "$productName ${kind.khash7}"
                }
            }
            BuildKind.Pending -> variant.applicationId.set("localhost.keltkey.pending")
            is BuildKind.Listed -> {
                variant.applicationId.set("${kind.applicationId}.dev")
                appName = "$productName Dev"                          // release-without-logging M17
                // Only the debug list (signed-build-policy M6, T3).
                policyCertificates = normalised(certificateLists.getValue(kind.applicationId).first)
            }
        }
    } else {
        // Only the release list (signed-build-policy M6, M7, T3), of APPLICATION_ID's folder.
        policyCertificates = releaseCertificates
    }
    variant.resValues.put(variant.makeResValueKey("string", "app_name"), ResValue(appName, null))
    variant.buildConfigFields?.put("POLICY_CERTIFICATES", BuildConfigField("String", javaString(policyCertificates), null))
    variant.buildConfigFields?.put("SIGNING_KEY_ID", BuildConfigField("String", javaString(signingKeyId), null))
    // release-without-logging T2: whether this dev or release build writes log messages (T1).
    val logging = if (variant.buildType == "dev") devLogging else releaseLogging
    variant.buildConfigFields?.put("LOGGING", BuildConfigField("boolean", logging.toString(), null))
    // release-without-logging M27, T17: ‹application id›-logging.apk or ‹application id›-nolog.apk.
    if (variant.buildType == "dev") {
        variant.outputs.forEach { output ->
            output.outputFileName.set(variant.applicationId.map { id -> id + if (devLogging) "-logging.apk" else "-nolog.apk" })
        }
    }
}

// The first run (fork-ready-builds M11, T7, §4.5): without debug.keystore only AGP's signing validation runs and
// creates it, then the build stops. Gradle never creates or writes a keystore itself.
val pending = buildKind is BuildKind.Pending
val requestedTasks: List<String> = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
val onlyPrepare = requestedTasks == listOf("prepareDebugKeystore")
tasks.register("prepareDebugKeystore") {
    group = "build setup"
    description = "Creates the default debug keystore through AGP's signing validation (fork-ready-builds M11)."
    dependsOn("validateSigningDev")
}
// It depends on validateSigningDev, so the keystore is also created when the requested task does not package.
val stopAfterKeystore = tasks.register("stopAfterKeystore") {
    dependsOn("validateSigningDev")
    enabled = pending && !onlyPrepare
    doLast {
        throw GradleException(
            "Created the default debug keystore. Run the build again; it now gets its app id from this key. " +
                "(Or run ./gradlew prepareDebugKeystore first.)",
        )
    }
}
if (pending) {
    val allowed = setOf("validateSigningDev", "prepareDebugKeystore", "stopAfterKeystore")
    tasks.configureEach {
        // Every other task, not only the literally requested ones, so an abbreviated name (./gradlew aD) stops too.
        if (name !in allowed) {
            enabled = false
            finalizedBy(stopAfterKeystore)
        }
    }
}

// The warning (fork-ready-builds M12, T9, §4.7): a build service records that packageDev ran; a dataflow action
// prints the warning once the build has succeeded, directly before Gradle's BUILD SUCCESSFUL line.
abstract class KeyLessPackaged : BuildService<BuildServiceParameters.None> {
    @Volatile var packaged: Boolean = false
}
val keyLessPackaged = gradle.sharedServices.registerIfAbsent("keyLessPackaged", KeyLessPackaged::class.java) {}
tasks.named { it == "packageDev" }.configureEach {
    val flag = keyLessPackaged
    usesService(flag)
    doLast { flag.get().packaged = true }
}

abstract class KeyLessWarning : FlowAction<KeyLessWarning.Parameters> {
    interface Parameters : FlowParameters {
        @get:ServiceReference("keyLessPackaged") val flag: Property<KeyLessPackaged>
        @get:Input val keyLess: Property<Boolean>
        @get:Input val result: Property<BuildWorkResult>
    }

    override fun execute(parameters: Parameters) {
        if (parameters.keyLess.get() && parameters.flag.get().packaged && !parameters.result.get().failure.isPresent) {
            Logging.getLogger(KeyLessWarning::class.java).warn(WARNING.joinToString("\n"))
        }
    }

    private companion object {
        val WARNING = listOf(
            "==============================================================================",
            "==  WARNING: This APK is signed with a debug key of this build environment. ==",
            "==  Use it in an emulator only, never on a real phone. The key can change,  ==",
            "==  for example on another computer. Later builds then install as a new     ==",
            "==  app, and this one can never be updated again; uninstalling it           ==",
            "==  deletes all its passkeys and codes for good.                            ==",
            "==============================================================================",
        )
    }
}

abstract class KeyLessWarningPlugin @Inject constructor(
    private val flowScope: FlowScope,
    private val flowProviders: FlowProviders,
) : Plugin<Project> {
    override fun apply(project: Project) {
        val keyLess = project.extensions.extraProperties.get("keltkeyKeyLess") as Boolean
        flowScope.always(KeyLessWarning::class.java) {
            parameters.keyLess.set(keyLess)
            parameters.result.set(flowProviders.buildWorkResult)
        }
    }
}
extra["keltkeyKeyLess"] = buildKind is BuildKind.KeyLess
apply<KeyLessWarningPlugin>()

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// The open-source license list (setup-settings-info-tabs M27, T17): generated at build time; no AboutLibraries runtime library.
aboutLibraries {
    offlineMode = true                    // no download during the build; the texts are in aboutlibraries/licenses
    collect {
        configPath = file("aboutlibraries")
        includePlatform = false           // BOMs are not shipped code
    }
    export {
        excludeFields.addAll("description", "website", "developers", "organization", "scm", "funding")
    }
}

/**
 * LICENSE, the NOTICE files and the original license files of a variant's runtime artifacts, as raw resources
 * (setup-settings-info-tabs M27, T18, T21):
 * - `raw/keltkey_license.txt`, a byte-for-byte copy of the repository's LICENSE;
 * - `raw/third_party_notices.json` with the contents of every NOTICE file (Apache License 2.0 §4(d)) in each `.jar`,
 *   in each `.aar` and in every `.jar` inside an `.aar`; AboutLibraries collects no NOTICE files (§9.3);
 * - `raw/third_party_licenses.json`, `{"licenses": [{"uniqueId", "licenseId", "artifact", "path", "content"}]}`: for
 *   every part of the variant's `aboutlibraries.json` that names a license with its own copyright line (MIT and the
 *   BSD licenses), the original license file(s) with that license's text from the part's artifact, byte for byte,
 *   keyed by the part's uniqueId and the license id, sorted by uniqueId, licenseId, artifact and path.
 * The build fails when such a part's artifact has no such file, since a generic text would lack the part's copyright
 * line. The one exemption is libyuv's BSD-3-Clause in camera-core, whose artifact has no libyuv license file
 * (EXEMPT_FROM_ORIGINAL_FILE in buildSrc). An artifact that cannot be read fails the build, because a list without an
 * existing NOTICE or license file would break the license. The file logic is in buildSrc/…/LicenseFiles.kt.
 */
abstract class CollectLicenseTexts : DefaultTask() {
    @get:Input abstract val artifactIds: ListProperty<String>               // "group:name:version", in the order of artifactFiles
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val artifactFiles: ConfigurableFileCollection
    // The same files as a list, paired by index with artifactIds; the file collection above drops duplicates.
    @get:Internal abstract val artifactList: ListProperty<File>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val keltKeyLicense: RegularFileProperty
    // The variant's generated aboutlibraries.json (T17): the license ids each part names.
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val libraryDefinitions: RegularFileProperty
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun collect() {
        val ids = artifactIds.get()
        val files = artifactList.get()
        if (ids.size != files.size) throw GradleException("$name: ${ids.size} artifact ids for ${files.size} artifact files")
        val raw = outputDirectory.get().asFile.resolve("raw")
        outputDirectory.get().asFile.deleteRecursively()
        raw.mkdirs()
        keltKeyLicense.get().asFile.copyTo(raw.resolve("keltkey_license.txt"))

        val notices = mutableListOf<Map<String, String>>()
        val artifacts = mutableListOf<ArtifactFiles>()
        ids.zip(files).distinct().forEach { (id, file) ->
            val uniqueId = id.substringBeforeLast(':')
            val version = id.substringAfterLast(':')
            val entries = try {
                readArchiveEntries(file) { isNoticeFile(it) || isLicenseFile(it) }
            } catch (e: ZipException) {
                throw GradleException("$name: cannot read $id for NOTICE and license files", e)
            } catch (e: IOException) {
                throw GradleException("$name: cannot read $id for NOTICE and license files", e)
            }
            if (entries == null) {
                logger.info("$name: skipping ${file.name} of $id, neither a jar nor an aar")
                return@forEach
            }
            entries.filter { isNoticeFile(it.path) }.forEach {
                notices += mapOf("uniqueId" to uniqueId, "version" to version, "path" to it.path, "content" to it.bytes.toString(Charsets.UTF_8))
            }
            artifacts += ArtifactFiles(uniqueId, version, entries)
        }
        val sorted = notices.sortedWith(compareBy({ it.getValue("uniqueId") }, { it.getValue("path") }))
        raw.resolve("third_party_notices.json").writeText(JsonOutput.toJson(mapOf("notices" to sorted)), Charsets.UTF_8)

        val libraries = (JsonSlurper().parse(libraryDefinitions.get().asFile, "UTF-8") as Map<*, *>)["libraries"] as List<*>
        val parts = libraries.associate { library ->
            library as Map<*, *>
            library["uniqueId"] as String to ((library["licenses"] as List<*>?)?.map { it as String } ?: emptyList())
        }
        val originals = try {
            originalLicenses(parts, artifacts)
        } catch (e: LicenseFileException) {
            throw GradleException("$name: ${e.message}")
        }
        val licenses = originals.map {
            mapOf("uniqueId" to it.uniqueId, "licenseId" to it.licenseId, "artifact" to it.artifact, "path" to it.path, "content" to it.content)
        }
        raw.resolve("third_party_licenses.json").writeText(JsonOutput.toJson(mapOf("licenses" to licenses)), Charsets.UTF_8)
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val task = tasks.register<CollectLicenseTexts>("collect${name}LicenseTexts") {
            val artifacts = variant.runtimeConfiguration.incoming.artifacts.resolvedArtifacts
            artifactIds.set(artifacts.map { all -> all.map { it.id.componentIdentifier.displayName } })
            artifactList.set(artifacts.map { all -> all.map { it.file } })
            artifactFiles.from(artifactList)
            keltKeyLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
            libraryDefinitions.set(layout.buildDirectory.file("generated/aboutLibraries/${variant.name}/res/raw/aboutlibraries.json"))
            dependsOn("prepareLibraryDefinitions$name")
            outputDirectory.set(layout.buildDirectory.dir("generated/licenseTexts/${variant.name}/res"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, CollectLicenseTexts::outputDirectory)
    }
}

/**
 * The code scan (release-without-logging M3, M22, T5): runs `dexdump -d` over every `classes*.dex` of a build's APKs
 * and, if set, of its bundle, and fails on any invoke of an `android.util.Log` method other than `getStackTraceString`.
 * Two instances: `checkReleaseNoLogging` (release APK and bundle) and `checkDevNoLogging` (dev APK).
 */
abstract class CheckReleaseNoLogging @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val apkDirectory: DirectoryProperty
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val bundle: RegularFileProperty
    @get:Input abstract val buildName: Property<String>                    // "release build" or "dev build"
    @get:Input abstract val dexdump: Property<String>
    @get:Internal abstract val workDirectory: DirectoryProperty
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction
    fun scan() {
        val work = workDirectory.get().asFile
        work.deleteRecursively()
        work.mkdirs()
        val dexFiles = mutableListOf<File>()
        fun unpack(archive: File, prefix: String) = ZipFile(archive).use { zip ->
            zip.entries().asSequence().filter { it.name.startsWith(prefix) && DEX_NAME.matches(it.name.removePrefix(prefix)) }
                .forEach { entry ->
                    val target = work.resolve("${archive.name}/${entry.name}")
                    target.parentFile.mkdirs()
                    zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
                    dexFiles += target
                }
        }
        val apks = apkDirectory.get().asFile.listFiles { f -> f.extension == "apk" }.orEmpty().sortedBy { it.name }
        if (apks.isEmpty()) throw GradleException("$name: no APK in ${apkDirectory.get().asFile}")
        apks.forEach { unpack(it, "") }
        if (bundle.isPresent) unpack(bundle.get().asFile, "base/dex/")
        if (dexFiles.isEmpty()) throw GradleException("$name: no classes*.dex in the ${buildName.get()} APK or bundle")

        val hits = mutableListOf<String>()
        dexFiles.forEach { dex ->
            val dump = File(dex.path + ".txt")
            dump.outputStream().use { out ->
                exec.exec {
                    commandLine(dexdump.get(), "-d", dex.absolutePath)
                    standardOutput = out
                }
            }
            var method = "?"
            dump.useLines { lines ->
                lines.forEach { line ->
                    METHOD_HEADER.find(line)?.let { method = it.groupValues[1] }
                    LOG_INVOKE.find(line)?.let { if (it.groupValues[1] != "getStackTraceString") hits += "$method (Log.${it.groupValues[1]})" }
                }
            }
        }
        val reportFile = report.get().asFile
        reportFile.parentFile.mkdirs()
        reportFile.writeText(
            "${dexFiles.size} dex files scanned, ${hits.size} android.util.Log calls found\n" + hits.joinToString("") { "$it\n" },
        )
        if (hits.isNotEmpty()) {
            throw GradleException(
                "android.util.Log is still called in a ${buildName.get()} without logging: ${hits.first()} " +
                    "(${hits.size - 1} more). See release-without-logging M2.",
            )
        }
    }

    private companion object {
        val DEX_NAME = Regex("classes[0-9]*\\.dex")
        val METHOD_HEADER = Regex("\\|\\[[0-9a-f]+\\] ([^:]+):\\(")
        val LOG_INVOKE = Regex("invoke-[a-z/-]+ \\{[^}]*\\}, Landroid/util/Log;\\.([A-Za-z]+):")
    }
}

// The dexdump of the build-tools AGP uses (design §4.3; 36.0.0 for AGP 9.4.1).
val dexdumpPath: Provider<String> = androidComponents.sdkComponents.sdkDirectory
    .map { it.file("build-tools/${android.buildToolsVersion}/dexdump").asFile.absolutePath }
val checkReleaseNoLogging = tasks.register<CheckReleaseNoLogging>("checkReleaseNoLogging") {
    group = "verification"
    description = "Fails when a release build without logging still calls android.util.Log (release-without-logging M3, T5)."
    buildName.set("release build")
    dexdump.set(dexdumpPath)
    workDirectory.set(layout.buildDirectory.dir("intermediates/checkReleaseNoLogging"))
    report.set(layout.buildDirectory.file("reports/checkReleaseNoLogging.txt"))
}
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    checkReleaseNoLogging.configure {
        apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
        bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
    }
}
// A diagnostic build (LOGGING=on) keeps its log calls and skips the scan (M4).
if (!releaseLogging) {
    tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach { dependsOn(checkReleaseNoLogging) }
}
val checkDevNoLogging = tasks.register<CheckReleaseNoLogging>("checkDevNoLogging") {
    group = "verification"
    description = "Fails when a dev build without logging still calls android.util.Log (release-without-logging M22, T5)."
    buildName.set("dev build")
    dexdump.set(dexdumpPath)
    workDirectory.set(layout.buildDirectory.dir("intermediates/checkDevNoLogging"))
    report.set(layout.buildDirectory.file("reports/checkDevNoLogging.txt"))
}
androidComponents.onVariants(androidComponents.selector().withBuildType("dev")) { variant ->
    checkDevNoLogging.configure { apkDirectory.set(variant.artifacts.get(SingleArtifact.APK)) }
}
// The dev build with logging is not minified and keeps its log calls; only the one without logging is scanned (M22).
if (!devLogging) {
    tasks.named { it == "assembleDev" }.configureEach { dependsOn(checkDevNoLogging) }
}

/**
 * The asset check: fails when a build's APKs or bundle contain OkHttp's copy of the Public Suffix List, which
 * `androidResources.ignoreAssetsPatterns` leaves out. Two instances: `checkReleaseAssets` (release APK and bundle) and
 * `checkDevAssets` (dev APK). Unlike the log scan, both run for every LOGGING value.
 */
abstract class CheckNoPublicSuffixAsset : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val apkDirectory: DirectoryProperty
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val bundle: RegularFileProperty
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val apks = apkDirectory.get().asFile.listFiles { f -> f.extension == "apk" }.orEmpty().sortedBy { it.name }
        if (apks.isEmpty()) throw GradleException("$name: no APK in ${apkDirectory.get().asFile}")
        val archives = apks.map { it to ASSET } + listOfNotNull(bundle.orNull?.asFile?.let { it to "base/$ASSET" })
        archives.forEach { (archive, entry) ->
            if (ZipFile(archive).use { it.getEntry(entry) != null }) {
                throw GradleException("${archive.name} contains $entry: OkHttp's Public Suffix List must not be packaged.")
            }
        }
        val reportFile = report.get().asFile
        reportFile.parentFile.mkdirs()
        reportFile.writeText("${archives.size} archives checked, none contains $ASSET\n")
    }

    private companion object {
        const val ASSET = "assets/PublicSuffixDatabase.list"
    }
}

val checkReleaseAssets = tasks.register<CheckNoPublicSuffixAsset>("checkReleaseAssets") {
    group = "verification"
    description = "Fails when the release APK or bundle contains OkHttp's Public Suffix List."
    report.set(layout.buildDirectory.file("reports/checkReleaseAssets.txt"))
}
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    checkReleaseAssets.configure {
        apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
        bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
    }
}
tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach { dependsOn(checkReleaseAssets) }
val checkDevAssets = tasks.register<CheckNoPublicSuffixAsset>("checkDevAssets") {
    group = "verification"
    description = "Fails when the dev APK contains OkHttp's Public Suffix List."
    report.set(layout.buildDirectory.file("reports/checkDevAssets.txt"))
}
androidComponents.onVariants(androidComponents.selector().withBuildType("dev")) { variant ->
    checkDevAssets.configure { apkDirectory.set(variant.artifacts.get(SingleArtifact.APK)) }
}
tasks.named { it == "assembleDev" }.configureEach { dependsOn(checkDevAssets) }

// Unit tests and lint run only on the dev build with logging (release-without-logging M24, T18, T19): with LOGGING=off
// they fail at once, under AGP's names and under the aliases used in CI and the docs.
val checkDevTestLogging = tasks.register("checkDevTestLogging") {
    group = "verification"
    description = "Fails unit tests and lint with LOGGING=off (release-without-logging M24, T18)."
    val off = loggingVariable == "off"
    doLast {
        if (off) throw GradleException("Unit tests and lint run only on the dev build with logging; run them with LOGGING unset or on.")
    }
}
tasks.register("testDevDebugUnitTest") {
    group = "verification"
    description = "Runs the unit tests of the dev build with logging (release-without-logging M24)."
    dependsOn("testDevUnitTest")
}
tasks.register("lintDevDebug") {
    group = "verification"
    description = "Runs lint on the dev build with logging (release-without-logging M24)."
    dependsOn("lintDev")
}
val guardedChecks = setOf(
    "testDevUnitTest", "testDevDebugUnitTest", "lintDev", "lintDevDebug", "lintAnalyzeDev", "lintAnalyzeDevUnitTest",
    "lintAnalyzeDevAndroidTest", "lintReportDev", "lintFixDev", "preDevUnitTestBuild",
)
tasks.named { it in guardedChecks }.configureEach { dependsOn(checkDevTestLogging) }
// AGP adds lint vital to the assemble chain of a non-debuggable build; the dev build without logging runs no lint (T19).
if (!devLogging) {
    tasks.named { (it.startsWith("lintVital") && it.endsWith("Dev")) || it == "generateDevLintVitalReportModel" }
        .configureEach { enabled = false }
}

// TranslationCatalogTest reads the i18n catalog, the registry and the string resources; declare them
// so that a change to any of them re-runs the unit tests (.kiro/steering/keltkey-i18n.md).
val i18nFiles = files(
    rootProject.file("i18n/TRANSLATION_KEYS.md"),
    rootProject.file("i18n/LANGUAGES.md"),
    fileTree("src/main/res") { include("values*/strings.xml", "xml/locales_config.xml") },
)
// LicenseDataTest checks the release variant's generated license data (setup-settings-info-tabs T20, §9.3).
val aboutLibrariesJson = layout.buildDirectory.file("generated/aboutLibraries/release/res/raw/aboutlibraries.json")
val licenseTextsDir = layout.buildDirectory.dir("generated/licenseTexts/release/res/raw")
tasks.withType<Test>().configureEach {
    inputs.files(i18nFiles).withPropertyName("i18nFiles").withPathSensitivity(PathSensitivity.RELATIVE)
    // PublicSuffixListTest and CallerVerifierTest read the bundled list; an update re-runs them.
    inputs.file("src/main/res/raw/public_suffix_list.dat").withPropertyName("publicSuffixList").withPathSensitivity(PathSensitivity.RELATIVE)
    dependsOn("prepareLibraryDefinitionsRelease", "collectReleaseLicenseTexts")
    systemProperty("keltkey.aboutLibrariesJson", aboutLibrariesJson.get().asFile.absolutePath)
    systemProperty("keltkey.licenseTextsDir", licenseTextsDir.get().asFile.absolutePath)
    inputs.files(
        aboutLibrariesJson,
        licenseTextsDir,
        file("aboutlibraries/licenses"),
        rootProject.file("gradle/libs.versions.toml"),
        file("build.gradle.kts"),
    ).withPropertyName("licenseData").withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.kotlinx.coroutines.android)
    // QR scanning (totp-codes T1, T2): CameraX and ZXing core only, no ML Kit or Play services scanner.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.compose)
    implementation(libs.zxing.core)
    // HTTPS downloads with a checking Dns: site icons, code pictures, assetlinks.json.
    implementation(libs.okhttp)
    "devImplementation"(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.okhttp.mockwebserver3)
    testImplementation(libs.okhttp.tls)
}
