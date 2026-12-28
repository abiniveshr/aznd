package com.ashrdev.aznd

import com.ashrdev.aznd.platform.settingsFactory
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.manage.DataRegistry
import com.ashrdev.aznd.data.manage.create
import com.ashrdev.aznd.data.manage.DataTransfer
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.settings.HeatmapStore
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.ui.workout.session.ActiveWorkoutNotification
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.reminders.ReminderScheduler
import com.ashrdev.aznd.ui.theme.ThemeStore
import com.ashrdev.aznd.ui.theme.init
import com.ashrdev.aznd.ui.common.GraphRangeStore
import com.ashrdev.aznd.platform.androidAppServices
import com.ashrdev.aznd.data.getInstance

class MainActivity : ComponentActivity() {
    /** Session id from a tap on the workout notification, waiting for the NavHost; cleared once handled. */
    private var resumeSessionId by mutableStateOf<Long?>(null)

    private fun readResumeIntent(intent: Intent?) {
        val received = intent ?: return
        if (received.action == ActiveWorkoutNotification.ACTION) {
            resumeSessionId = received.getLongExtra(ActiveWorkoutNotification.EXTRA_SESSION_ID, ActiveWorkoutNotification.NO_SESSION)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readResumeIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Phones (smallest width under 600dp) stay portrait; tablets, unfolded foldables and Chromebooks stay
        // landscape. Android 17+ ignores the request on screens 600dp and wider for apps targeting API 37, so there
        // the wide layout follows the window instead. Folding/unfolding recreates the activity and re-runs this.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp >= 600)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        super.onCreate(savedInstanceState)
        // Not after a rotation or restore: the same intent would navigate again.
        if (savedInstanceState == null) readResumeIntent(intent)
        enableEdgeToEdge()
        PerformanceStore.init(settingsFactory)
        BodyShapeStore.init(settingsFactory)
        HeatmapStore.init(settingsFactory)
        ThemeStore.init(this)
        val database = AppDatabase.getInstance(this)
        val dao = database.workoutDao()
        val streakDao = database.streakDao()
        val trainingRepository = TrainingRepository(
            database.exerciseDao(), database.templateDao(), database.sessionDao(),
            bodyweight = RoomBodyweightProvider(database.bodyDao()), legacy = dao,
            onActiveSessionChanged = { ActiveWorkoutNotification.syncAsync(applicationContext) }
        )
        val workoutSettings = WorkoutSettingsStore(settingsFactory)
        val graphRange = GraphRangeStore(settingsFactory)
        val nutritionTargets = NutritionTargetsStore(settingsFactory)
        val dashboardStore = DashboardStore(settingsFactory)
        val trackingSource = TrackingSource(streakDao, database.routineDao(), dao, database.foodDao(), database.bodyDao())
        ReminderScheduler.syncAsync(applicationContext)
        // Removes or refreshes a notification left behind by a process that died.
        ActiveWorkoutNotification.syncAsync(applicationContext)
        val dataTransfer = DataTransfer(DataRegistry.create(this, database, trainingRepository, nutritionTargets))
        val appServices = androidAppServices(this)
        val deps = AppDeps(
            database = database, dao = dao, streakDao = streakDao, trainingRepository = trainingRepository,
            workoutSettings = workoutSettings, graphRange = graphRange, nutritionTargets = nutritionTargets,
            dashboardStore = dashboardStore, trackingSource = trackingSource, dataTransfer = dataTransfer,
            services = appServices
        )
        setContent { App(deps, resumeSessionId) { resumeSessionId = null } }
    }
}
