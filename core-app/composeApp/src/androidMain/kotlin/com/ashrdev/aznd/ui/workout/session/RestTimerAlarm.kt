package com.ashrdev.aznd.ui.workout.session

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ashrdev.aznd.MainActivity
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.reminders.ReminderReceiver
import com.ashrdev.aznd.reminders.ReminderScheduler
import com.ashrdev.aznd.data.getInstance

/**
 * The "Rest over" notification. The alarm goes through the reminder receiver already declared in the manifest
 * ([ReminderScheduler.KIND_REST]), so it also arrives with the app closed. Exact when the phone allows exact alarms,
 * otherwise Android may deliver it a little late.
 */
object RestTimerAlarm {
    private const val CHANNEL = "rest_timer"
    /** Request code of the alarm and id of the notification (reminders use ids below 3_000_000; the workout one 3_000_000). */
    private const val CODE = 3_100_000

    fun schedule(context: Context, endsAt: Long) {
        val app = context.applicationContext
        val alarm = app.getSystemService(AlarmManager::class.java) ?: return
        NotificationManagerCompat.from(app).cancel(CODE)
        val pi = pending(app, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        runCatching {
            if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi)
        }.onFailure { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi) }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val pi = pending(app, PendingIntent.FLAG_NO_CREATE) ?: return
        app.getSystemService(AlarmManager::class.java)?.cancel(pi)
        pi.cancel()
    }

    private fun pending(app: Context, flag: Int): PendingIntent? {
        val intent = Intent(app, ReminderReceiver::class.java)
            .setAction(ReminderScheduler.ACTION)
            .putExtra(ReminderScheduler.EXTRA_KIND, ReminderScheduler.KIND_REST)
        return PendingIntent.getBroadcast(app, CODE, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Called by the receiver when the rest is over. Tapping the notification opens the running session. */
    @SuppressLint("MissingPermission")
    suspend fun fire(context: Context) {
        val app = context.applicationContext
        if (!ReminderScheduler.canNotify(app)) return
        // No running session any more (finished or discarded meanwhile): nothing to tell.
        val sessionId = AppDatabase.getInstance(app).sessionDao().getActive()?.id ?: return
        val manager = NotificationManagerCompat.from(app)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName("Rest timer")
                .setDescription("Tells you when the rest between sets is over")
                .build()
        )
        val tap = Intent(app, MainActivity::class.java)
            .setAction(ActiveWorkoutNotification.ACTION)
            .putExtra(ActiveWorkoutNotification.EXTRA_SESSION_ID, sessionId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(app, CODE, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest over")
            .setContentText("Time for your next set")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60 * 1000L)
            .setContentIntent(open)
            .build()
        manager.notify(CODE, n)
    }
}
