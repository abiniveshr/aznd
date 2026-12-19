package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.data.body.RoomBodyweightProvider
import com.ashrdev.aznd.data.streaks.parseMilestones
import com.ashrdev.aznd.data.workout.TrainingRepository
import com.ashrdev.aznd.data.workout.WorkoutSettingsStore
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.nutrition.MacroStats
import com.ashrdev.aznd.domain.streaks.computeStreakStats
import com.ashrdev.aznd.domain.workout.E1rmCalculator
import com.ashrdev.aznd.domain.workout.LoggedSetData
import com.ashrdev.aznd.domain.workout.SessionStatsCalculator
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.dashboard.DashboardSeries
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.streaks.streakGraphModes
import com.ashrdev.aznd.ui.workout.stats.allSessionSetPoints
import com.ashrdev.aznd.ui.workout.stats.buildSessionE1rmPoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Every series the metrics of FlexMetrics.kt are made of, as [FlexGraphSeries] for the Graph card: the dashboard's series (same ids as the
 * dashboard's own graph modes), each exercise's estimated 1RM and best set over time, and each streak's progress and runs.
 * Read straight from the app's database (the same sources the dashboard reads) off the main thread. Each [FlexMetricSource] has one
 * loader below; a series carries the id its metric says ([FlexMetric.seriesKey]) and is tagged with its metric and subject.
 */
internal object FlexGraphLoader {
    /** One of the app's graphs as a series (the app's [GraphMode] and its points, without the readout details). */
    fun series(mode: GraphMode, id: String, label: String, group: String, subjectName: String = ""): FlexGraphSeries =
        FlexGraphSeries(
            id = id, label = label, unit = mode.unit, bars = mode.style == GraphStyle.BARS, group = group,
            points = mode.points.map { FlexChartPoint(it.timeMs, it.value) }, startAtZero = mode.startAtZero, subjectName = subjectName
        )

    suspend fun load(db: AppDatabase, settings: SettingsFactory, streaks: StreakViewModel): List<FlexGraphSeries> = withContext(Dispatchers.Default) {
        val repository = TrainingRepository(
            db.exerciseDao(), db.templateDao(), db.sessionDao(),
            bodyweight = RoomBodyweightProvider(db.bodyDao()), legacy = db.workoutDao()
        )
        val rows = runCatching { repository.loggedSetData() }.getOrDefault(emptyList())
        val out = ArrayList<FlexGraphSeries>()
        for (source in FlexMetricSource.entries) {
            out += when (source) {
                FlexMetricSource.DASHBOARD -> dashboardSeries(settings, db, repository, rows)
                FlexMetricSource.EXERCISE_HISTORY -> exerciseSeries(db, rows)
                FlexMetricSource.STREAKS -> streakSeries(streaks)
            }
        }
        out.map { it.tagged() }
    }

    /** The dashboard's variables, with its ids. */
    private suspend fun dashboardSeries(
        settings: SettingsFactory, db: AppDatabase, repository: TrainingRepository, rows: List<LoggedSetData>
    ): List<FlexGraphSeries> = runCatching {
        val food = db.foodDao().observeAll().first()
        val weights = db.bodyDao().observeWeights().first()
        val measurements = db.bodyDao().observeMeasurements().first()
        val sessions = db.workoutDao().getSessions().first()
        val trackRpe = WorkoutSettingsStore(settings).settings.value.trackRpe
        val burnt = MacroStats.burntByDay(
            SessionStatsCalculator.all(rows, repository.statsExercises(), E1rmCalculator(rpeTracking = trackRpe))
        )
        DashboardSeries.modes(food, weights, measurements, sessions, burnt).map { series(it, it.id, it.label, "") }
    }.getOrDefault(emptyList())

    /** Estimated 1RM and best set of every exercise with history. */
    private suspend fun exerciseSeries(db: AppDatabase, rows: List<LoggedSetData>): List<FlexGraphSeries> = runCatching {
        val byExercise = rows.groupBy { it.exerciseId }
        val found = ArrayList<FlexGraphSeries>()
        for (ex in db.exerciseDao().allOnce()) {
            val own = byExercise[ex.id] ?: continue
            val points = buildSessionE1rmPoints(allSessionSetPoints(ex, own))
            if (points.isEmpty()) continue
            val oneRm = FlexMetrics.byId("e1rm")?.seriesId(ex.name) ?: continue
            val topSet = FlexMetrics.byId("top_set")?.seriesId(ex.name) ?: continue
            found += FlexGraphSeries(
                id = oneRm, label = "${ex.name} 1RM", unit = "kg", bars = false, group = "",
                points = points.map { FlexChartPoint(it.startedAt, it.e1rm) }, startAtZero = false, subjectName = ex.name
            )
            found += FlexGraphSeries(
                id = topSet, label = "${ex.name} best set", unit = "kg", bars = false, group = "",
                points = points.map { FlexChartPoint(it.startedAt, it.topSetWeight) }, startAtZero = false, subjectName = ex.name
            )
        }
        found.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    /** Each streak's progress and runs (the subject is the streak's id). */
    private suspend fun streakSeries(streaks: StreakViewModel): List<FlexGraphSeries> = runCatching {
        val out = ArrayList<FlexGraphSeries>()
        val today = todayDayKey()
        val tracks = streaks.snapshot.value?.tracks.orEmpty()
        for (snap in streaks.streakSnapshots()) {
            val st = snap.streak
            val track = tracks[st.id]
            val breaks: Set<String> = track?.tracked?.breaks ?: streaks.breaksForStreak(st.id).first().toSet()
            val asOf = track?.tracked?.asOf ?: today
            val milestones = parseMilestones(st.milestones)
            val stats = computeStreakStats(st.startDate, breaks, milestones, asOf)
            streakGraphModes(stats, milestones).forEach { m ->
                val metric = FlexMetrics.all.firstOrNull { it.source == FlexMetricSource.STREAKS && it.seriesKey.endsWith(":${m.id}") }
                val id = metric?.seriesId(st.id.toString()) ?: return@forEach
                out += series(m, id, "${st.name} ${m.label.lowercase()}", "", subjectName = st.name)
            }
        }
        out
    }.getOrDefault(emptyList())
}
