import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Optional dev signing key for debug builds (see README). All four variables or none.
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

// The product name is defined once, in values/strings.xml; app_name derives from it (setup-settings-info-tabs M20, T14).
val productName: String = providers
    .fileContents(layout.projectDirectory.file("src/main/res/values/strings.xml")).asText.get()
    .let { Regex("""<string name="product_name" translatable="false">([A-Za-z0-9 ]+)</string>""").find(it)?.groupValues?.get(1) }
    ?: throw GradleException("values/strings.xml needs <string name=\"product_name\" translatable=\"false\"> with letters, digits and spaces only.")

android {
    namespace = "net.keltsch.keltkey"
    compileSdk = 37

    defaultConfig {
        applicationId = "net.keltsch.keltkey"
        minSdk = 34
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.0"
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
            // Pseudolocales for layout/i18n testing: en-XA (accented, expanded text) and
            // ar-XB (RTL, mirrored text), generated for debug builds only. Both are selectable as
            // system language under Developer options; ar-XB also per app in the per-app language
            // picker (it is listed in res/xml/locales_config.xml).
            isPseudoLocalesEnabled = true
        }
        release {
            resValue("string", "app_name", productName)
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        resValues = true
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

// TranslationCatalogTest reads the i18n catalog, the registry and the string resources; declare them
// so that a change to any of them re-runs the unit tests (.kiro/steering/keltkey-i18n.md).
val i18nFiles = files(
    rootProject.file("i18n/TRANSLATION_KEYS.md"),
    rootProject.file("i18n/LANGUAGES.md"),
    fileTree("src/main/res") { include("values*/strings.xml", "xml/locales_config.xml") },
)
tasks.withType<Test>().configureEach {
    inputs.files(i18nFiles).withPropertyName("i18nFiles").withPathSensitivity(PathSensitivity.RELATIVE)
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
