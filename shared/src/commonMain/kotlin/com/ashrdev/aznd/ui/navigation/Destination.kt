package com.ashrdev.aznd.ui.navigation

import com.ashrdev.aznd.data.manage.DataApp
import com.ashrdev.aznd.domain.workout.Muscle
import com.ashrdev.aznd.ui.manage.ManagePage
import com.ashrdev.aznd.ui.body.CompositionMetric

/*
 * Route map (what opens what). Back always returns to the screen you came from;
 * the Home button returns to the Dashboard page of the Home pager.
 *
 * Home (pager: History | Dashboard | Apps) - opens on Dashboard
 *  |- Workouts (pager: Exercises | Workouts | Split) -------- Workouts
 *  |     |- Workouts page: Start on a card ------------- WorkoutSession -- Finish --> WorkoutSummary (replaces the session; Share -- Flex)
 *  |     |                 a workout ------------------- WorkoutDetail (pager: Edit | Workout | Stats;
 *  |     |                                                 Stats has two vertical pages: the workout, its exercises)
 *  |     |                                                 |- Start ---- WorkoutSession
 *  |     |                                                 '- exercise -- ExerciseViewer
 *  |     |- Exercises page: an exercise ---------------- ExerciseViewer (pager: Tutorial | Exercise | Stats; Edit on custom exercises -> CustomExerciseForm)
 *  |     |                   + (top bar, every page) --- CustomExerciseForm (add)
 *  |     |- New Preset button (Workouts page; "Freestyle" beside it starts a session with no template) --------- WorkoutBuilder (Add exercise opens the picker,
 *  |     |                                                 which has "Add custom exercise" -> CustomExerciseForm)
 *  |     |- Split page: placeholder (workout split to come)
 *  |     '- session in progress ------------------------- WorkoutSession
 *  |- Routines (pager: Discipline | Routines | Streaks) -- Routines
 *  |     |- Routines page: a routine -------------------- RoutineDetail (pager: Progress | Details | Calendar; top bar Edit -- RoutineEditor)
 *  |     |- Routines page: Add routine ------------------ RoutineEditor (pager: Image | Routine | Goals)
 *  |     |- Streaks page: a streak ---------------------- StreakDetail (pager: Progress | Details | Calendar)
 *  |     |                                                   |- top bar Edit -- StreakEditor (or RoutineEditor for a routine's streak)
 *  |     |                                                   |- Details page: Saved days -- SavedDaysForStreak -- SavedDayDetail
 *  |     |                                                   '- Details page: Save today -- SavedDayDetail
 *  |     |- Streaks page: Add streak -------------------- StreakEditor (pager: Images | Streak | Goals)
 *  |     '- Discipline page: placeholder (level system to come)
 *  |- Nutrition (pager: Graphs | Today | Edit) --------- Nutrition
 *  |- Body (pager: Measurements | Strength | Composition) - Body
 *  |                     '- Strength page: a muscle ---- MuscleStats
 *  |- History page
 *  |    |- Workout History -- WorkoutHistoryList (pick a workout) -- WorkoutHistory (calendar) -- SessionDetail
 *  |    |                                                              '- Stats -- WorkoutDetail (Stats page)
 *  |    |- Body Stats History (pager: Measurements | Strength | Composition; only Composition has content yet)
 *  |    |     '- Composition: Bodyweight or Body fat -- BodyCompositionHistory (pager: Calendar | Graph | Logs)
 *  |    '- Saved Streaks ---- SavedDays (pick a streak) -- SavedDaysForStreak (calendar) -- SavedDayDetail
 *  '- Dashboard page: the active preset pages, scrolled vertically; each widget opens its screen;
 *                     tune button -> DashboardSettings (Look | Presets | Pages), long press ->
 *                     DashboardEdit (Tuning | Live tiling | placeholder),
 *                     graph widget -> DashboardGraph, 3D model widget -> BodyPage
 *
 * Flex (share card maker; pager: Presets | Saved): Flex in the pull-up bar on Home, and the Share button of SessionDetail,
 * WorkoutSummary, WorkoutDetail, ExerciseProgress and SavedDayDetail, each listing the presets assigned to that screen.
 *   Presets page: a preset -- the Use screen at once (empty cards to fill; its Share -- Export); top bar Edit -- FlexSettings
 * Settings -> Flex (FlexSettings, pager: Presets | Styles): make and edit presets and styles; a preset's menu has Use preset
 * (the same Use screen) and Assign (the screens whose Share lists it). Back from either Flex screen returns to the screen it was opened from.
 * Settings -> Me -> Body (pager: Muscle | Body | Fat): the figure every body model in the app shows.
 * Settings -> Appearance opens from the pull-up bar on every screen.
 * Manage data (Delete | Export | Import) opens from the pull-up bar on every screen: from Home,
 * Settings and Appearance it lists all data, from a screen inside an app it is pre-filtered to
 * that app (DataApp.fromRoute).
 */
sealed class Destination(val route: String) {
    object Home : Destination("home")
    object Settings : Destination("settings")
    object Appearance : Destination("appearance")
    /** Settings -> Flex; with a preset id (Edit preset on a Flex row) it opens that preset's editor at once. */
    object FlexSettings : Destination("flex_settings?preset={preset}") {
        fun createRoute(presetId: Long = -1L) = "flex_settings?preset=$presetId"
    }
    object ManageData : Destination("manage_data?app={app}&page={page}") {
        fun createRoute(app: DataApp?, page: ManagePage = ManagePage.DELETE) =
            "manage_data?app=${app?.id ?: "all"}&page=${page.id}"
    }

