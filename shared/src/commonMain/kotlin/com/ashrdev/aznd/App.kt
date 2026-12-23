package com.ashrdev.aznd

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.ashrdev.aznd.ui.common.LocalShortcuts
import com.ashrdev.aznd.ui.common.RegisterShortcut
import com.ashrdev.aznd.ui.common.ShortcutHelpDialog
import com.ashrdev.aznd.ui.common.ShortcutRegistry
import com.ashrdev.aznd.ui.common.rememberEscapeBack
import com.ashrdev.aznd.ui.home.HomePageId
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.streaks.StreakDao
import com.ashrdev.aznd.data.workout.WorkoutDao
import com.ashrdev.aznd.platform.AppServices
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.manage.DataApp
import com.ashrdev.aznd.data.manage.DataRegistry
import com.ashrdev.aznd.data.manage.DataTransfer
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.data.workout.EMPTY_WORKOUT_ID
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.platform.LocalAppDatabase
import com.ashrdev.aznd.platform.LocalAppServices
import com.ashrdev.aznd.ui.body.BodyHistoryScreen
import com.ashrdev.aznd.ui.body.BodyScreen
import com.ashrdev.aznd.ui.body.BodyViewModel
import com.ashrdev.aznd.ui.body.CompositionHistoryScreen
import com.ashrdev.aznd.ui.body.CompositionMetric
import com.ashrdev.aznd.ui.common.GraphRangeStore
import com.ashrdev.aznd.ui.common.LocalGraphRangeStore
import com.ashrdev.aznd.ui.common.share.FlexAspect
import com.ashrdev.aznd.ui.common.share.FlexPreset
import com.ashrdev.aznd.ui.common.share.FlexScreenHost
import com.ashrdev.aznd.ui.common.share.FlexSettingsHost
import com.ashrdev.aznd.ui.common.share.route
import com.ashrdev.aznd.ui.dashboard.DashboardEditScreen
import com.ashrdev.aznd.ui.dashboard.DashboardGraphScreen
import com.ashrdev.aznd.ui.dashboard.DashboardSettingsScreen
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.dashboard.DashboardViewModel
import com.ashrdev.aznd.ui.dashboard.rememberDashboardData
import com.ashrdev.aznd.ui.dashboard.rememberDashboardModes
import com.ashrdev.aznd.ui.home.HomeScreen
import com.ashrdev.aznd.ui.manage.LocalDataTransfer
import com.ashrdev.aznd.ui.manage.LocalManageData
import com.ashrdev.aznd.ui.manage.ManageDataLauncher
import com.ashrdev.aznd.ui.manage.ManageDataScreen
import com.ashrdev.aznd.ui.manage.ManageDataViewModel
import com.ashrdev.aznd.ui.manage.ManagePage
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.navigation.intArg
import com.ashrdev.aznd.ui.navigation.longArg
import com.ashrdev.aznd.ui.navigation.stringArg
import com.ashrdev.aznd.ui.nutrition.NutritionScreen
import com.ashrdev.aznd.ui.nutrition.NutritionViewModel
import com.ashrdev.aznd.ui.routines.RoutineDetailScreen
import com.ashrdev.aznd.ui.routines.RoutineEditorScreen
import com.ashrdev.aznd.ui.routines.RoutinesScreen
import com.ashrdev.aznd.ui.settings.AppearanceScreen
import com.ashrdev.aznd.ui.settings.BodyModelSettingsScreen
import com.ashrdev.aznd.ui.settings.MeScreen
import com.ashrdev.aznd.ui.body.shape.BodyShapeScreen
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.settings.PerformanceScreen
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.ui.settings.SettingsScreen
import com.ashrdev.aznd.ui.streaks.SavedDayDetailScreen
import com.ashrdev.aznd.ui.streaks.SavedDaysForStreakScreen
import com.ashrdev.aznd.ui.streaks.SavedDaysScreen
import com.ashrdev.aznd.ui.streaks.StreakDetailScreen
import com.ashrdev.aznd.ui.streaks.StreakEditorScreen
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.streaks.StreakViewModelFactory
import com.ashrdev.aznd.ui.theme.ThemeHost
import com.ashrdev.aznd.ui.workout.WorkoutDetailPage
import com.ashrdev.aznd.ui.workout.WorkoutDetailScreen
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModelFactory
import com.ashrdev.aznd.ui.workout.WorkoutsScreen
import com.ashrdev.aznd.ui.workout.builder.BuilderViewModel
import com.ashrdev.aznd.ui.workout.builder.WorkoutBuilderScreen
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseFormScreen
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseFormViewModel
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseListScreen
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseListViewModel
import com.ashrdev.aznd.ui.workout.exercise.ExerciseViewerScreen
import com.ashrdev.aznd.ui.workout.exercise.LocalOpenCustomExercise
import com.ashrdev.aznd.ui.workout.history.SessionDetailScreen
import com.ashrdev.aznd.ui.workout.history.WorkoutHistoryListScreen
import com.ashrdev.aznd.ui.workout.history.WorkoutHistoryScreen
import com.ashrdev.aznd.ui.workout.session.LoggerViewModel
import com.ashrdev.aznd.ui.workout.session.WorkoutSessionScreen
import com.ashrdev.aznd.ui.workout.stats.ExerciseProgressScreen
import com.ashrdev.aznd.ui.workout.stats.MuscleStatsScreen
import com.ashrdev.aznd.ui.workout.stats.MuscleStatsViewModel
import com.ashrdev.aznd.ui.workout.stats.WorkoutGraphViewModel
import com.ashrdev.aznd.ui.workout.summary.WorkoutSummaryScreen
import com.ashrdev.aznd.ui.workout.summary.WorkoutSummaryViewModel
import kotlinx.coroutines.delay

