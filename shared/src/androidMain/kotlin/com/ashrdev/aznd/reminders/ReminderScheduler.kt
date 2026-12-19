package com.ashrdev.aznd.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.routines.ReminderEntity
import com.ashrdev.aznd.data.routines.TrackingSnapshot
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.data.routines.nextMilestone
import com.ashrdev.aznd.data.routines.schedule
import com.ashrdev.aznd.data.routines.reachedToday
import com.ashrdev.aznd.domain.streaks.CheckInfo
import com.ashrdev.aznd.domain.streaks.ProgressUnit
import com.ashrdev.aznd.domain.streaks.TrackMode
import com.ashrdev.aznd.domain.streaks.Weekdays
import com.ashrdev.aznd.domain.streaks.parseKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.ashrdev.aznd.platform.atMillis
import com.ashrdev.aznd.platform.localDateOf
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.getStringSet
import com.ashrdev.aznd.platform.putStringSet
import com.ashrdev.aznd.platform.settingsFactory
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import com.ashrdev.aznd.data.getInstance

object ReminderScheduler {
    const val CHANNEL = "routine_reminders"
    const val ACTION = "com.ashrdev.aznd.REMINDER"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ID = "id"
    const val KIND_REMINDER = "reminder"
    const val KIND_MILESTONE = "milestone"
    /** The rest between sets is over (see RestTimerAlarm). */
    const val KIND_REST = "rest"
    const val MILESTONE_HOUR = 9