    object Workouts : Destination("workouts")
    object WorkoutHistoryList : Destination("workout_history_list")
    object WorkoutHistory : Destination("workout_history/{workoutId}") {
        fun createRoute(workoutId: Long) = "workout_history/$workoutId"
    }
    object WorkoutSession : Destination("workout_session/{workoutId}") {
        fun createRoute(workoutId: Long) = "workout_session/$workoutId"
    }
    object CustomExerciseList : Destination("custom_exercise_list")
    object MuscleStats : Destination("muscle_stats/{muscle}") {
        fun createRoute(muscle: Muscle) = "muscle_stats/${muscle.name}"
    }
    object CustomExerciseForm : Destination("custom_exercise_form?exerciseId={exerciseId}") {
        fun createRoute(exerciseId: Long?) = "custom_exercise_form?exerciseId=${exerciseId ?: -1}"
    }
    // [page]: which page it opens on (WorkoutDetailPage: EDIT, WORKOUT or STATS).
    object WorkoutDetail : Destination("workout_detail/{workoutId}?page={page}") {
        fun createRoute(workoutId: Long, page: Int = 1) = "workout_detail/$workoutId?page=$page"
    }
    object ExerciseProgress : Destination("exercise_progress/{workoutId}/{exerciseId}") {
        fun createRoute(workoutId: Long, exerciseId: Long) = "exercise_progress/$workoutId/$exerciseId"
    }
    object ExerciseViewer : Destination("exercise_viewer/{exerciseId}") {
        fun createRoute(exerciseId: Long) = "exercise_viewer/$exerciseId"
    }
    object WorkoutBuilder : Destination("workout_builder?workoutId={workoutId}") {
        fun createRoute(workoutId: Long?) = "workout_builder?workoutId=${workoutId ?: -1}"
    }
    object SessionDetail : Destination("session_detail/{sessionId}") {
        fun createRoute(sessionId: Long) = "session_detail/$sessionId"
    }

    /**
     * Flex, the share-card maker. [preset] is a FlexPreset id; a / b are ids and s a text key whose meaning
     * depends on the preset (see FlexPreset). Callers use FlexPreset.route(...), which also encodes [s].
     * [card] is the shipped key of a card preset and [then] a history session id: with both and [a] (the other session) Flex opens that
     * preset on its Use screen with those sessions bound (the "Then vs now" share of the workout summary).
     */
    object Flex : Destination("flex/{preset}?a={a}&b={b}&s={s}&aspect={aspect}&card={card}&then={then}") {
        fun createRoute(
            preset: String,
            a: Long = -1L,
            b: Long = -1L,
            s: String = "",
            aspect: String = "",
            card: String = "",
            then: Long = -1L
        ) = com.ashrdev.aznd.ui.common.share.flexRoutePath(preset, a, b, s, aspect, card, then)
    }

    object WorkoutSummary : Destination("workout_summary/{sessionId}") {
        fun createRoute(sessionId: Long) = "workout_summary/$sessionId"
    }

    object Routines : Destination("routines")
    object RoutineDetail : Destination("routine_detail/{routineId}") {
        fun createRoute(routineId: Long) = "routine_detail/$routineId"
    }
    object RoutineEditor : Destination("routine_editor?routineId={routineId}") {
        fun createRoute(routineId: Long = -1L) = "routine_editor?routineId=$routineId"
    }
    object Nutrition : Destination("nutrition")
    // Nutrition with the "Log meal" dialog already open on [meal] (a dashboard "Log food to a meal" shortcut).
    object NutritionLog : Destination("nutrition_log/{meal}") {
        fun createRoute(meal: String) = "nutrition_log/$meal"
    }
    object Body : Destination("body")
    object BodyPage : Destination("body_page/{page}") {
        fun createRoute(page: Int) = "body_page/$page"
    }
    object DashboardSettings : Destination("dashboard_settings")
    object Performance : Destination("performance")
    object BodyModelSettings : Destination("body_model_settings")
    object Me : Destination("me")
    object BodyShape : Destination("body_shape")
    // Edit mode for one dashboard page. [widget]: open its options on the Tuning page
    // (ADD_WIDGET: open the add-widget picker there); -1 opens on the live tiling.
    object DashboardEdit : Destination("dashboard_edit/{presetId}?widget={widget}") {
        const val ADD_WIDGET = -2
        fun createRoute(presetId: Int, widget: Int = -1) = "dashboard_edit/$presetId?widget=$widget"
    }
    object DashboardGraph : Destination("dashboard_graph/{presetId}/{widgetId}") {
        fun createRoute(presetId: Int, widgetId: Int) = "dashboard_graph/$presetId/$widgetId"
    }
    object BodyHistory : Destination("body_history")
    object BodyCompositionHistory : Destination("body_history_composition/{metric}") {
        fun createRoute(metric: CompositionMetric) = "body_history_composition/${metric.routeId}"
    }
    object StreakEditor : Destination("streak_editor?streakId={streakId}") {
        fun createRoute(streakId: Long = -1L) = "streak_editor?streakId=$streakId"
    }
    object StreakDetail : Destination("streak_detail/{streakId}") {
        fun createRoute(streakId: Long) = "streak_detail/$streakId"
    }
    object SavedDays : Destination("saved_days")
    object SavedDaysForStreak : Destination("saved_days_for_streak/{streakId}") {
        fun createRoute(streakId: Long) = "saved_days_for_streak/$streakId"
    }
    object SavedDayDetail : Destination("saved_day_detail/{streakId}/{date}") {
        fun createRoute(streakId: Long, date: String) = "saved_day_detail/$streakId/$date"
    }
}
