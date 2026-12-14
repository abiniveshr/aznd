import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Shared app code (Kotlin Multiplatform library).
//  - commonMain: platform-independent code (grows phase by phase)
//  - androidMain: Android code not yet moved to common
//  - desktop (jvm): compiled now so commonMain stays truly common; the desktop app arrives later
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.compose.hot.reload)
}


val iosEnabled: Boolean = providers.gradleProperty("aznd.ios").orNull?.toBoolean()
    ?: System.getProperty("os.name").startsWith("Mac", ignoreCase = true)

kotlin {
    compilerOptions {
        // BackHandler (androidx.compose.ui.backhandler) is the multiplatform back API in CMP 1.13 and is marked experimental.
        optIn.add("androidx.compose.ui.ExperimentalComposeUiApi")
    }

    android {
        namespace = "com.ashrdev.aznd.shared"
        // Compose 1.13 requires compileSdk 37.1+
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 24
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
        withHostTest {
        }
    }

    jvm("desktop")

    // iOS targets are on by default only on macOS (Xcode, CI ios job), where the app can actually be built.
    // On Linux/Windows they stay off so syncs and builds skip the Kotlin/Native download and the iOS
    // commonizer; pass -Paznd.ios=true to compile-check the iOS code there anyway (klibs only, no linking).
    if (iosEnabled) {
        listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
            target.binaries.framework {
                baseName = "ComposeApp"
                isStatic = true
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.graphics)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.compose.components.resources)
            implementation(libs.kmp.lifecycle.viewmodel.compose)
            implementation(libs.kmp.lifecycle.runtime.compose)
            implementation(libs.kmp.navigation.compose)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.atomicfu) // SynchronizedObject / synchronized for common code (real monitors on the JVM)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.settings)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        getByName("desktopMain").dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.filekit.dialogs.compose) // file open/save dialogs and pickers (desktop only)
        }
        // iosMain comes from the default hierarchy template, applied after this block.
        matching { it.name == "iosMain" }.configureEach {
            dependencies {
                implementation(libs.filekit.dialogs.compose) // image/file pickers and save dialogs (iOS supported)
            }
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.appcompat)
            implementation(libs.androidx.exifinterface)
            implementation(libs.androidx.lifecycle.runtime.ktx)
            implementation(libs.ucrop)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
        }
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspDesktop", libs.androidx.room.compiler)
    if (iosEnabled) {
        add("kspIosArm64", libs.androidx.room.compiler)
        add("kspIosSimulatorArm64", libs.androidx.room.compiler)
    }
}

// Room schema JSON (checked in) so later schema changes are visible in review.
room {
    schemaDirectory("$projectDir/schemas")
}

// Bundled files (fonts, exercise seed, tutorials) live in src/commonMain/composeResources/files.
compose.resources {
    packageOfResClass = "com.ashrdev.aznd.resources"
    generateResClass = always
}

// Linux desktop app: `./gradlew :composeApp:run`; packages with `:composeApp:packageDeb` / `packageAppImage`.
compose.desktop {
    application {
        mainClass = "com.ashrdev.aznd.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "aznd"
            packageVersion = "1.0.0"
            linux {
                shortcut = true
            }
        }
    }
}
