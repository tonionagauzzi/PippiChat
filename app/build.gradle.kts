plugins {
    id("com.android.application")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ktlint.plugin)
}

@Suppress("UnstableApiUsage")
android {
    namespace = "com.vitantonio.nagauzzi.pippichat"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility(JavaVersion.VERSION_17)
        targetCompatibility(JavaVersion.VERSION_17)
    }
    defaultConfig {
        applicationId = "com.vitantonio.nagauzzi.pippichat"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewModel.compose)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
