import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

// -Pcopy=‹n› builds a copy under another application id and label, for the checks with several apps.
val copy: String? = providers.gradleProperty("copy").orNull?.also {
    require(it.matches(Regex("[1-9][0-9]{0,2}"))) { "copy must be a number from 1 to 999" }
}

android {
    namespace = "app.keltkey.testapp.probe"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.keltkey.testapp.probe" + (copy?.let { ".copy$it" } ?: "")
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1"
        manifestPlaceholders["appLabel"] = "Probe" + (copy?.let { " $it" } ?: "")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(libs.androidx.credentials)
    implementation(libs.kotlinx.coroutines.android)
}
