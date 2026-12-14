package com.ashrdev.aznd.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.ashrdev.aznd.data.AppDatabase

// Platform services the shared code reaches through, instead of an Android Context. One hand-rolled container
// (no DI framework): each platform builds an [AppServices] at start-up and provides it with [LocalAppServices].
// Haptics need no service: Compose's LocalHapticFeedback is already multiplatform.

/** Hands content to another app (Android share sheet / clipboard). Uris are the platform's uri strings. */
interface Sharer {
    /** Shares [body] with [subject], with the image at [imageUri] attached when given. */
    fun shareText(subject: String, body: String, imageUri: String? = null)

    /** Shares the image at [uri]. */
    fun shareImage(uri: String)

    /** Puts the image at [uri] on the clipboard. */
    fun copyImageToClipboard(uri: String)
}

/** Notifications and alarms: streak/routine reminders, the rest timer and the "workout in progress" notification. */
interface Notifier {
    /** Whether the app may post notifications. */
    fun canNotify(): Boolean

    /** Re-plans every reminder from the database (after a change, at boot, after an update). */
    fun syncReminders()

    /** The rest-timer alarm, due at [endsAt] (epoch ms). */
    fun scheduleRestTimer(endsAt: Long)
    fun cancelRestTimer()

    /** Shows, updates or removes the "workout in progress" notification to match the running session. */
    fun syncActiveWorkout()
    fun cancelActiveWorkout()

    /** Posts the "workout in progress" notification for the running session with its set counts. */
    fun showActiveWorkout(sessionId: Long, workoutName: String, startedAt: Long, setsDone: Int, setsTotal: Int)

    /** True once: when the notification switch is on, permission is missing and the person was never asked; marks it as asked. */
    fun claimNotificationPermissionAsk(): Boolean
}

/** Short messages at the bottom of the screen (Android Toast). */
interface Toaster {
    fun show(message: String, long: Boolean = false)
}

/** Where the app keeps its files. Paths are absolute. */
interface AppFiles {
    /** Private, backed-up storage (Android filesDir). */
    val dataDir: String

    /** Private storage the system may clear (Android cacheDir). */
    val cacheDir: String
}

class AppServices(
    val settings: SettingsFactory,
    val sharer: Sharer,
    val notifier: Notifier,
    val files: AppFiles,
    val toaster: Toaster,
)

/** The running app's services; provided at the root of the UI (read them with [currentAppServices]). */
val LocalAppServices = staticCompositionLocalOf<AppServices?> { null }

/** The platform's services, built from the current UI context (used where none were provided, e.g. tests and previews). */
@Composable
expect fun rememberPlatformAppServices(): AppServices

/** The app's services in composition: the provided ones, or the platform's. */
@Composable
fun currentAppServices(): AppServices = LocalAppServices.current ?: rememberPlatformAppServices()

/** The app's database; provided at the root of the UI (read it with [currentAppDatabase]). */
val LocalAppDatabase = staticCompositionLocalOf<AppDatabase?> { null }

/** The platform's database where none was provided (Android: the app's instance for the current context; tests and previews). */
@Composable
expect fun rememberPlatformAppDatabase(): AppDatabase

/** The app's database in composition: the provided one, or the platform's. */
@Composable
fun currentAppDatabase(): AppDatabase = LocalAppDatabase.current ?: rememberPlatformAppDatabase()