    private const val PREFS = "reminder_alarms"
    private const val KEY_CODES = "codes"
    private const val KEY_ALERTED = "alerted"
    private const val MILESTONE_BASE = 1_000_000
    private const val NOTIFY_MILESTONE_BASE = 2_000_000
    private const val SOON_MS = 3_000L
    private const val DAY_MS = 86_400_000L

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun syncAsync(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { sync(app) } }
    }

    private fun source(context: Context): TrackingSource {
        val db = AppDatabase.getInstance(context)
        return TrackingSource(db.streakDao(), db.routineDao(), db.workoutDao(), db.foodDao(), db.bodyDao())
    }

    suspend fun sync(context: Context) {
        val db = AppDatabase.getInstance(context)
        val snapshot = source(context).once()
        val all = db.reminderDao().all()
        val streakIds = snapshot.streaks.map { it.id }.toSet()
        val routineIds = snapshot.routines.map { it.id }.toSet()
        val orphans = all.filter {
            (it.ownerType == ReminderEntity.STREAK && it.ownerId !in streakIds) ||
                (it.ownerType == ReminderEntity.ROUTINE && it.ownerId !in routineIds)
        }
        if (orphans.isNotEmpty()) db.reminderDao().deleteIds(orphans.map { it.id })
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.settingsFactory.open(PREFS)
        val alerted = prefs.getStringSet(KEY_ALERTED, emptySet())
        val now = nowMillis()
        val codes = HashSet<Int>()
        for (r in all - orphans.toSet()) {
            val code = r.id.toInt()
            schedule(context, alarm, code, nextTime(r.minuteOfDay, r.weekdays, now), KIND_REMINDER, r.id)
            codes += code
        }
        for (track in snapshot.tracks.values) {
            if (!track.streak.milestoneAlerts) continue
            val code = MILESTONE_BASE + track.streak.id.toInt()
            val reached = track.reachedToday(snapshot.today)
            val at = if (reached != null && alertKey(track.streak.id, snapshot.today) !in alerted) {
                maxOf(now + SOON_MS, timeOf(snapshot.today, MILESTONE_HOUR))
            } else {
                track.nextMilestone()?.let { timeOf(it.date, MILESTONE_HOUR) }?.takeIf { it > now }
            } ?: continue
            schedule(context, alarm, code, at, KIND_MILESTONE, track.streak.id)
            codes += code
        }
        val previous = prefs.getStringSet(KEY_CODES, emptySet()).mapNotNull { it.toIntOrNull() }
        for (code in previous) if (code !in codes) cancel(context, alarm, code)
        val today = snapshot.today
        prefs.putStringSet(KEY_CODES, codes.map { it.toString() }.toSet())
        prefs.putStringSet(KEY_ALERTED, alerted.filter { it.endsWith("@$today") }.toSet())
    }

    suspend fun handle(context: Context, kind: String?, id: Long) {
        if (kind == KIND_REST) {
            com.ashrdev.aznd.ui.workout.session.RestTimerAlarm.fire(context)
            return
        }
        val db = AppDatabase.getInstance(context)
        val snapshot = source(context).once()
        when (kind) {
            KIND_REMINDER -> db.reminderDao().reminder(id)?.let { r -> remind(context, snapshot, r) }
            KIND_MILESTONE -> {
                val track = snapshot.tracks[id]
                val reached = track?.reachedToday(snapshot.today)
                val prefs = context.settingsFactory.open(PREFS)
                val alerted = prefs.getStringSet(KEY_ALERTED, emptySet())
                val key = alertKey(id, snapshot.today)
                if (track != null && reached != null && key !in alerted) {
                    val unit = track.routine?.schedule?.progressUnit ?: ProgressUnit.DAYS
                    val title = if (unit == ProgressUnit.DAYS) "$reached-day milestone" else "${unit.describeDays(reached)} milestone"
                    notify(context, NOTIFY_MILESTONE_BASE + id.toInt(), title, "${track.streak.name}: ${unit.describeDays(reached)}. Keep going!")
                    prefs.putStringSet(KEY_ALERTED, alerted + key)
                }
            }
        }
        sync(context)
    }

    private fun remind(context: Context, snapshot: TrackingSnapshot, r: ReminderEntity) {
        val title: String
        val fallback: String
        when (r.ownerType) {
            ReminderEntity.ROUTINE -> {
                val routine = snapshot.routines.firstOrNull { it.id == r.ownerId } ?: return
                val done = snapshot.doneDays(routine)
                val info = CheckInfo(routine.schedule, routine.startDate, snapshot.today, done, snapshot.routineCheck(routine)?.info?.lastAt ?: 0L)
                if (info.state(nowMillis()).done) return
                title = routine.name
                fallback = "Time for your routine"
            }
            else -> {
                val track = snapshot.tracks[r.ownerId] ?: return
                if (track.check?.state(nowMillis())?.done == true) return
                title = track.streak.name
                fallback = if (track.mode == TrackMode.CHECK_IN) "Don't forget to check in today" else "Keep your streak going"
            }
        }
        notify(context, r.id.toInt(), title, r.message.ifBlank { fallback })
    }

    private fun alertKey(streakId: Long, day: String) = "$streakId@$day"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, id: Int, title: String, text: String) {
        if (!canNotify(context)) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Routine reminders")
                .setDescription("Reminders and milestone alerts for routines and streaks")
                .build()
        )
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val open = launch?.let { PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        manager.notify(id, notification)
    }

    private fun intent(context: Context, kind: String, id: Long): Intent =
        Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_ID, id)

    private fun schedule(context: Context, alarm: AlarmManager, code: Int, at: Long, kind: String, id: Long) {
        val pi = PendingIntent.getBroadcast(context, code, intent(context, kind, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) ?: return
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun cancel(context: Context, alarm: AlarmManager, code: Int) {
        val pi = PendingIntent.getBroadcast(
            context, code, Intent(context, ReminderReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarm.cancel(pi)
        pi.cancel()
    }

    fun nextTime(minuteOfDay: Int, weekdays: Int, now: Long): Long {
        var date = localDateOf(now)
        if (date.atMillis(minuteOfDay / 60, minuteOfDay % 60) <= now) date = date.plus(1, DateTimeUnit.DAY)
        repeat(7) {
            val index = date.dayOfWeek.isoDayNumber - 1 // Monday = 0 .. Sunday = 6
            if (weekdays == 0 || weekdays and Weekdays.bit(index) != 0) return date.atMillis(minuteOfDay / 60, minuteOfDay % 60)
            date = date.plus(1, DateTimeUnit.DAY)
        }
        return now + DAY_MS
    }

    private fun timeOf(day: String, hour: Int): Long = parseKey(day).atMillis(hour)
}
