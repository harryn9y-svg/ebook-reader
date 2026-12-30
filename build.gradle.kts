// Top-level build file. Module config lives in app/build.gradle.kts.
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 has built-in Kotlin support; declaring the Compose compiler plugin here
    // also pins the Kotlin Gradle Plugin version to libs.versions.kotlin.
    alias(libs.plugins.kotlin.compose) apply false
}
