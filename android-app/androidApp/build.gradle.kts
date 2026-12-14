// Android application shell: manifest, launcher icons, themes, build types and signing.
// All app code lives in :composeApp (Kotlin Multiplatform library).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.ashrdev.aznd"
    compileSdk {
        // Compose 1.13 requires compileSdk 37.1+
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.ashrdev.aznd"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }

        create("device") {
            initWith(getByName("release"))

            // Sign with the default Android debug key
            signingConfig = signingConfigs.getByName("debug")

            // Disable debugger support for better runtime performance
            isDebuggable = false

            // Match dependencies against release variants
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // kotlinx-datetime uses java.time, which needs desugaring below API 26 (minSdk is 24)
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":composeApp"))
    // Theme.AppCompat (uCrop activity) and the FileProvider in the manifest
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
