package com.ashrdev.aznd

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.room.Room
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.configure
import com.ashrdev.aznd.data.manage.DataRegistry
import com.ashrdev.aznd.data.manage.DataTransfer
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.data.seedAppDatabase
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.platform.IosToasts
import com.ashrdev.aznd.platform.iosAppServices
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.ui.common.GraphRangeStore
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.decor.DecorImages
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.useFiles
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.settings.HeatmapStore
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.ui.theme.AppThemeBakes
import com.ashrdev.aznd.ui.theme.IosBakePlatform
import com.ashrdev.aznd.ui.theme.ThemeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

/** The iOS app's objects: the same ones the desktop and Android entry points build, with iOS storage (Application Support/aznd). */
private fun buildIosDeps(): AppDeps {
    val services = iosAppServices()
    val settings = services.settings
    PerformanceStore.init(settings)
    BodyShapeStore.init(settings)
    HeatmapStore.init(settings)
    ThemeStore.init(settings, AppThemeBakes(services.files, settings, IosBakePlatform)) { DecorStore.init(settings); DecorImages.useFiles() }
    val database = Room.databaseBuilder<AppDatabase>(name = joinPath(services.files.dataDir, AppDatabase.FILE_NAME))
        .configure()
        .build()
    CoroutineScope(Dispatchers.IO).launch {
        seedAppDatabase(database, settings) { message, error ->
            println("aznd: $message" + (error?.let { " ($it)" } ?: ""))
        }
    }
    val dao = database.workoutDao()
    val streakDao = database.streakDao()
    val trainingRepository = TrainingRepository(
        database.exerciseDao(), database.templateDao(), database.sessionDao(),
        bodyweight = RoomBodyweightProvider(database.bodyDao()), legacy = dao,
        onActiveSessionChanged = { services.notifier.syncActiveWorkout() }
    )
    val nutritionTargets = NutritionTargetsStore(settings)
    return AppDeps(
        database = database, dao = dao, streakDao = streakDao, trainingRepository = trainingRepository,
        workoutSettings = WorkoutSettingsStore(settings), graphRange = GraphRangeStore(settings),
        nutritionTargets = nutritionTargets, dashboardStore = DashboardStore(settings),
        trackingSource = TrackingSource(streakDao, database.routineDao(), dao, database.foodDao(), database.bodyDao()),
        dataTransfer = DataTransfer(DataRegistry.create(services.files, database, trainingRepository, nutritionTargets)),
        services = services,
    )
}

// The deps are built once per process: ThemeStore/PerformanceStore are singletons and the database must have a single instance,
// even if iOS asks for the view controller again (scene reconnect, SwiftUI re-creation).
private val deps: AppDeps by lazy { buildIosDeps() }

/** The root of the iOS app: host this from Swift with `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController = ComposeUIViewController {
    Box(Modifier.fillMaxSize()) {
        App(deps, resumeSessionId = null, onResumeHandled = {})
        ToastHost(Modifier.align(Alignment.BottomCenter))
    }
}

/** The Toaster's latest message as a small snackbar over the bottom edge, for 2.5 s (3.5 s for long ones). */
@Composable
private fun ToastHost(modifier: Modifier = Modifier) {
    val message by IosToasts.message.collectAsState()
    LaunchedEffect(message) {
        if (message != null) {
            delay(IosToasts.durationMillis)
            IosToasts.clear()
        }
    }
    message?.let { text ->
        Surface(
            modifier = modifier.padding(bottom = 48.dp, start = 16.dp, end = 16.dp),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF323232),
            contentColor = Color.White,
            shadowElevation = 6.dp,
        ) {
            Text(text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}
