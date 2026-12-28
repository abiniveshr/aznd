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
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.room.Room
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.configure
import com.ashrdev.aznd.data.manage.DataRegistry
import com.ashrdev.aznd.data.manage.DataTransfer
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.seedAppDatabase
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.platform.DesktopToasts
import com.ashrdev.aznd.platform.desktopAppServices
import io.github.vinceglb.filekit.FileKit
import kotlinx.coroutines.delay
import com.ashrdev.aznd.ui.common.GraphRangeStore
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.decor.DecorImages
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.useFiles
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.settings.HeatmapStore
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.ui.theme.AppThemeBakes
import com.ashrdev.aznd.ui.theme.DesktopBakePlatform
import com.ashrdev.aznd.ui.theme.ThemeStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The Linux desktop app: the same objects MainActivity builds, with desktop storage (~/.local/share/aznd). */
fun buildDesktopDeps(): AppDeps {
    val services = desktopAppServices()
    val settings = services.settings
    PerformanceStore.init(settings)
    BodyShapeStore.init(settings)
    HeatmapStore.init(settings)
    ThemeStore.init(settings, AppThemeBakes(services.files, settings, DesktopBakePlatform)) { DecorStore.init(settings); DecorImages.useFiles() }
    val database = Room.databaseBuilder<AppDatabase>(File(services.files.dataDir, AppDatabase.FILE_NAME).absolutePath)
        .configure()
        .build()
    CoroutineScope(Dispatchers.IO).launch {
        seedAppDatabase(database, settings) { message, error ->
            System.err.println("aznd: $message" + (error?.let { " ($it)" } ?: ""))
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

fun main() {
    // Dev aid: AZND_DRAG_TRACE=1 prints each step of a hold-and-drag to the console.
    if (System.getenv("AZND_DRAG_TRACE") != null) com.ashrdev.aznd.ui.common.holdDragTrace = { System.err.println("aznd drag: $it") }
    FileKit.init(appId = "aznd")
    val deps = buildDesktopDeps()
    seedFromExport(deps)
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "aznd",
            state = rememberWindowState(width = 1280.dp, height = 800.dp),
        ) {
            // Never smaller than a small landscape laptop window; the layout is always the wide one.
            LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(960, 600) }
            Box(Modifier.fillMaxSize()) {
                App(deps, resumeSessionId = null, onResumeHandled = {})
                ToastHost(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** Dev only: with -Daznd.seed=PATH or env AZND_SEED=PATH (a Manage data export), it is merged into the database before the UI shows; unset, nothing happens. */
private fun seedFromExport(deps: AppDeps) {
    val path = System.getProperty("aznd.seed") ?: System.getenv("AZND_SEED") ?: return
    runCatching {
        kotlinx.coroutines.runBlocking {
            val pkg = deps.dataTransfer.parse(File(path).readText())
            deps.dataTransfer.import(pkg, pkg.sections.map { it.id }.toSet(), replaceExisting = false)
        }
    }.onFailure { System.err.println("aznd: seed import failed: $it") }
}

/** The Toaster's latest message as a small snackbar over the window's bottom edge, for 2.5 s (3.5 s for long ones). */
@Composable
private fun ToastHost(modifier: Modifier = Modifier) {
    val message by DesktopToasts.message.collectAsState()
    LaunchedEffect(message) {
        if (message != null) {
            delay(DesktopToasts.durationMillis)
            DesktopToasts.clear()
        }
    }
    message?.let { text ->
        Surface(
            modifier = modifier.padding(bottom = 24.dp, start = 16.dp, end = 16.dp),
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF323232),
            contentColor = Color.White,
            shadowElevation = 6.dp,
        ) {
            Text(text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}
