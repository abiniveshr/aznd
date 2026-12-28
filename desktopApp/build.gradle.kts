import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Linux desktop app shell: the window, desktop storage and packaging. All app code lives in :shared.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.hot.reload)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.androidx.room.runtime)
    implementation(libs.filekit.dialogs.compose)
}

// Run: `./gradlew :desktopApp:run`; hot reload: `:desktopApp:hotRun`; packages: `:desktopApp:packageDeb` / `packageAppImage`.
compose.desktop {
    application {
        mainClass = "com.ashrdev.aznd.MainKt"
        // the frames of the 3D view lie outside the heap and are only freed by a collection, which a quiet heap would not ask for
        jvmArgs += "-XX:G1PeriodicGCInterval=1000"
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