/**
 * Everything the app's UI tree needs from start-up, built once per process by the platform entry point
 * (MainActivity on Android) and handed to [App].
 */
class AppDeps(
    val database: AppDatabase,
    val dao: WorkoutDao,
    val streakDao: StreakDao,
    val trainingRepository: TrainingRepository,
    val workoutSettings: WorkoutSettingsStore,
    val graphRange: GraphRangeStore,
    val nutritionTargets: NutritionTargetsStore,
    val dashboardStore: DashboardStore,
    val trackingSource: TrackingSource,
    val dataTransfer: DataTransfer,
    val services: AppServices,
)

/**
 * The app's navigation shell. [resumeSessionId] is a session id from a tap on the workout notification (null when
 * none is waiting); [onResumeHandled] clears it once the NavHost has acted on it.
 */
@Composable
fun App(deps: AppDeps, resumeSessionId: Long?, onResumeHandled: () -> Unit) {
    val database = deps.database
    val dao = deps.dao
    val streakDao = deps.streakDao
    val trainingRepository = deps.trainingRepository
    val workoutSettings = deps.workoutSettings
    val graphRange = deps.graphRange
    val nutritionTargets = deps.nutritionTargets
    val bornAs = nutritionTargets.profile.sex
    SideEffect { BodyShapeStore.sex = bornAs }
    LaunchedEffect(deps.database) { deps.database.bodyDao().observeMeasurements().collect { BodyShapeStore.setMeasurements(it) } }
    val dashboardStore = deps.dashboardStore
    val trackingSource = deps.trackingSource
    val dataTransfer = deps.dataTransfer
    val appServices = deps.services
    ThemeHost {
        CompositionLocalProvider(LocalGraphRangeStore provides graphRange, LocalAppServices provides appServices, LocalAppDatabase provides database) {
          val navController = rememberNavController()
          val workoutViewModel: WorkoutViewModel =
              viewModel(factory = WorkoutViewModelFactory(dao, trainingRepository))
          val streakViewModel: StreakViewModel = viewModel(
              factory = StreakViewModelFactory(
                  streakDao, database.routineDao(), database.reminderDao(), trackingSource
              ) { deps.services.notifier.syncReminders() }
          )
          val dashboardViewModel: DashboardViewModel = viewModel(
              factory = DashboardViewModel.factory(
                  database.foodDao(), database.bodyDao(), trainingRepository
              ) { workoutSettings.settings.value.trackRpe }
          )

          // Bumped by the Home button so the Home screen jumps to its middle "Home" page.
          // (Plain Back leaves you on whichever page you came from.)
          var homeSignal by remember { mutableIntStateOf(0) }

          // Navigation guards. A tap that lands during a screen transition (or a fast
          // double tap) is ignored, so a screen can't be pushed or popped twice, and the
          // last screen can never be popped away (that leaves a blank black app).
          fun settled(): Boolean =
              navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED

          fun navigateTo(
              route: String,
              popUpToRoute: String? = null,
              popUpInclusive: Boolean = false
          ) {
              if (!settled()) return
              navController.navigate(route) {
                  launchSingleTop = true
                  if (popUpToRoute != null) {
                      popUpTo(popUpToRoute) { inclusive = popUpInclusive }
                  }
              }
          }

          fun popToRoute(route: String): Boolean {
              if (!settled()) return false
              return navController.popBackStack(route, false)
          }

          // Tap on the workout notification: open the running session, or Workouts when it is gone.
          // Waits for the NavHost to settle (on a cold start it is still being created).
          LaunchedEffect(resumeSessionId) {
              val id = resumeSessionId ?: return@LaunchedEffect
              var tries = 0
              while (!settled() && tries++ < 50) delay(40)
              val running = trainingRepository.session(id)?.takeIf { it.finishedAt == null }
              if (running != null) {
                  val top = navController.currentBackStackEntry
                  val onTop = top?.destination?.route == Destination.WorkoutSession.route &&
                      top.arguments.longArg("workoutId") == running.workoutId
                  if (!onTop) {
                      // The session screen may sit deeper in the back stack: pop back to it instead of pushing a duplicate.
                      val existing = runCatching { navController.getBackStackEntry(Destination.WorkoutSession.route) }.getOrNull()
                      val deeper = existing != null && existing.arguments.longArg("workoutId") == running.workoutId
                      if (!(deeper && popToRoute(Destination.WorkoutSession.route))) {
                          navigateTo(Destination.WorkoutSession.createRoute(running.workoutId))
                      }
                  }
              } else {
                  navigateTo(Destination.Workouts.route)
              }
              onResumeHandled()
          }

          // Shared by every screen's bottom bar.
          val goBack: () -> Unit = {
              if (settled() && navController.previousBackStackEntry != null) {
                  navController.popBackStack()
              }
          }
          // Which Home page the signal jumps to: the Dashboard for the Home button, any of the three for Ctrl+1/2/3.
          var homePageTarget by remember { mutableIntStateOf(HomePageId.DASHBOARD.ordinal) }
          fun goHomePage(page: Int) {
              if (!settled()) return
              homePageTarget = page
              // Already on Home: nothing to pop, so just move the pager.
              if (navController.currentDestination?.route == Destination.Home.route || popToRoute(Destination.Home.route)) homeSignal++
          }
          val goHome: () -> Unit = { goHomePage(HomePageId.DASHBOARD.ordinal) }
          val openSettings: () -> Unit = { navigateTo(Destination.Settings.route) }

          // Very subtle fade. The screen underneath is always fully opaque, so the window
          // background (black) can never show through mid-transition.
          val manageLauncher = remember(navController) {
              ManageDataLauncher(
                  openForCurrentScreen = {
                      val route = navController.currentBackStackEntry?.destination?.route
                      navigateTo(Destination.ManageData.createRoute(DataApp.fromRoute(route)))
                  },
                  open = { app, page -> navigateTo(Destination.ManageData.createRoute(app, page)) }
              )
          }

          val shortcuts = remember { ShortcutRegistry() }
          val escapeBack = rememberEscapeBack()
          val keyFocus = remember { FocusRequester() }
          LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }

          CompositionLocalProvider(
              LocalManageData provides manageLauncher,
              LocalDataTransfer provides dataTransfer,
              LocalShortcuts provides shortcuts
          ) {
            // Global shortcuts. Escape = back only where Compose does not already do it (see rememberEscapeBack).
            if (escapeBack != null) RegisterShortcut(Key.Escape, label = "Back") { escapeBack() }
            RegisterShortcut(Key.One, ctrl = true, label = "Go to History") { goHomePage(HomePageId.HISTORY.ordinal) }
            RegisterShortcut(Key.Two, ctrl = true, label = "Go to Dashboard") { goHomePage(HomePageId.DASHBOARD.ordinal) }
            RegisterShortcut(Key.Three, ctrl = true, label = "Go to Apps") { goHomePage(HomePageId.APPS.ordinal) }
            RegisterShortcut(Key.Comma, ctrl = true, label = "Open settings") { openSettings() }
            RegisterShortcut(Key.Slash, ctrl = true, label = "Show keyboard shortcuts") { shortcuts.helpOpen = true }
            RegisterShortcut(Key.F1, label = "Show keyboard shortcuts") { shortcuts.helpOpen = true }
            if (shortcuts.helpOpen) ShortcutHelpDialog(shortcuts) { shortcuts.helpOpen = false }
            Box(
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { shortcuts.dispatch(it) }
                    .focusRequester(keyFocus)
                    .focusable()
            ) {
            NavHost(
                navController = navController,
                startDestination = Destination.Home.route,
                enterTransition = { fadeIn(animationSpec = tween(140)) },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { fadeOut(animationSpec = tween(140)) }
            ) {
                composable(Destination.Home.route) {
                    HomeScreen(
                        workoutViewModel = workoutViewModel,
                        streakViewModel = streakViewModel,
                        dashboardViewModel = dashboardViewModel,
                        dashboardStore = dashboardStore,
                        nutritionTargets = nutritionTargets,
                        homeSignal = homeSignal,
                        homePageTarget = homePageTarget,
                        onNavigate = { route -> navigateTo(route) }
                    )
                }
                composable(Destination.Settings.route) {
                    SettingsScreen(
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onOpenMe = { navigateTo(Destination.Me.route) },
                        onOpenAppearance = { navigateTo(Destination.Appearance.route) },
                        onOpenDashboard = { navigateTo(Destination.DashboardSettings.route) },
                        onOpenFlex = { navigateTo(Destination.FlexSettings.createRoute()) },
                        onOpenPerformance = { navigateTo(Destination.Performance.route) },
                        onOpenBodyModel = { navigateTo(Destination.BodyModelSettings.route) },
                        workoutSettings = workoutSettings
                    )
                }
                composable(Destination.Me.route) {
                    MeScreen(
                        targets = nutritionTargets,
                        onOpenBody = { navigateTo(Destination.BodyShape.route) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(Destination.BodyShape.route) {
                    val bodyVm: BodyViewModel = viewModel(factory = BodyViewModel.factory(database.bodyDao()))
                    BodyShapeScreen(
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onLog = { site, cm, at -> bodyVm.addMeasurement(site, cm, at) }
                    )
                }
                composable(Destination.BodyModelSettings.route) {
                    BodyModelSettingsScreen(
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(Destination.Performance.route) {
                    PerformanceScreen(
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.FlexSettings.route,
                    arguments = listOf(
                        navArgument("preset") {
                            type = NavType.LongType
                            defaultValue = -1L
                        }
                    )
                ) { backStackEntry ->
                    FlexSettingsHost(
                        openPresetId = backStackEntry.arguments.longArg("preset") ?: -1L,
                        workoutViewModel = workoutViewModel,
                        streakViewModel = streakViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(Destination.Appearance.route) {
                    AppearanceScreen(
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }

                composable(Destination.DashboardSettings.route) {
                    DashboardSettingsScreen(
                        store = dashboardStore,
                        onEditPreset = { id -> navigateTo(Destination.DashboardEdit.createRoute(id)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.DashboardEdit.route,
                    arguments = listOf(
                        navArgument("presetId") { type = NavType.IntType },
                        navArgument("widget") {
                            type = NavType.IntType
                            defaultValue = -1
                        }
                    )
                ) { backStackEntry ->
                    val streaks by streakViewModel.streaksWithCounts.collectAsState()
                    val workouts by workoutViewModel.workouts.collectAsState()
                    val sessions by workoutViewModel.allSessions.collectAsState()
                    DashboardEditScreen(
                        store = dashboardStore,
                        data = rememberDashboardData(workoutViewModel, streakViewModel, dashboardViewModel, dashboardStore, nutritionTargets),
                        streaks = streaks,
                        workouts = workouts,
                        modes = rememberDashboardModes(dashboardViewModel, sessions),
                        presetId = backStackEntry.arguments.intArg("presetId") ?: -1,
                        focusWidget = backStackEntry.arguments.intArg("widget") ?: -1,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.DashboardGraph.route,
                    arguments = listOf(
                        navArgument("presetId") { type = NavType.IntType },
                        navArgument("widgetId") { type = NavType.IntType }
                    )
                ) { backStackEntry ->
                    val presetId = backStackEntry.arguments.intArg("presetId") ?: -1
                    val widgetId = backStackEntry.arguments.intArg("widgetId") ?: -1
                    val sessions by workoutViewModel.allSessions.collectAsState()
                    DashboardGraphScreen(
                        widget = dashboardStore.preset(presetId)?.widgets?.firstOrNull { it.id == widgetId },
                        modes = rememberDashboardModes(dashboardViewModel, sessions),
                        onEdit = { id -> navigateTo(Destination.DashboardEdit.createRoute(presetId, id)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }

                composable(
                    route = Destination.ManageData.route,
                    arguments = listOf(
                        navArgument("app") {
                            type = NavType.StringType
                            defaultValue = "all"
                        },
                        navArgument("page") {
                            type = NavType.StringType
                            defaultValue = "delete"
                        }
                    )
                ) { backStackEntry ->
                    val manageVm: ManageDataViewModel =
                        viewModel(factory = ManageDataViewModel.factory(dataTransfer))
                    ManageDataScreen(
                        viewModel = manageVm,
                        initialApp = DataApp.fromId(backStackEntry.arguments.stringArg("app")),
                        initialPage = ManagePage.fromId(backStackEntry.arguments.stringArg("page")),
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }

                // ---- Workouts ----
                composable(Destination.Workouts.route) {
                    CompositionLocalProvider(
                        LocalOpenCustomExercise provides { navigateTo(Destination.CustomExerciseForm.createRoute(null)) }
                    ) {
                        WorkoutsScreen(
                            viewModel = workoutViewModel,
                            onOpenWorkout = { id ->
                                navigateTo(Destination.WorkoutDetail.createRoute(id))
                            },
                            onAddWorkout = {
                                navigateTo(Destination.WorkoutBuilder.createRoute(null))
                            },
                            onOpenSession = { id -> navigateTo(Destination.WorkoutSession.createRoute(id)) },
                            onOpenExercise = { id -> navigateTo(Destination.ExerciseViewer.createRoute(id)) },
                            onBack = goBack,
                            onHome = goHome,
                            onOpenSettings = openSettings
                        )
                    }
                }
                composable(Destination.WorkoutHistoryList.route) {
                    WorkoutHistoryListScreen(
                        viewModel = workoutViewModel,
                        onOpenWorkout = { id ->
                            navigateTo(Destination.WorkoutHistory.createRoute(id))
                        },
                        onOpenSession = { id ->
                            navigateTo(Destination.SessionDetail.createRoute(id))
                        },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.WorkoutHistory.route,
                    arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val workoutId = backStackEntry.arguments.longArg("workoutId") ?: -1L
                    // Freestyle has no workout-level graphs, so it gets no graph model.
                    val graphVm: WorkoutGraphViewModel? = if (workoutId == EMPTY_WORKOUT_ID) null else viewModel<WorkoutGraphViewModel>(
                        viewModelStoreOwner = backStackEntry,
                        factory = WorkoutGraphViewModel.factory(
                            trainingRepository, workoutId, workoutSettings.settings.value.trackRpe
                        )
                    )
                    WorkoutHistoryScreen(
                        workoutId = workoutId,
                        viewModel = workoutViewModel,
                        graphViewModel = graphVm,
                        useTargets = workoutSettings.settings.value.targetReps,
                        onOpenSession = { id ->
                            navigateTo(Destination.SessionDetail.createRoute(id))
                        },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.WorkoutDetail.route,
                    arguments = listOf(
                        navArgument("workoutId") { type = NavType.LongType },
                        navArgument("page") {
                            type = NavType.IntType
                            defaultValue = WorkoutDetailPage.WORKOUT
                        }
                    )
                ) { backStackEntry ->
                    val workoutId = backStackEntry.arguments.longArg("workoutId") ?: -1L
                    // One editor per screen instance: opening the workout again starts from
                    // the saved template, never from an earlier visit's unsaved edits.
                    val builderVm: BuilderViewModel = viewModel(
                        viewModelStoreOwner = backStackEntry,
                        factory = BuilderViewModel.factory(trainingRepository, workoutSettings)
                    )
                    val graphVm: WorkoutGraphViewModel = viewModel(
                        viewModelStoreOwner = backStackEntry,
                        factory = WorkoutGraphViewModel.factory(
                            trainingRepository, workoutId, workoutSettings.settings.value.trackRpe
                        )
                    )
                    CompositionLocalProvider(
                        LocalOpenCustomExercise provides { navigateTo(Destination.CustomExerciseForm.createRoute(null)) }
                    ) {
                        WorkoutDetailScreen(
                            workoutId = workoutId,
                            viewModel = workoutViewModel,
                            builderViewModel = builderVm,
                            graphViewModel = graphVm,
                            useTargets = workoutSettings.settings.value.targetReps,
                            initialPage = backStackEntry.arguments.intArg("page") ?: WorkoutDetailPage.WORKOUT,
                            onBack = goBack,
                            onHome = goHome,
                            onOpenSettings = openSettings,
                            onOpenSession = { id -> navigateTo(Destination.WorkoutSession.createRoute(id)) },
                            onViewExercise = { exId ->
                                navigateTo(Destination.ExerciseViewer.createRoute(exId))
                            },
                            onShare = { id -> navigateTo(FlexPreset.WORKOUT.route(a = id)) },
                            onSaveRecord = { name -> workoutViewModel.saveWorkoutRecord(workoutId, name) },
                            deleteTemplate = trainingRepository::deleteTemplate,
                            onDeleted = {
                                workoutViewModel.deleteWorkout(workoutId)
                                popToRoute(Destination.Workouts.route)
                            }
                        )
                    }
                }
                composable(
                    route = Destination.ExerciseViewer.route,
                    arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val exerciseId = backStackEntry.arguments.longArg("exerciseId") ?: -1L
                    ExerciseViewerScreen(
                        exerciseId = exerciseId,
                        viewModel = workoutViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onEdit = { id -> navigateTo(Destination.CustomExerciseForm.createRoute(id)) }
                    )
                }
                composable(
                    route = Destination.ExerciseProgress.route,
                    arguments = listOf(
                        navArgument("workoutId") { type = NavType.LongType },
                        navArgument("exerciseId") { type = NavType.LongType }
                    )
                ) { backStackEntry ->
                    val workoutId = backStackEntry.arguments.longArg("workoutId") ?: -1L
                    val exerciseId = backStackEntry.arguments.longArg("exerciseId") ?: -1L
                    ExerciseProgressScreen(
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        viewModel = workoutViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        useTargets = workoutSettings.settings.value.targetReps,
                        onShare = { navigateTo(FlexPreset.EXERCISE.route(a = workoutId, b = exerciseId)) }
                    )
                }
                composable(
                    route = Destination.WorkoutSession.route,
                    arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val workoutId = backStackEntry.arguments.longArg("workoutId") ?: -1L
                    val workoutName by produceState(initialValue = "", workoutId) {
                        value = if (workoutId == EMPTY_WORKOUT_ID) "Freestyle"
                        else workoutViewModel.getWorkout(workoutId)?.workout?.name.orEmpty()
                    }
                    val loggerVm: LoggerViewModel =
                        viewModel(factory = LoggerViewModel.factory(trainingRepository, workoutSettings))
                    WorkoutSessionScreen(
                        workoutId = workoutId,
                        workoutName = workoutName,
                        viewModel = loggerVm,
                        onFinished = goBack,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        // The summary takes the logger's place, so Back from it lands where Finish would.
                        onSummary = { historyId ->
                            navigateTo(
                                Destination.WorkoutSummary.createRoute(historyId),
                                popUpToRoute = Destination.WorkoutSession.route,
                                popUpInclusive = true
                            )
                        }
                    )
                }
                composable(
                    route = Destination.WorkoutSummary.route,
                    arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val sessionId = backStackEntry.arguments.longArg("sessionId") ?: -1L
                    val summaryVm: WorkoutSummaryViewModel = viewModel(
                        factory = WorkoutSummaryViewModel.factory(sessionId, trainingRepository, dao)
                    )
                    WorkoutSummaryScreen(
                        viewModel = summaryVm,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onShare = { aspect ->
                            navigateTo(FlexPreset.SESSION.route(a = sessionId, aspect = aspect))
                        },
                        onShareCompare = { thenId ->
                            navigateTo(FlexPreset.SESSION.route(a = sessionId, card = "then_vs_now", then = thenId))
                        }
                    )
                }
                composable(
                    route = Destination.SessionDetail.route,
                    arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val sessionId = backStackEntry.arguments.longArg("sessionId") ?: -1L
                    SessionDetailScreen(
                        sessionId = sessionId,
                        viewModel = workoutViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onShare = { navigateTo(FlexPreset.SESSION.route(a = sessionId)) }
                    )
                }
                composable(
                    route = Destination.WorkoutBuilder.route,
                    arguments = listOf(navArgument("workoutId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { backStackEntry ->
                    val workoutId = backStackEntry.arguments
                        .longArg("workoutId")
                        ?.takeIf { it != -1L }
                    // One builder per screen instance: it survives rotation, but opening the
                    // editor again starts from the saved template, never from an earlier session's edits.
                    val builderVm: BuilderViewModel = viewModel(
                        viewModelStoreOwner = backStackEntry,
                        factory = BuilderViewModel.factory(trainingRepository, workoutSettings)
                    )
                    // The name must be known before the screen starts (it seeds the text field).
                    val initialName by produceState<String?>(
                        initialValue = if (workoutId == null) "" else null,
                        workoutId
                    ) {
                        value = workoutId?.let { workoutViewModel.getWorkout(it)?.workout?.name.orEmpty() }.orEmpty()
                    }
                    initialName?.let { loadedName ->
                      CompositionLocalProvider(
                        LocalOpenCustomExercise provides { navigateTo(Destination.CustomExerciseForm.createRoute(null)) }
                      ) {
                        WorkoutBuilderScreen(
                            workoutId = workoutId,
                            initialName = loadedName,
                            viewModel = builderVm,
                            onSaveRecord = { name -> workoutViewModel.saveWorkoutRecord(workoutId, name) },
                            onDelete = if (workoutId == null) null else ({
                                workoutViewModel.deleteWorkout(workoutId)
                                popToRoute(Destination.Workouts.route)
                            }),
                            deleteTemplate = trainingRepository::deleteTemplate,
                            onDone = goBack,
                            onHome = goHome,
                            onOpenSettings = openSettings
                        )
                      }
                    }
                }

                composable(
                    route = Destination.MuscleStats.route,
                    arguments = listOf(navArgument("muscle") { type = NavType.StringType })
                ) { backStackEntry ->
                    val muscle = backStackEntry.arguments.stringArg("muscle")
                        ?.let { n -> Muscle.entries.firstOrNull { it.name == n } }
                    if (muscle != null) {
                        val statsVm: MuscleStatsViewModel = viewModel(
                            factory = MuscleStatsViewModel.factory(
                                trainingRepository, muscle, workoutSettings.settings.value.trackRpe
                            )
                        )
                        MuscleStatsScreen(
                            viewModel = statsVm,
                            onBack = goBack,
                            onHome = goHome,
                            onOpenSettings = openSettings
                        )
                    }
                }
                composable(Destination.Nutrition.route) {
                    val nutritionVm: NutritionViewModel = viewModel(
                        factory = NutritionViewModel.factory(
                            database.foodDao(), database.ingredientDao(), database.supplementDao(), database.bodyDao(), trainingRepository, workoutSettings.settings.value.trackRpe
                        )
                    )
                    NutritionScreen(
                        viewModel = nutritionVm,
                        targets = nutritionTargets,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.NutritionLog.route,
                    arguments = listOf(navArgument("meal") { type = NavType.StringType })
                ) { backStackEntry ->
                    val nutritionVm: NutritionViewModel = viewModel(
                        factory = NutritionViewModel.factory(
                            database.foodDao(), database.ingredientDao(), database.supplementDao(), database.bodyDao(), trainingRepository, workoutSettings.settings.value.trackRpe
                        )
                    )
                    NutritionScreen(
                        viewModel = nutritionVm,
                        targets = nutritionTargets,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        logMeal = backStackEntry.arguments.stringArg("meal")
                    )
                }
                composable(Destination.BodyHistory.route) {
                    val bodyVm: BodyViewModel = viewModel(factory = BodyViewModel.factory(database.bodyDao()))
                    BodyHistoryScreen(
                        viewModel = bodyVm,
                        onOpenComposition = { metric -> navigateTo(Destination.BodyCompositionHistory.createRoute(metric)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.BodyCompositionHistory.route,
                    arguments = listOf(navArgument("metric") { type = NavType.StringType })
                ) { entry ->
                    val bodyVm: BodyViewModel = viewModel(factory = BodyViewModel.factory(database.bodyDao()))
                    CompositionHistoryScreen(
                        metric = CompositionMetric.fromRouteId(entry.arguments.stringArg("metric")),
                        viewModel = bodyVm,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(Destination.Body.route) {
                    val bodyVm: BodyViewModel = viewModel(factory = BodyViewModel.factory(database.bodyDao()))
                    BodyScreen(
                        viewModel = bodyVm,
                        onOpenMuscle = { muscle -> navigateTo(Destination.MuscleStats.createRoute(muscle)) },
                        onOpenCompositionHistory = { metric -> navigateTo(Destination.BodyCompositionHistory.createRoute(metric)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.BodyPage.route,
                    arguments = listOf(navArgument("page") { type = NavType.IntType })
                ) { backStackEntry ->
                    val bodyVm: BodyViewModel = viewModel(factory = BodyViewModel.factory(database.bodyDao()))
                    BodyScreen(
                        viewModel = bodyVm,
                        onOpenMuscle = { muscle -> navigateTo(Destination.MuscleStats.createRoute(muscle)) },
                        onOpenCompositionHistory = { metric -> navigateTo(Destination.BodyCompositionHistory.createRoute(metric)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        initialPage = backStackEntry.arguments.intArg("page") ?: 1
                    )
                }
                composable(Destination.CustomExerciseList.route) {
                    val listVm: CustomExerciseListViewModel =
                        viewModel(factory = CustomExerciseListViewModel.factory(trainingRepository))
                    CustomExerciseListScreen(
                        viewModel = listVm,
                        onAdd = { navigateTo(Destination.CustomExerciseForm.createRoute(null)) },
                        onEdit = { id -> navigateTo(Destination.CustomExerciseForm.createRoute(id)) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.CustomExerciseForm.route,
                    arguments = listOf(navArgument("exerciseId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { backStackEntry ->
                    val editId = backStackEntry.arguments.longArg("exerciseId")?.takeIf { it != -1L }
                    val customVm: CustomExerciseFormViewModel =
                        viewModel(factory = CustomExerciseFormViewModel.factory(trainingRepository, editId))
                    CustomExerciseFormScreen(
                        viewModel = customVm,
                        onSaved = goBack,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }

                // ---- Routines ----
                composable(Destination.Routines.route) {
                    RoutinesScreen(
                        viewModel = streakViewModel,
                        onOpenStreak = { id -> navigateTo(Destination.StreakDetail.createRoute(id)) },
                        onAddStreak = { navigateTo(Destination.StreakEditor.createRoute()) },
                        onOpenRoutine = { id -> navigateTo(Destination.RoutineDetail.createRoute(id)) },
                        onAddRoutine = { navigateTo(Destination.RoutineEditor.createRoute()) },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.StreakEditor.route,
                    arguments = listOf(navArgument("streakId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { backStackEntry ->
                    StreakEditorScreen(
                        streakId = backStackEntry.arguments.longArg("streakId")?.takeIf { it != -1L },
                        viewModel = streakViewModel,
                        onDone = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.RoutineDetail.route,
                    arguments = listOf(navArgument("routineId") { type = NavType.LongType })
                ) { backStackEntry ->
                    RoutineDetailScreen(
                        routineId = backStackEntry.arguments.longArg("routineId") ?: -1L,
                        viewModel = streakViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onEdit = { id -> navigateTo(Destination.RoutineEditor.createRoute(id)) },
                        onSaveDay = { sId, date -> navigateTo(Destination.SavedDayDetail.createRoute(sId, date)) },
                        onOpenSavedDays = { sId -> navigateTo(Destination.SavedDaysForStreak.createRoute(sId)) }
                    )
                }
                composable(
                    route = Destination.RoutineEditor.route,
                    arguments = listOf(navArgument("routineId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { backStackEntry ->
                    val workouts by workoutViewModel.workouts.collectAsState()
                    RoutineEditorScreen(
                        routineId = backStackEntry.arguments.longArg("routineId")?.takeIf { it != -1L },
                        viewModel = streakViewModel,
                        workouts = workouts,
                        onDone = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.StreakDetail.route,
                    arguments = listOf(navArgument("streakId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val streakId = backStackEntry.arguments.longArg("streakId") ?: -1L
                    StreakDetailScreen(
                        streakId = streakId,
                        viewModel = streakViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onOpenSavedDays = {
                            navigateTo(Destination.SavedDaysForStreak.createRoute(streakId))
                        },
                        onSaveDay = { sId, date ->
                            navigateTo(Destination.SavedDayDetail.createRoute(sId, date))
                        },
                        onEdit = { s ->
                            val routineId = s.routineId
                            navigateTo(
                                if (routineId != null) Destination.RoutineEditor.createRoute(routineId)
                                else Destination.StreakEditor.createRoute(s.id)
                            )
                        }
                    )
                }
                composable(Destination.SavedDays.route) {
                    SavedDaysScreen(
                        viewModel = streakViewModel,
                        onOpenStreak = { id ->
                            navigateTo(Destination.SavedDaysForStreak.createRoute(id))
                        },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.SavedDaysForStreak.route,
                    arguments = listOf(navArgument("streakId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val streakId = backStackEntry.arguments.longArg("streakId") ?: -1L
                    SavedDaysForStreakScreen(
                        streakId = streakId,
                        viewModel = streakViewModel,
                        onOpenDay = { sId, date ->
                            navigateTo(Destination.SavedDayDetail.createRoute(sId, date))
                        },
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings
                    )
                }
                composable(
                    route = Destination.SavedDayDetail.route,
                    arguments = listOf(
                        navArgument("streakId") { type = NavType.LongType },
                        navArgument("date") { type = NavType.StringType }
                    )
                ) { backStackEntry ->
                    val streakId = backStackEntry.arguments.longArg("streakId") ?: -1L
                    val date = backStackEntry.arguments.stringArg("date") ?: ""
                    SavedDayDetailScreen(
                        streakId = streakId,
                        date = date,
                        viewModel = streakViewModel,
                        onDone = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onShare = { navigateTo(FlexPreset.STREAK_DAY.route(a = streakId, s = date)) }
                    )
                }

                // ---- Flex (share card maker) ----
                composable(
                    route = Destination.Flex.route,
                    arguments = listOf(
                        navArgument("preset") { type = NavType.StringType },
                        navArgument("a") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("b") {
                            type = NavType.LongType
                            defaultValue = -1L
                        },
                        navArgument("s") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("aspect") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("card") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("then") {
                            type = NavType.LongType
                            defaultValue = -1L
                        }
                    )
                ) { backStackEntry ->
                    val args = backStackEntry.arguments
                    FlexScreenHost(
                        preset = FlexPreset.fromId(args.stringArg("preset")),
                        a = args.longArg("a") ?: -1L,
                        b = args.longArg("b") ?: -1L,
                        s = args.stringArg("s") ?: "",
                        workoutViewModel = workoutViewModel,
                        streakViewModel = streakViewModel,
                        onBack = goBack,
                        onHome = goHome,
                        onOpenSettings = openSettings,
                        onEditPresets = { navigateTo(Destination.FlexSettings.createRoute()) },
                        onEditPreset = { id -> navigateTo(Destination.FlexSettings.createRoute(id)) },
                        aspect = FlexAspect.entries.firstOrNull { it.name == args.stringArg("aspect") },
                        card = args.stringArg("card") ?: "",
                        then = args.longArg("then") ?: -1L
                    )
                }
            }
            }
          }
        }
    }
}
