import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// JDK-only build logic of app/build.gradle.kts, also compiled into the app's unit tests (app/build.gradle.kts,
// sourceSets "test"), so the CI gate's testDevDebugUnitTest covers it.
plugins {
    kotlin("jvm") version embeddedKotlinVersion
}

repositories {
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}
