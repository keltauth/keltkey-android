import groovy.json.JsonOutput
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.aboutlibraries.android)
}

// Optional dev signing key for debug builds (see TECHNICAL.md). All four variables or none.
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
if (useDevKeystore && !file(devKeystore.getValue("KELTKEY_DEV_KEYSTORE_FILE")!!).exists()) {
    throw GradleException("The file named by KELTKEY_DEV_KEYSTORE_FILE does not exist.")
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

// signed-build-policy M10, T5: a release build exists only for the Play upload, so it needs both developer variables.
val checkReleaseDeveloper = tasks.register("checkReleaseDeveloper") {
    group = "verification"
    description = "Fails a release build without DEVELOPER_NAME and DEVELOPER_EMAIL (signed-build-policy M10)."
    val missing = developerMissing
    doLast {
        if (missing.isNotEmpty()) {
            throw GradleException(
                "A release build needs DEVELOPER_NAME and DEVELOPER_EMAIL. Not set: " + missing.joinToString(", ") +
                    ". See TECHNICAL.md, Developer and signed builds.",
            )
        }
    }
}
tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach { dependsOn(checkReleaseDeveloper) }
tasks.named { it == "preReleaseBuild" }.configureEach { mustRunAfter(checkReleaseDeveloper) }

// The certificate lists (signed-build-policy M6, M8, T1, T2): Play Console format in the files, lowercase hex without
// colons in BuildConfig. A broken list is a source error and fails every build.
val playConsoleFingerprint = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){31}$")
fun certificateList(type: String): List<String> {
    val path = "app/signing-certificates/$type.txt"
    val text = providers.fileContents(layout.projectDirectory.file("signing-certificates/$type.txt")).asText.orNull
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
val debugList: List<String> = certificateList("debug")
val releaseList: List<String> = certificateList("release")
debugList.firstOrNull { it in releaseList }?.let {
    throw GradleException(
        "$it is on both the debug and the release list; a certificate belongs to one build type (signed-build-policy M6).",
    )
}
val debugCertificates: List<String> = debugList.map { it.replace(":", "").lowercase() }
val releaseCertificates: List<String> = releaseList.map { it.replace(":", "").lowercase() }

// The build id of the build line (signed-build-policy M19, T18, T19): empty outside GitHub Actions. The parts are
// validated by pattern, so they need no escaping; messages name the variable, never its value.
val buildId: String = if (providers.environmentVariable("GITHUB_ACTIONS").orNull != "true") {
    ""
} else {
    val repository = buildVariable("GITHUB_REPOSITORY")
    if (repository == null || !Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repository)) {
        throw GradleException("GITHUB_REPOSITORY is not <owner>/<repo>.")
    }
    val prNumber = buildVariable("PR_NUMBER")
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
    compileSdk = 37

    defaultConfig {
        applicationId = "app.keltkey"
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
        debug {
            applicationIdSuffix = ".dev"
            resValue("string", "app_name", "$productName Beta")
            signingConfigs.findByName("dev")?.let { signingConfig = it }
            // Only the debug list (signed-build-policy M6, T3).
            buildConfigField("String", "POLICY_CERTIFICATES", javaString(debugCertificates.joinToString(",")))
            // Pseudolocales for layout/i18n testing: en-XA (accented, expanded text) and
            // ar-XB (RTL, mirrored text), generated for debug builds only. Both are selectable as
            // system language under Developer options; ar-XB also per app in the per-app language
            // picker (it is listed in res/xml/locales_config.xml).
            isPseudoLocalesEnabled = true
        }
        release {
            resValue("string", "app_name", productName)
            // Only the release list (signed-build-policy M6, M7, T3).
            buildConfigField("String", "POLICY_CERTIFICATES", javaString(releaseCertificates.joinToString(",")))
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
        // build id and the certificate lists (signed-build-policy T3).
        buildConfig = true
    }
}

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
 * LICENSE and the NOTICE files of a variant's runtime artifacts, as raw resources (setup-settings-info-tabs M27, T18):
 * `raw/keltkey_license.txt`, a byte-for-byte copy of the repository's LICENSE, and `raw/third_party_notices.json`
 * with the contents of every NOTICE file (Apache License 2.0 §4(d)) in each `.jar`, in each `.aar` and in every
 * `.jar` inside an `.aar`. AboutLibraries collects no NOTICE files (§9.3). An artifact that cannot be read fails the
 * build, because a list without an existing NOTICE file would break §4(d).
 */
abstract class CollectLicenseTexts : DefaultTask() {
    @get:Input abstract val artifactIds: ListProperty<String>               // "group:name:version", in the order of artifactFiles
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val artifactFiles: ConfigurableFileCollection
    // The same files as a list, paired by index with artifactIds; the file collection above drops duplicates.
    @get:Internal abstract val artifactList: ListProperty<File>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val keltKeyLicense: RegularFileProperty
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
        ids.zip(files).distinct().forEach { (id, file) ->
            val uniqueId = id.substringBeforeLast(':')
            val version = id.substringAfterLast(':')
            fun add(path: String, bytes: ByteArray) {
                notices += mapOf("uniqueId" to uniqueId, "version" to version, "path" to path, "content" to bytes.toString(Charsets.UTF_8))
            }
            try {
                when (file.extension) {
                    "jar" -> ZipFile(file).use { zip ->
                        zip.entries().asSequence().filter { isNotice(it.name) }.forEach { add(it.name, zip.getInputStream(it).readBytes()) }
                    }
                    "aar" -> ZipFile(file).use { zip ->
                        zip.entries().asSequence().forEach { entry ->
                            if (isNotice(entry.name)) add(entry.name, zip.getInputStream(entry).readBytes())
                            if (!entry.isDirectory && entry.name.endsWith(".jar")) {
                                ZipInputStream(zip.getInputStream(entry)).use { nested ->
                                    generateSequence { nested.nextEntry }.filter { isNotice(it.name) }
                                        .forEach { add("${entry.name}!/${it.name}", nested.readBytes()) }
                                }
                            }
                        }
                    }
                    else -> logger.info("$name: skipping ${file.name} of $id, neither a jar nor an aar")
                }
            } catch (e: ZipException) {
                throw GradleException("$name: cannot read $id for NOTICE files", e)
            } catch (e: IOException) {
                throw GradleException("$name: cannot read $id for NOTICE files", e)
            }
        }
        val sorted = notices.sortedWith(compareBy({ it.getValue("uniqueId") }, { it.getValue("path") }))
        raw.resolve("third_party_notices.json").writeText(JsonOutput.toJson(mapOf("notices" to sorted)), Charsets.UTF_8)
    }

    private fun isNotice(path: String): Boolean =
        !path.endsWith("/") && NOTICE_NAME.matches(path.substringAfterLast('/'))

    private companion object {
        val NOTICE_NAME = Regex("(?i)NOTICE(\\.(txt|md))?")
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
            outputDirectory.set(layout.buildDirectory.dir("generated/licenseTexts/${variant.name}/res"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, CollectLicenseTexts::outputDirectory)
    }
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
    dependsOn("prepareLibraryDefinitionsRelease", "collectReleaseLicenseTexts")
    systemProperty("keltkey.aboutLibrariesJson", aboutLibrariesJson.get().asFile.absolutePath)
    systemProperty("keltkey.licenseTextsDir", licenseTextsDir.get().asFile.absolutePath)
    inputs.files(
        aboutLibrariesJson,
        licenseTextsDir,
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
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
