buildscript {
    dependencies {
        classpath(libs.android.gradlePlugin)
    }
}

plugins {
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.ksp.gradle.plugin) apply false
    alias(libs.plugins.ktlint.plugin) apply false
    alias(libs.plugins.room3.gradle.plugin) apply false
}

tasks.register<Delete>("clean").configure {
    delete(rootProject.layout.buildDirectory)
}
