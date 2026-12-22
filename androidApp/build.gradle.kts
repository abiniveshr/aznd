// Android application shell: manifest, launcher icons, themes, build types and signing.
// All app code lives in :shared (Kotlin Multiplatform library).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing. The keystore and its passwords never live in this repo (see docs/SIGNING.md):
// - locally: ~/.gradle/gradle.properties  aznd.keystore / aznd.keystore.password / aznd.key.alias / aznd.key.password
// - CI: env AZND_KEYSTORE / AZND_KEYSTORE_PASSWORD / AZND_KEY_ALIAS / AZND_KEY_PASSWORD (from GitHub secrets)
// Release builds refuse to package without them; debug and device builds use the Android debug key.
fun signingValue(property: String, env: String): String? =
    providers.gradleProperty(property).orElse(providers.environmentVariable(env)).orNull?.takeIf { it.isNotBlank() }

val releaseKeystore = signingValue("aznd.keystore", "AZND_KEYSTORE")
val releaseKeystorePassword = signingValue("aznd.keystore.password", "AZND_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("aznd.key.alias", "AZND_KEY_ALIAS")
val releaseKeyPassword = signingValue("aznd.key.password", "AZND_KEY_PASSWORD")
val hasReleaseKey = releaseKeystore != null && releaseKeystorePassword != null && releaseKeyAlias != null &&
    releaseKeyPassword != null && file(releaseKeystore).isFile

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

        // Filament ships native libraries for four ABIs; phones in use are arm64-v8a or armeabi-v7a
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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

// Without the release key AGP would quietly produce an unsigned APK; fail instead.
tasks.matching { it.name == "packageRelease" || it.name == "bundleRelease" }.configureEach {
    val signed = hasReleaseKey
    doFirst {
        if (!signed) throw GradleException(
            "Release builds must be signed with the aznd release key. Set aznd.keystore, aznd.keystore.password, " +
                "aznd.key.alias and aznd.key.password in ~/.gradle/gradle.properties (or the AZND_* environment " +
                "variables in CI). See docs/SIGNING.md."
        )
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":shared"))
    // Theme.AppCompat (uCrop activity) and the FileProvider in the manifest
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
