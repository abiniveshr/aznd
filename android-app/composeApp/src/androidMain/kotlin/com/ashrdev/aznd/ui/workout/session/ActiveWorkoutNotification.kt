package com.ashrdev.aznd.ui.workout.session

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import com.ashrdev.aznd.platform.settingsFactory
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ashrdev.aznd.MainActivity
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.workout.EMPTY_WORKOUT_ID
import com.ashrdev.aznd.data.workout.FREESTYLE_NAME
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.data.workout.toRow
import com.ashrdev.aznd.domain.workout.ExerciseType
import com.ashrdev.aznd.domain.workout.SetCompletion
import com.ashrdev.aznd.domain.workout.SetRow
import com.ashrdev.aznd.domain.workout.completionOf
import com.ashrdev.aznd.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.ashrdev.aznd.data.getInstance

/**
 * The ongoing "<name> workout is in progress" notification: running time (a chronometer from the
 * session's start, the same start the Finish summary measures its duration from; the logger has no
 * pause), sets done / total and a progress bar. Tapping it sends [ACTION] with the session id to
 * MainActivity, which opens the session screen. Nothing is posted without notification permission
 * or when the Workout setting is off.
 */
object ActiveWorkoutNotification {
    const val ACTION = "com.ashrdev.aznd.RESUME_WORKOUT"
    const val EXTRA_SESSION_ID = "session_id"
    /** Sent when the intent carries no usable id. */
    const val NO_SESSION = -1L

    private const val CHANNEL = "active_workout"
    /** Reminder notifications use the reminder id, 1_000_000 + id and 2_000_000 + id. */
    private const val NOTIFICATION_ID = 3_000_000
    private const val PREFS = "active_workout_notification"
    private const val KEY_ASKED = "asked_permission"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One sync at a time, so an older database read cannot be posted after a newer one. */
    private val syncLock = Mutex()

    /**
     * A set counts once all its data is entered (completionOf), the same rule the logger uses for
     * its ticks. [typeOf] gives each exercise's type. Returns done to total.
     */
    fun setCounts(rows: List<SetRow>, typeOf: (Long) -> ExerciseType?, rpeOn: Boolean): Pair<Int, Int> {
        val sets = rows.filter { it.exerciseId != null }
        val done = sets.count { r ->
            val type = r.exerciseId?.let(typeOf) ?: return@count false
            completionOf(r, type, rpeOn) == SetCompletion.COMPLETE
        }
        return done to sets.size
    }

    /** "Leg workout is in progress"; a name already ending in "workout" is not doubled; no name means Freestyle. */
    fun title(workoutName: String): String {
        val name = workoutName.trim().ifEmpty { FREESTYLE_NAME }
        val ends = name.equals("workout", ignoreCase = true) || name.endsWith(" workout", ignoreCase = true)
        return if (ends) "$name is in progress" else "$name workout is in progress"
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, sessionId: Long, workoutName: String, startedAt: Long, setsDone: Int, setsTotal: Int) {
        val app = context.applicationContext
        if (!WorkoutSettingsStore.activeNotificationOn(app.settingsFactory) || !ReminderScheduler.canNotify(app)) return
        val manager = NotificationManagerCompat.from(app)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Active workout")
                .setDescription("Shown while a workout is running")
                .setShowBadge(false)
                .build()
        )
        val tap = Intent(app, MainActivity::class.java)
            .setAction(ACTION)
            .putExtra(EXTRA_SESSION_ID, sessionId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(
            app, NOTIFICATION_ID, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(title(workoutName))
            .setContentText("$setsDone/$setsTotal ${if (setsTotal == 1) "set" else "sets"}")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(startedAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
        if (setsTotal > 0) builder.setProgress(setsTotal, setsDone, false)
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
    }

    fun syncAsync(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { sync(app) } }
    }

    /** Shows the running session as the database has it, or removes the notification when none is running. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        syncLock.withLock {
            val db = AppDatabase.getInstance(app)
            val session = db.sessionDao().getActive()
            val name = when {
                session == null -> null
                session.workoutId == EMPTY_WORKOUT_ID -> FREESTYLE_NAME
                else -> db.workoutDao().getWorkoutWithExercises(session.workoutId)?.workout?.name
            }
            if (session == null || name == null || !WorkoutSettingsStore.activeNotificationOn(app.settingsFactory)) {
                cancel(app)
            } else {
                val rows = db.sessionDao().setsFor(session.id).map { it.toRow() }
                val types = db.exerciseDao().getByIds(rows.mapNotNull { it.exerciseId }.distinct()).associate { it.id to it.type }
                val (done, total) = setCounts(rows, { types[it] }, WorkoutSettingsStore.trackRpeOn(app.settingsFactory))
                show(app, session.id, name, session.startedAt, done, total)
            }
        }
    }

    /** True once: when the switch is on, permission is missing and the user was never asked. Marks it as asked. */
    fun claimPermissionAsk(context: Context): Boolean {
        val app = context.applicationContext
        if (!WorkoutSettingsStore.activeNotificationOn(app.settingsFactory) || ReminderScheduler.canNotify(app)) return false
        val prefs = app.settingsFactory.open(PREFS)
        if (prefs.getBoolean(KEY_ASKED, false)) return false
        prefs.putBoolean(KEY_ASKED, true)
        return true
    }
}
