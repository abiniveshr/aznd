package com.ashrdev.aznd

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.manage.DataApp
import com.ashrdev.aznd.data.manage.DataRegistry
import com.ashrdev.aznd.data.manage.DataTransfer
import com.ashrdev.aznd.ui.common.share.FlexAspect
import com.ashrdev.aznd.ui.common.share.FlexPreset
import com.ashrdev.aznd.ui.common.share.FlexScreen
import com.ashrdev.aznd.ui.common.share.FlexSettingsScreen
import com.ashrdev.aznd.ui.common.share.route
import com.ashrdev.aznd.ui.home.HomeScreen
import com.ashrdev.aznd.ui.dashboard.DashboardGraphScreen
import com.ashrdev.aznd.ui.dashboard.DashboardSettingsScreen
import com.ashrdev.aznd.ui.dashboard.DashboardEditScreen
import com.ashrdev.aznd.ui.dashboard.rememberDashboardData
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.dashboard.DashboardViewModel
import com.ashrdev.aznd.ui.dashboard.rememberDashboardModes
import com.ashrdev.aznd.ui.manage.LocalDataTransfer
import com.ashrdev.aznd.ui.manage.LocalManageData
import com.ashrdev.aznd.ui.manage.ManageDataLauncher
import com.ashrdev.aznd.ui.manage.ManageDataScreen
import com.ashrdev.aznd.ui.manage.ManageDataViewModel
import com.ashrdev.aznd.ui.manage.ManagePage
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.settings.PerformanceScreen
import com.ashrdev.aznd.ui.settings.PerformanceStore
import com.ashrdev.aznd.ui.settings.SettingsScreen
import com.ashrdev.aznd.ui.settings.AppearanceScreen
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.ui.workout.builder.BuilderViewModel
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseFormScreen
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.workout.EMPTY_WORKOUT_ID
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.ui.body.BodyViewModel
import com.ashrdev.aznd.ui.nutrition.NutritionScreen
import com.ashrdev.aznd.ui.nutrition.NutritionViewModel
import com.ashrdev.aznd.ui.body.BodyScreen
import com.ashrdev.aznd.ui.body.BodyHistoryScreen
import com.ashrdev.aznd.ui.body.CompositionHistoryScreen
import com.ashrdev.aznd.ui.body.CompositionMetric
import com.ashrdev.aznd.ui.workout.exercise.ExerciseViewerScreen
import com.ashrdev.aznd.ui.workout.exercise.LocalOpenCustomExercise
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseFormViewModel
import com.ashrdev.aznd.ui.workout.stats.MuscleStatsScreen
import com.ashrdev.aznd.ui.workout.stats.MuscleStatsViewModel
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseListScreen
import com.ashrdev.aznd.ui.workout.exercise.CustomExerciseListViewModel
import com.ashrdev.aznd.ui.workout.session.ActiveWorkoutNotification
import com.ashrdev.aznd.ui.workout.session.LoggerViewModel
import com.ashrdev.aznd.ui.workout.builder.WorkoutBuilderScreen
import com.ashrdev.aznd.ui.workout.session.WorkoutSessionScreen
import com.ashrdev.aznd.ui.workout.summary.WorkoutSummaryScreen
import com.ashrdev.aznd.ui.workout.summary.WorkoutSummaryViewModel
import com.ashrdev.aznd.ui.streaks.SavedDayDetailScreen
import com.ashrdev.aznd.ui.streaks.SavedDaysForStreakScreen
import com.ashrdev.aznd.ui.streaks.SavedDaysScreen
import com.ashrdev.aznd.ui.streaks.StreakDetailScreen
import com.ashrdev.aznd.ui.streaks.StreakEditorScreen
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.streaks.StreakViewModelFactory
import com.ashrdev.aznd.ui.routines.RoutineDetailScreen
import com.ashrdev.aznd.ui.routines.RoutineEditorScreen
import com.ashrdev.aznd.ui.routines.RoutinesScreen
import com.ashrdev.aznd.data.routines.TrackingSource
import com.ashrdev.aznd.reminders.ReminderScheduler
import com.ashrdev.aznd.ui.theme.ThemeHost
import com.ashrdev.aznd.ui.theme.ThemeStore
import com.ashrdev.aznd.ui.workout.stats.ExerciseProgressScreen
import com.ashrdev.aznd.ui.workout.history.WorkoutHistoryListScreen
import com.ashrdev.aznd.ui.workout.history.SessionDetailScreen
import com.ashrdev.aznd.ui.workout.history.WorkoutHistoryScreen
import com.ashrdev.aznd.ui.workout.WorkoutsScreen
import com.ashrdev.aznd.ui.common.GraphRangeStore
import com.ashrdev.aznd.ui.common.LocalGraphRangeStore
import com.ashrdev.aznd.ui.workout.stats.WorkoutGraphViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModelFactory
import com.ashrdev.aznd.ui.workout.WorkoutDetailPage
import com.ashrdev.aznd.ui.workout.WorkoutDetailScreen
import kotlinx.coroutines.delay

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
        super.onCreate(savedInstanceState)
        // Not after a rotation or restore: the same intent would navigate again.
        if (savedInstanceState == null) readResumeIntent(intent)
        enableEdgeToEdge()
        PerformanceStore.init(this)
        ThemeStore.init(this)
        val database = AppDatabase.getInstance(this)
        val dao = database.workoutDao()
        val streakDao = database.streakDao()
        val trainingRepository = TrainingRepository(
            database.exerciseDao(), database.templateDao(), database.sessionDao(),
            bodyweight = RoomBodyweightProvider(database.bodyDao()), legacy = dao,
            onActiveSessionChanged = { ActiveWorkoutNotification.syncAsync(applicationContext) }
        )
        val workoutSettings = WorkoutSettingsStore(this)
        val graphRange = GraphRangeStore(this)
        val nutritionTargets = NutritionTargetsStore(this)
        val dashboardStore = DashboardStore(this)
        val trackingSource = TrackingSource(streakDao, database.routineDao(), dao, database.foodDao(), database.bodyDao())
        ReminderScheduler.syncAsync(applicationContext)
        // Removes or refreshes a notification left behind by a process that died.
        ActiveWorkoutNotification.syncAsync(applicationContext)
        val dataTransfer = DataTransfer(DataRegistry.create(this, database, trainingRepository, nutritionTargets))
        setContent {
            ThemeHost {
                CompositionLocalProvider(LocalGraphRangeStore provides graphRange) {
                  val navController = rememberNavController()
                  val workoutViewModel: WorkoutViewModel =
                      viewModel(factory = WorkoutViewModelFactory(dao, trainingRepository))
                  val streakViewModel: StreakViewModel = viewModel(
                      factory = StreakViewModelFactory(
                          streakDao, database.routineDao(), database.reminderDao(), trackingSource
                      ) { ReminderScheduler.syncAsync(applicationContext) }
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
                              top.arguments?.getLong("workoutId") == running.workoutId
                          if (!onTop) {
                              // The session screen may sit deeper in the back stack: pop back to it instead of pushing a duplicate.
                              val existing = runCatching { navController.getBackStackEntry(Destination.WorkoutSession.route) }.getOrNull()
                              val deeper = existing != null && existing.arguments?.getLong("workoutId") == running.workoutId
                              if (!(deeper && popToRoute(Destination.WorkoutSession.route))) {
                                  navigateTo(Destination.WorkoutSession.createRoute(running.workoutId))
                              }
                          }
                      } else {
                          navigateTo(Destination.Workouts.route)
                      }
                      resumeSessionId = null
                  }

                  // Shared by every screen's bottom bar.
                  val goBack: () -> Unit = {
                      if (settled() && navController.previousBackStackEntry != null) {
                          navController.popBackStack()
                      }
                  }
                  val goHome: () -> Unit = { if (popToRoute(Destination.Home.route)) homeSignal++ }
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

                  CompositionLocalProvider(
                      LocalManageData provides manageLauncher,
                      LocalDataTransfer provides dataTransfer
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
                                onNavigate = { route -> navigateTo(route) }
                            )
                        }
                        composable(Destination.Settings.route) {
                            SettingsScreen(
                                onBack = goBack,
                                onHome = goHome,
                                onOpenSettings = openSettings,
                                onOpenAppearance = { navigateTo(Destination.Appearance.route) },
                                onOpenDashboard = { navigateTo(Destination.DashboardSettings.route) },
                                onOpenFlex = { navigateTo(Destination.FlexSettings.createRoute()) },
                                onOpenPerformance = { navigateTo(Destination.Performance.route) },
                                workoutSettings = workoutSettings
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
                            FlexSettingsScreen(
                                openPresetId = backStackEntry.arguments?.getLong("preset") ?: -1L,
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
                                presetId = backStackEntry.arguments?.getInt("presetId") ?: -1,
                                focusWidget = backStackEntry.arguments?.getInt("widget") ?: -1,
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
                            val presetId = backStackEntry.arguments?.getInt("presetId") ?: -1
                            val widgetId = backStackEntry.arguments?.getInt("widgetId") ?: -1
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
                                initialApp = DataApp.fromId(backStackEntry.arguments?.getString("app")),
                                initialPage = ManagePage.fromId(backStackEntry.arguments?.getString("page")),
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
                            val workoutId = backStackEntry.arguments?.getLong("workoutId") ?: -1L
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
                            val workoutId = backStackEntry.arguments?.getLong("workoutId") ?: -1L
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
                                    initialPage = backStackEntry.arguments?.getInt("page") ?: WorkoutDetailPage.WORKOUT,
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
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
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
                            val workoutId = backStackEntry.arguments?.getLong("workoutId") ?: -1L
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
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
                            val workoutId = backStackEntry.arguments?.getLong("workoutId") ?: -1L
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
                            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: -1L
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
                            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: -1L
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
                                ?.getLong("workoutId")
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
                            val muscle = backStackEntry.arguments?.getString("muscle")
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
                                metric = CompositionMetric.fromRouteId(entry.arguments?.getString("metric")),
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
                                initialPage = backStackEntry.arguments?.getInt("page") ?: 1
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
                            val editId = backStackEntry.arguments?.getLong("exerciseId")?.takeIf { it != -1L }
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
                                streakId = backStackEntry.arguments?.getLong("streakId")?.takeIf { it != -1L },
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
                                routineId = backStackEntry.arguments?.getLong("routineId") ?: -1L,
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
                                routineId = backStackEntry.arguments?.getLong("routineId")?.takeIf { it != -1L },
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
                            val streakId = backStackEntry.arguments?.getLong("streakId") ?: -1L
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
                            val streakId = backStackEntry.arguments?.getLong("streakId") ?: -1L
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
                            val streakId = backStackEntry.arguments?.getLong("streakId") ?: -1L
                            val date = backStackEntry.arguments?.getString("date") ?: ""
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
                            FlexScreen(
                                preset = FlexPreset.fromId(args?.getString("preset")),
                                a = args?.getLong("a") ?: -1L,
                                b = args?.getLong("b") ?: -1L,
                                s = args?.getString("s") ?: "",
                                workoutViewModel = workoutViewModel,
                                streakViewModel = streakViewModel,
                                onBack = goBack,
                                onHome = goHome,
                                onOpenSettings = openSettings,
                                onEditPresets = { navigateTo(Destination.FlexSettings.createRoute()) },
                                onEditPreset = { navigateTo(Destination.FlexSettings.createRoute(it.id)) },
                                aspect = FlexAspect.entries.firstOrNull { it.name == args?.getString("aspect") },
                                card = args?.getString("card") ?: "",
                                then = args?.getLong("then") ?: -1L
                            )
                        }
                    }
                  }
                }
            }
        }
    }
}
