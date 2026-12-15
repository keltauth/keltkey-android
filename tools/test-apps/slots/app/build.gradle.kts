import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

// -Pcopy=‹n› builds a copy under another application id and label; keystore2 prunes by owner, so several copies are needed.
val copy: String? = providers.gradleProperty("copy").orNull?.also {
    require(it.matches(Regex("[1-9][0-9]{0,2}"))) { "copy must be a number from 1 to 999" }
}

android {
    namespace = "app.keltkey.testapp.slots"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.keltkey.testapp.slots" + (copy?.let { ".copy$it" } ?: "")
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1"
        manifestPlaceholders["appLabel"] = "Slots" + (copy?.let { " $it" } ?: "")
        // Each copy waits this many seconds longer, so the copies start one after another.
        buildConfigField("int", "COPY", copy ?: "0")
    }

    buildFeatures {
        buildConfig = true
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
