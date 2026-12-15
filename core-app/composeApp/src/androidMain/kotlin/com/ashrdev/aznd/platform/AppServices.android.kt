package com.ashrdev.aznd.platform

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.data.getInstance
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.reminders.ReminderScheduler
import com.ashrdev.aznd.ui.common.share.FlexExport
import com.ashrdev.aznd.ui.common.share.copyToClipboard
import com.ashrdev.aznd.ui.common.share.share
import com.ashrdev.aznd.ui.workout.history.SessionShare
import com.ashrdev.aznd.ui.workout.session.ActiveWorkoutNotification
import com.ashrdev.aznd.ui.workout.session.RestTimerAlarm

// Android services: thin wrappers over the existing Android code, so behaviour is unchanged.

private class AndroidSharer(private val context: Context) : Sharer {
    override fun shareText(subject: String, body: String, imageUri: String?) =
        SessionShare.share(context, subject, body, imageUri?.let(Uri::parse))

    override fun shareImage(uri: String) = FlexExport.share(context, Uri.parse(uri))

    override fun copyImageToClipboard(uri: String) = FlexExport.copyToClipboard(context, Uri.parse(uri))
}

private class AndroidNotifier(private val context: Context) : Notifier {
    override fun canNotify(): Boolean = ReminderScheduler.canNotify(context)
    override fun syncReminders() = ReminderScheduler.syncAsync(context)
    override fun scheduleRestTimer(endsAt: Long) = RestTimerAlarm.schedule(context, endsAt)
    override fun cancelRestTimer() = RestTimerAlarm.cancel(context)
    override fun syncActiveWorkout() = ActiveWorkoutNotification.syncAsync(context)
    override fun cancelActiveWorkout() = ActiveWorkoutNotification.cancel(context)
    override fun showActiveWorkout(sessionId: Long, workoutName: String, startedAt: Long, setsDone: Int, setsTotal: Int) =
        ActiveWorkoutNotification.show(context, sessionId, workoutName, startedAt, setsDone, setsTotal)
    override fun claimNotificationPermissionAsk(): Boolean = ActiveWorkoutNotification.claimPermissionAsk(context)
}

private class AndroidFiles(private val context: Context) : AppFiles {
    override val dataDir: String get() = context.filesDir.absolutePath
    override val cacheDir: String get() = context.cacheDir.absolutePath
}

private class AndroidToaster(private val context: Context) : Toaster {
    override fun show(message: String, long: Boolean) {
        Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
}

/**
 * The app's services for an Android context. Activities and receivers build it from their context (the
 * application context is used, so it is safe to keep).
 */
fun androidAppServices(context: Context): AppServices {
    val app = context.applicationContext
    return AppServices(
        settings = AndroidSettingsFactory(app),
        sharer = AndroidSharer(app),
        notifier = AndroidNotifier(app),
        files = AndroidFiles(app),
        toaster = AndroidToaster(app),
    )
}

@Composable
actual fun rememberPlatformAppServices(): AppServices {
    val context = LocalContext.current
    return remember(context.applicationContext) { androidAppServices(context) }
}

@Composable
actual fun rememberPlatformAppDatabase(): com.ashrdev.aznd.data.AppDatabase {
    val context = LocalContext.current
    return remember(context.applicationContext) { com.ashrdev.aznd.data.AppDatabase.getInstance(context) }
}
