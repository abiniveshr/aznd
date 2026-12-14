package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.data.AppDatabase
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.startOfDayMillis
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.SessionWithSets
import com.ashrdev.aznd.data.workout.SetMode
import com.ashrdev.aznd.domain.streaks.displayDate
import com.ashrdev.aznd.domain.streaks.epochDayOfMillis
import com.ashrdev.aznd.domain.streaks.parseKey
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import com.ashrdev.aznd.ui.workout.stats.SessionE1rmPoint
import com.ashrdev.aznd.ui.workout.stats.allSessionSetPoints
import com.ashrdev.aznd.ui.workout.stats.buildSessionE1rmPoints
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Bindings: what each card of a poster shows when it is exported (the Use screen's data choices).
// A binding is separate from the card's spec: "Update preset to current" saves the layout and the
// card options, never these choices. The binding types and the rules for empty cards are in FlexSlots.kt.
// ---------------------------------------------------------------------------------------------

/** The two days the sides of a Before / after container end on, and whether they are sessions' days ([bySession]) or the ends of two windows. */
private class FlexSideDays(val after: Int, val before: Int, val bySession: Boolean, val earlier: List<Int> = emptyList())

/** The most sessions a before / after card reads to break a window down by exercise or muscle group (the newest). */
private const val MAX_WINDOW_SESSIONS = 40

/** Remembers each preset's last data choices (per preset id, per card id). SharedPreferences, one JSON string per preset. */
object FlexBindingStore {
    private const val FILE = "flex_bindings"

    private fun key(presetId: Long) = "bindings_$presetId"

    fun load(settings: SettingsFactory, presetId: Long): FlexBindings {
        val raw = settings.open(FILE).getStringOrNull(key(presetId)) ?: return emptyMap()
        return runCatching {
            val arr = JSONObject(raw).getJSONArray("cards")
            val out = LinkedHashMap<Int, FlexBinding>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out[o.getInt("id")] = bindingFromJson(o)
            }
            out as FlexBindings
        }.getOrDefault(emptyMap())
    }

    fun save(settings: SettingsFactory, presetId: Long, bindings: FlexBindings) {
        val arr = JSONArray()
        bindings.forEach { (id, b) -> arr.put(bindingToJson(b).put("id", id)) }
        settings.open(FILE).putString(key(presetId), JSONObject().put("cards", arr).toString())
    }
}

// ---------------------------------------------------------------------------------------------
// The library: the user's real data the data choices (FlexDataChoice) pick from.
// ---------------------------------------------------------------------------------------------

/** [id] is the workout (template) id, as the WORKOUT share route's `a`. */
data class FlexWorkoutInfo(val id: Long, val name: String, val exerciseCount: Int)

/** [latestNoteDay] is the day key ("yyyy-MM-dd") of [latestNote]; both null when the streak has no note. */
data class FlexStreakInfo(val id: Long, val name: String, val current: Int, val longest: Int, val latestNote: String?, val latestNoteDay: String?)

/** [group] is "Workouts" | "Streaks" | "Body"; [dateMs] is the workout's start, or the start of the streak day. */
data class FlexPhotoInfo(val uri: String, val label: String, val group: String, val dateMs: Long)

/** The user's real data to choose from; load once per Flex visit, off the main thread. */
class FlexLibrary(
    val sessions: List<FlexSessionInfo>,     // newest first
    val exercisesWithData: List<Exercise>,   // data Exercise entity (what ExerciseSearchScreen takes), A-Z
    val workouts: List<FlexWorkoutInfo>,     // saved workouts (templates), most recently used first
    val streaks: List<FlexStreakInfo>,       // by current run, longest first
    val photos: List<FlexPhotoInfo>,         // newest first
    val graphs: List<FlexGraphSeries>,
    val calendars: List<FlexCalendarSource>,
    /** Template exercise id (the EXERCISE share route's `b`) to its name. */
    val templateExerciseNames: Map<Long, String> = emptyMap()
) {
    companion object {
        const val GROUP_WORKOUTS = "Workouts"
        const val GROUP_STREAKS = "Streaks"
        const val GROUP_BODY = "Body"

        /** How long a hot flow that starts empty is waited for. */
        private const val WAIT_MS = 600L

        suspend fun load(db: AppDatabase, settings: SettingsFactory, workout: WorkoutViewModel, streaks: StreakViewModel): FlexLibrary =
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val sessionsJob = async { runCatching { FlexContentLoader.allSessions(workout) }.getOrDefault(emptyList()) }
                    val workoutsJob = async {
                        runCatching { withTimeoutOrNull(WAIT_MS) { workout.workouts.first { it.isNotEmpty() } } ?: workout.workouts.value }
                            .getOrDefault(emptyList())
                    }
                    val catalogJob = async {
                        runCatching { withTimeoutOrNull(WAIT_MS) { workout.catalogExercises.first { it.isNotEmpty() } } ?: workout.catalogExercises.value }
                            .getOrDefault(emptyList())
                    }
                    val withDataJob = async {
                        runCatching { withTimeoutOrNull(WAIT_MS) { workout.exerciseIdsWithData.first { it.isNotEmpty() } } ?: workout.exerciseIdsWithData.value }
                            .getOrDefault(emptySet())
                    }
                    val graphsJob = async { runCatching { FlexGraphLoader.load(db, settings, streaks) }.getOrDefault(emptyList()) }
                    val snapshotsJob = async { runCatching { streaks.streakSnapshots() }.getOrDefault(emptyList()) }

                    val rawSessions = sessionsJob.await().sortedByDescending { it.session.startedAt }
                    val workouts = workoutsJob.await()
                    val catalog = catalogJob.await()
                    val dataIds = withDataJob.await()
                    val snapshots = snapshotsJob.await().sortedByDescending { it.longest }.sortedByDescending { it.current }

                    val sessions = rawSessions.map { s -> sessionInfo(s) }

                    // Exercises with at least one logged set: the app's own "has data" ids, else a match by name on the logged sets.
                    val loggedNames = rawSessions.flatMapTo(HashSet()) { s -> s.sets.map { it.exerciseName.lowercase() } }
                    val withData = (if (dataIds.isNotEmpty()) catalog.filter { it.id in dataIds } else catalog.filter { it.name.lowercase() in loggedNames })
                        .sortedBy { it.name.lowercase() }

                    val lastUsed = HashMap<Long, Long>()
                    rawSessions.forEach { s -> if (s.session.workoutId !in lastUsed) lastUsed[s.session.workoutId] = s.session.startedAt }
                    val workoutInfos = workouts
                        .map { FlexWorkoutInfo(it.workout.id, it.workout.name, it.exercises.size) to (lastUsed[it.workout.id] ?: 0L) }
                        .sortedWith(compareByDescending<Pair<FlexWorkoutInfo, Long>> { it.second }.thenBy { it.first.name.lowercase() })
                        .map { it.first }
                    val templateNames = HashMap<Long, String>()
                    workouts.forEach { w -> w.exercises.forEach { templateNames[it.exercise.id] = it.exercise.name } }

                    // Streaks: their latest note, and the photos of their saved days.
                    val streakInfos = ArrayList<FlexStreakInfo>()
                    val photos = ArrayList<FlexPhotoInfo>()
                    val today = todayDayKey()
                    val calendars = ArrayList<FlexCalendarSource>()
                    for (snap in snapshots) {
                        val st = snap.streak
                        val days = runCatching { streaks.savedDaysForStreak(st.id).first() }.getOrDefault(emptyList())
                        val note = days.filter { it.remark.isNotBlank() }.maxByOrNull { it.date }
                        streakInfos += FlexStreakInfo(st.id, st.name, snap.current, snap.longest, note?.remark, note?.date)
                        days.filter { it.photoUri != null }.forEach { d ->
                            val ms = runCatching { parseKey(d.date).startOfDayMillis() }.getOrDefault(d.savedAt)
                            photos += FlexPhotoInfo(d.photoUri.orEmpty(), "${st.name} · ${displayDate(d.date)}", GROUP_STREAKS, ms)
                        }
                        runCatching { FlexContentLoader.streakSource(streaks, st.id, st.name, st.startDate, today) }.getOrNull()?.let { calendars += it }
                    }
                    FlexContentLoader.workoutDays(rawSessions)?.let { calendars += it }
                    rawSessions.filter { it.session.photoUri != null }.forEach { s ->
                        photos += FlexPhotoInfo(
                            s.session.photoUri.orEmpty(), "${s.session.workoutName} · ${FlexContentLoader.date(s.session.startedAt)}",
                            GROUP_WORKOUTS, s.session.startedAt
                        )
                    }
                    // Body photos: the body screens store none today, so the "Body" group stays empty.

                    FlexLibrary(
                        sessions = sessions, exercisesWithData = withData, workouts = workoutInfos, streaks = streakInfos,
                        photos = photos.sortedByDescending { it.dateMs }, graphs = graphsJob.await(), calendars = calendars,
                        templateExerciseNames = templateNames
                    )
                }
            }

        private fun sessionInfo(s: SessionWithSets) = FlexSessionInfo(
            id = s.session.id,
            name = s.session.workoutName,
            startedAt = s.session.startedAt,
            volumeKg = s.sets.filter { it.mode == SetMode.REPS }.sumOf { it.weight * it.value },
            exerciseNames = s.sets.sortedBy { it.orderIndex }.map { it.exerciseName }.distinct(),
            workoutId = s.session.workoutId.takeIf { it > 0L }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Defaults
// ---------------------------------------------------------------------------------------------

/**
 * Starting values for a poster whose data is all filled in at once: [remembered] (last time's) unless [share] gives this card a
 * context; sessions default to the latest workout. Only cards that need data (see [dataNeed]) get an entry. The Use screen no longer
 * starts from these (a card with no data is an empty slot, see [isUnfilled]); the Then vs now share and the titles of a screen
 * share still do.
 *
 * Cards of the same data need get DIFFERENT defaults (a share context that pins a card still wins, remembered values win where
 * they are valid), in poster (block) order:
 *  - Workout stats SESSION cards: the last gets the latest session, the ones before it the earlier sessions of the SAME workout
 *    as that workout (else the earlier sessions): "then vs now".
 *  - Exercises cards: the j-th follows the j-th Session card when there are as many of each, else the nearest Session card before
 *    it; with no Session card they follow the rule above among themselves.
 *  - The cards of a group ([FlexBlock.group]) count as one in the two rules above and all show the same session.
 *  - single-lift cards (One rep max / Top set with limit 1), when there are two or more: the top lift, the 2nd, ...
 *  - a Graph of two exercise metrics still to be asked: the same two lifts (the first two single-lift cards' picks, else the top two lifts).
 *  - a Streak calendar: the top streak (library.streaks[0]).
 */
fun defaultBindings(spec: FlexSpec, library: FlexLibrary, remembered: FlexBindings, share: FlexShareContext?): FlexBindings {
    val out = LinkedHashMap<Int, FlexBinding>()
    val src = share?.source
    val ctxSession = if (src == FlexPreset.SESSION) library.sessions.firstOrNull { it.id == share.a } else null
    val ctxWorkout = if (src == FlexPreset.WORKOUT) library.workouts.firstOrNull { it.id == share.a } else null
    val ctxExercise = if (src == FlexPreset.EXERCISE) library.templateExerciseNames[share.b]?.takeIf { it.isNotBlank() } else null
    val ctxStreak = if (src == FlexPreset.STREAK_DAY) library.streaks.firstOrNull { it.id == share.a } else null
    val ctxDay = if (ctxStreak != null) share?.s?.takeIf { it.isNotBlank() } else null
    val ctxDayMs = ctxDay?.let { runCatching { parseKey(it).startOfDayMillis() }.getOrNull() }

    val streakIds = library.streaks.map { it.id }.toSet()
    val exerciseNames = library.exercisesWithData.map { it.name }.toSet()
    val newestNote = library.streaks.filter { it.latestNoteDay != null }.maxByOrNull { it.latestNoteDay.orEmpty() }
    val topStreak = library.streaks.firstOrNull()

    // Distinct sessions (only where no workout share pins them).
    val sessionFor = HashMap<Int, Long?>()
    if (ctxSession == null) {
        val latest = library.sessions.firstOrNull()
        val sameWorkout = latest?.workoutId?.let { r -> library.sessions.filter { it.workoutId == r } }.orEmpty()
        fun back(n: Int): Long? =
            (sameWorkout.getOrNull(n) ?: library.sessions.getOrNull(n) ?: latest)?.id
        fun chain(cards: List<FlexBlock>) = cards.forEachIndexed { i, c -> sessionFor[c.id] = back(cards.size - 1 - i) }
        val sessionCards = spec.blocks.filter { it.dataNeed() == FlexDataNeed.SESSION || it.dataNeed() == FlexDataNeed.SESSION_EXERCISES }
        // A group is one piece of data: one of its cards (its Session card if it has one) picks, the others take the same.
        val lead = HashMap<Int, Int>()
        for (members in sessionCards.filter { it.group != 0 }.groupBy { it.group }.values) {
            val first = members.firstOrNull { it.dataNeed() == FlexDataNeed.SESSION } ?: members.first()
            members.forEach { lead[it.id] = first.id }
        }
        val counted = sessionCards.filter { (lead[it.id] ?: it.id) == it.id }
        val statCards = counted.filter { it.dataNeed() == FlexDataNeed.SESSION }
        val exCards = counted.filter { it.dataNeed() == FlexDataNeed.SESSION_EXERCISES }
        chain(statCards)
        if (statCards.isEmpty()) chain(exCards)
        else exCards.forEachIndexed { j, c ->
            val at = spec.blocks.indexOf(c)
            val follow = if (exCards.size == statCards.size) statCards[j]
            else statCards.lastOrNull { spec.blocks.indexOf(it) < at } ?: statCards.first()
            sessionFor[c.id] = sessionFor[follow.id]
        }
        lead.forEach { (id, from) -> sessionFor[id] = sessionFor[from] }
    }

    // Distinct lifts: the top lifts by their best 1RM (the exercise series), else A-Z; single-lift cards take them in order.
    val ranked: List<String> = run {
        val withSeries = library.graphs.filter { it.metric == "e1rm" }
            .mapNotNull { g ->
                val name = g.subject.orEmpty()
                if (name in exerciseNames) name to (g.points.maxOfOrNull { it.value } ?: 0.0) else null
            }
            .sortedByDescending { it.second }.map { it.first }
        (withSeries + library.exercisesWithData.map { it.name }).distinct()
    }
    val singleLifts = spec.blocks.filter { it.dataNeed() == FlexDataNeed.LIFTS && it.limit == 1 && it.stat != FlexWorkoutStat.SESSION }
    val liftFor = HashMap<Int, String>()
    if (ctxExercise == null && ctxSession == null && singleLifts.size >= 2) {
        singleLifts.forEachIndexed { i, c ->
            val own = remembered[c.id]?.exerciseNames?.filter { it in exerciseNames }?.takeIf { it.isNotEmpty() }
            val pick = own?.firstOrNull() ?: ranked.getOrNull(i)
            if (pick != null) liftFor[c.id] = pick
        }
    }
    val pairLifts = (singleLifts.mapNotNull { liftFor[it.id] } + ranked).distinct().take(2)

    for (b in spec.blocks) {
        val need = b.dataNeed() ?: continue
        val last = remembered[b.id] ?: FlexBinding()
        out[b.id] = when (need) {
            FlexDataNeed.TITLE -> when {
                ctxSession != null -> FlexBinding(text = ctxSession.name, dateMs = ctxSession.startedAt)
                ctxExercise != null -> FlexBinding(text = ctxExercise)
                ctxWorkout != null -> FlexBinding(text = ctxWorkout.name)
                ctxStreak != null -> FlexBinding(text = ctxStreak.name, dateMs = ctxDayMs)
                else -> FlexBinding(text = last.text)           // the date is today unless the person picks one
            }
            FlexDataNeed.TEXT -> FlexBinding(text = last.text)
            FlexDataNeed.SESSION, FlexDataNeed.SESSION_EXERCISES ->
                FlexBinding(sessionId = if (ctxSession != null) ctxSession.id else if (b.id in sessionFor) sessionFor[b.id] else library.sessions.firstOrNull()?.id)
            FlexDataNeed.LIFTS -> FlexBinding(
                exerciseNames = if (ctxExercise != null) listOf(ctxExercise)
                else last.exerciseNames?.filter { it in exerciseNames }?.takeIf { it.isNotEmpty() }
                    ?: liftFor[b.id]?.let { listOf(it) }
            )
            FlexDataNeed.WORKOUT -> FlexBinding(
                workoutId = ctxWorkout?.id
                    ?: last.workoutId?.takeIf { id -> library.workouts.any { it.id == id } }
                    ?: library.workouts.firstOrNull()?.id
            )
            FlexDataNeed.STREAKS -> FlexBinding(
                streakIds = if (ctxStreak != null) listOf(ctxStreak.id)
                else last.streakIds?.filter { it in streakIds }?.takeIf { it.isNotEmpty() }
            )
            FlexDataNeed.GRAPH -> {
                // The metric is the card's; the subject is the shared item's. Two exercise lines still to be asked take the same
                // two lifts as the lift cards.
                val subjects = HashMap<FlexSubjectKind, String>()
                ctxExercise?.let { subjects[FlexSubjectKind.EXERCISE] = it }
                ctxStreak?.let { subjects[FlexSubjectKind.STREAK] = it.id.toString() }
                ctxWorkout?.let { subjects[FlexSubjectKind.WORKOUT] = it.id.toString() }
                var g = b.chosenGraph(last).withSubjects(subjects)
                val open = g.lines.filter { it.kind?.subject == FlexSubjectKind.EXERCISE && it.subject == null }
                if (ctxExercise == null && pairLifts.size == 2 && open.size == 2) {
                    var next = 0
                    g = g.copy(lines = g.lines.map { l -> if (l in open) l.copy(subject = pairLifts[next++]) else l })
                }
                FlexBinding(graph = g, time = last.time)
            }
            // A Before / after container asks once for its dates; one that holds session cards also starts on the session its screen is about, else the latest.
            FlexDataNeed.PERIOD ->
                if (b.type == FlexBlockType.COMPARE && spec.holdsSessions(b.id)) FlexBinding(time = last.time, sessionId = ctxSession?.id ?: library.sessions.firstOrNull()?.id)
                else FlexBinding(time = last.time)
            // A photo inside a container finds the picture nearest each side's date by itself (loadBoundContent); only a pick of the person is kept.
            FlexDataNeed.PHOTO -> if (b.parent != 0) FlexBinding(photoUri = last.photoUri, beforePhotoUri = last.beforePhotoUri) else {
                val own = when {
                    ctxSession != null -> library.photos.firstOrNull { it.group == FlexLibrary.GROUP_WORKOUTS && it.dateMs == ctxSession.startedAt && it.label.startsWith(ctxSession.name) }
                    ctxStreak != null && ctxDayMs != null -> library.photos.firstOrNull { it.group == FlexLibrary.GROUP_STREAKS && it.dateMs == ctxDayMs && it.label.startsWith(ctxStreak.name) }
                    else -> null
                }
                FlexBinding(photoUri = own?.uri ?: last.photoUri ?: library.photos.firstOrNull()?.uri)
            }
            FlexDataNeed.CALENDAR -> {
                // A streak calendar designed on sample data shows the top streak; one with a source the library lacks, the first source.
                val topKey = topStreak?.let { "streak:${it.id}" }?.takeIf { k -> library.calendars.any { it.key == k } }
                val c = last.cal ?: when {
                    b.cal.source.startsWith("streak:") && topKey != null -> b.cal.copy(source = topKey)
                    b.cal.source.isNotBlank() && library.calendars.none { s -> s.key == b.cal.source } ->
                        b.cal.copy(source = library.calendars.firstOrNull()?.key.orEmpty())
                    else -> null
                }
                FlexBinding(cal = if (ctxStreak != null) (c ?: b.cal).copy(source = "streak:${ctxStreak.id}") else c)
            }
            FlexDataNeed.DAY_NOTE -> when {
                ctxStreak != null -> FlexBinding(noteStreakId = ctxStreak.id, dayKey = ctxDay)
                else -> FlexBinding(
                    noteStreakId = last.noteStreakId?.takeIf { it in streakIds } ?: newestNote?.id ?: library.streaks.firstOrNull()?.id
                )
            }
        }
    }
    // Before / after cards of a group start on the same dates.
    return out.sharingGroupDates(spec)
}

// ---------------------------------------------------------------------------------------------
// Content for the choices
// ---------------------------------------------------------------------------------------------

/**
 * The poster's content for these choices: shared fields (graphs, calendars, today, the streak list) + per-card parts
 * ([FlexContent.parts]) that hold exactly what each card shows. Runs off the main thread.
 */
suspend fun loadBoundContent(
    spec: FlexSpec,
    choices: FlexBindings,
    library: FlexLibrary,
    workout: WorkoutViewModel,
    streaks: StreakViewModel,
    /** The streak day a share started from ("yyyy-MM-dd"), null for other shares: the date windows end on, if no session says otherwise. */
    shareDay: String? = null
): FlexContent = withContext(Dispatchers.Default) {
    // Before / after cards of a group share their dates, whatever the choices say (see sharingGroupDates).
    val bindings = choices.sharingGroupDates(spec)
    // Cards inside a Before / after container read the container's rules (see withInsideRules) and its dates; they are loaded after the cards of the poster.
    val ruled = spec.withInsideRules()
    val boxes = ruled.blocks.filter { it.enabled && it.type == FlexBlockType.COMPARE }.associateBy { it.id }
    // An empty slot (see isUnfilled) is not loaded: it has no data, and no other card may take its place.
    val cards = ruled.blocks.filter { it.enabled && it.parent == 0 && it.dataNeed() != null && !it.isUnfilled(bindings[it.id]) }
    val inside = ruled.blocks.filter { it.enabled && it.parent in boxes && !it.isUnfilled(bindings[it.id]) }
    // The containers that hold a session card: their session is the one the poster is about.
    val sessionBoxes = cards.filter { it.type == FlexBlockType.COMPARE && ruled.holdsSessions(it.id) }
    val today = todayDayKey()
    fun bindingOf(b: FlexBlock) = bindings[b.id] ?: FlexBinding()

    // Sessions (each loaded once), by the id a card chose, else the latest workout.
    val sessionCache = HashMap<Long, FlexContent?>()
    suspend fun sessionOf(id: Long?): FlexContent? {
        val use = id ?: library.sessions.firstOrNull()?.id ?: return null
        return sessionCache.getOrPut(use) { runCatching { workout.getSession(use) }.getOrNull()?.let { FlexContentLoader.sessionContent(it) } }
    }
    val sessionCards = cards.filter { it.dataNeed() == FlexDataNeed.SESSION || it.dataNeed() == FlexDataNeed.SESSION_EXERCISES } + sessionBoxes
    val primary = sessionCards.firstOrNull()?.let { sessionOf(bindingOf(it).sessionId) }

    val needStreaks = cards.any { it.type == FlexBlockType.STREAKS }
    val streakItems = if (needStreaks) {
        runCatching { streaks.streakSnapshots() }.getOrDefault(emptyList())
            .sortedByDescending { it.longest }.sortedByDescending { it.current }
            .map { FlexStreakItem(it.streak.id, it.streak.name, it.current, it.longest, it.streak.photoUri) }
    } else emptyList()

    val dayKey = cards.firstNotNullOfOrNull { bindingOf(it).dayKey }
    // Windows end on the date of what the poster is about: the streak day, else the latest session its cards show, else today.
    val sessionStarts = cards.mapNotNull { c -> bindingOf(c).sessionId?.let { id -> library.sessions.firstOrNull { it.id == id }?.startedAt } }
    val anchorDay = flexAnchorKey(sessionStarts, dayKey ?: shareDay)
    val shared = FlexContent(
        kicker = "",
        title = "",
        dateText = FlexContentLoader.date(nowMillis()),
        streaks = streakItems,
        graphs = library.graphs,
        calendars = library.calendars,
        calendarDay = dayKey ?: anchorDay,
        anchorDay = anchorDay,
        calendarToday = today,
        photos = library.photos.map { FlexPhoto(it.uri, it.label) },
        photoUri = primary?.photoUri
    )

    // Lifts: the all-time best set per exercise (loaded when a card needs them).
    var globalLifts: List<FlexLiftItem>? = null
    suspend fun allLifts(): List<FlexLiftItem> =
        globalLifts ?: runCatching { FlexContentLoader.liftsFrom(workout.getTopExercises(40)) }.getOrDefault(emptyList()).also { globalLifts = it }
    val liftCache = HashMap<String, FlexLiftItem?>()
    suspend fun liftOf(name: String): FlexLiftItem? = liftCache.getOrPut(name) {
        val ex = library.exercisesWithData.firstOrNull { it.name == name }
        val best = ex?.let {
            runCatching {
                buildSessionE1rmPoints(allSessionSetPoints(it, workout.loggedSetsForExercise(it.id))).maxByOrNull { p -> p.e1rm }
            }.getOrNull()
        }
        best?.let { FlexLiftItem(name, it.topSetWeight, it.topSetReps, it.topSetRpe, it.e1rm, it.startedAt) }
            ?: allLifts().firstOrNull { it.name == name }
            ?: primary?.lifts?.firstOrNull { it.name == name }
    }

    // Before / after cards: both sides of every housing card (see FlexThen.kt). A session side covers a session, or its week / month; a window
    // side covers a date window. Window cards read sessions only for a breakdown (item) of Period totals, newest MAX_WINDOW_SESSIONS of them.
    val muscles = library.exercisesWithData.associate { it.name to flexMuscleLabel(it.primaryMuscle.name) }
    val muscleOf = { name: String -> muscles[name].orEmpty() }
    suspend fun sessionsIn(days: FlexDays): List<FlexContent> =
        library.sessions.filter { days.containsMs(it.startedAt) }.take(MAX_WINDOW_SESSIONS).mapNotNull { sessionOf(it.id) }
    val pointCache = HashMap<String, List<SessionE1rmPoint>>()
    /** The exact best set of each chosen exercise inside [days] (history, not the series); null when no exercise is chosen (the series decide). */
    suspend fun liftsIn(names: List<String>?, days: FlexDays): List<FlexLiftItem>? {
        if (names.isNullOrEmpty()) return null
        return names.mapNotNull { name ->
            val ex = library.exercisesWithData.firstOrNull { it.name == name } ?: return@mapNotNull null
            val points = pointCache.getOrPut(name) {
                runCatching { buildSessionE1rmPoints(allSessionSetPoints(ex, workout.loggedSetsForExercise(ex.id))) }.getOrDefault(emptyList())
            }
            points.filter { days.containsMs(it.startedAt) }.maxByOrNull { it.e1rm }
                ?.let { FlexLiftItem(name, it.topSetWeight, it.topSetReps, it.topSetRpe, it.e1rm, it.startedAt) }
        }
    }
    suspend fun housingSides(b: FlexBlock, v: FlexBinding): Map<Int, FlexContent> {
        val pair = b.pair ?: FlexPair()
        val time = b.housingTime(v)
        val gap = (time.compare ?: FLEX_HOUSING_GAP).gap
        if (b.housingKind == FlexHousingKind.SESSION) {
            val loaded = v.sessionId?.let { id -> runCatching { workout.getSession(id) }.getOrNull() }
            val nowInfo = library.sessions.firstOrNull { it.id == v.sessionId } ?: loaded?.let {
                FlexSessionInfo(it.session.id, it.session.workoutName, it.session.startedAt, 0.0, emptyList(), it.session.workoutId.takeIf { w -> w > 0L })
            } ?: return emptyMap()
            val nowDay = epochDayOfMillis(nowInfo.startedAt)
            val beforeInfo = b.housingBeforeSession(v, library.sessions, nowInfo)
            val beforeDay = beforeInfo?.let { epochDayOfMillis(it.startedAt) } ?: gap.from(nowDay)
            suspend fun around(day: Int, own: FlexSessionInfo?): List<FlexContent> =
                if (pair.per == FlexPer.SESSION) listOfNotNull(own?.let { sessionOf(it.id) }) else sessionsIn(flexPeriodDays(day, pair.per))
            val after = flexSessionSide(shared, b, FLEX_SIDE_AFTER, nowDay, around(nowDay, nowInfo), muscleOf)
            // The before side's exercises follow the after side's, so a row compares the same lift.
            val out = LinkedHashMap<Int, FlexContent>()
            out[b.id] = after
            out[-b.id] = flexFollowingExercises(flexSessionSide(shared, b, FLEX_SIDE_BEFORE, beforeDay, around(beforeDay, beforeInfo), muscleOf), after)
            // The points of a timeline further back: automatic sessions, none found leaves the side empty ("No data").
            for (k in 2 until pair.points) {
                val info = b.housingPointSession(v, library.sessions, nowInfo, k)
                val day = info?.let { epochDayOfMillis(it.startedAt) } ?: flexShift(nowDay, k * gap.length, gap.unit)
                out[flexPointKey(b.id, k)] = flexFollowingExercises(flexSessionSide(shared, b, FLEX_SIDE_BEFORE, day, around(day, info), muscleOf), after)
            }
            return out
        }
        val anchor = shared.anchor()
        suspend fun side(label: String, end: Int): FlexContent {
            val days = time.sideTime().sideDays(end)
            val breakdown = b.type == FlexBlockType.WORKOUT_STATS && b.stat == FlexWorkoutStat.PERIOD && pair.item != FlexPerItem.TOTAL
            val lifts = if (b.type == FlexBlockType.WORKOUT_STATS && b.dataNeed() == FlexDataNeed.LIFTS) liftsIn(v.exerciseNames, days) else null
            return flexWindowSide(shared, b, v, label, end, if (breakdown) sessionsIn(days) else emptyList(), muscleOf, lifts)
        }
        val out = LinkedHashMap<Int, FlexContent>()
        out[b.id] = side(FLEX_SIDE_AFTER, time.afterEnd(anchor))
        out[-b.id] = side(FLEX_SIDE_BEFORE, time.beforeEnd(anchor))
        for (k in 2 until pair.points) out[flexPointKey(b.id, k)] = side(FLEX_SIDE_BEFORE, time.pointEnd(k, anchor))
        return out
    }

    // Before / after containers: the two days their sides end on (the session's day and the one before it, else the ends of the two windows).
    val dayCache = HashMap<Int, FlexSideDays>()
    suspend fun sideDaysOf(box: FlexBlock): FlexSideDays = dayCache.getOrPut(box.id) {
        val v = bindingOf(box)
        val time = box.housingTime(v)
        val anchor = shared.anchor()
        val bySession = ruled.holdsSessions(box.id)
        val id = if (bySession) v.sessionId ?: library.sessions.firstOrNull()?.id else null
        val nowInfo = id?.let { want ->
            library.sessions.firstOrNull { it.id == want } ?: runCatching { workout.getSession(want) }.getOrNull()?.let {
                FlexSessionInfo(it.session.id, it.session.workoutName, it.session.startedAt, 0.0, emptyList(), it.session.workoutId.takeIf { w -> w > 0L })
            }
        }
        val points = (box.pair ?: FlexPair()).points
        if (nowInfo == null) FlexSideDays(time.afterEnd(anchor), time.beforeEnd(anchor), false, (2 until points).map { time.pointEnd(it, anchor) })
        else {
            val nowDay = epochDayOfMillis(nowInfo.startedAt)
            val beforeInfo = box.housingBeforeSession(v, library.sessions, nowInfo)
            val gap = (time.compare ?: FLEX_HOUSING_GAP).gap
            // The points of a timeline further back follow the gap by themselves: the session nearest k gaps before, else the day itself.
            val earlier = (2 until points).map { k ->
                box.housingPointSession(v, library.sessions, nowInfo, k)?.let { epochDayOfMillis(it.startedAt) } ?: flexShift(nowDay, k * gap.length, gap.unit)
            }
            FlexSideDays(nowDay, beforeInfo?.let { epochDayOfMillis(it.startedAt) } ?: gap.from(nowDay), true, earlier)
        }
    }
    /** What a card inside [box] reads of the container's choices: its own subject choices, the container's session(s) and dates. */
    fun insideBinding(c: FlexBlock, box: FlexBlock): FlexBinding {
        val cv = bindingOf(box)
        return bindingOf(c).copy(sessionId = cv.sessionId ?: library.sessions.firstOrNull()?.id, beforeSessionId = cv.beforeSessionId, time = cv.time ?: box.time)
    }
    /** Both sides of a PHOTO inside [box]: the picture the person picked for a side, else the k-th nearest picture to the side's day (the k-th photo of the container takes the k-th nearest). */
    fun photoSides(c: FlexBlock, box: FlexBlock, v: FlexBinding): Map<Int, FlexContent> {
        val days = dayCache[box.id] ?: return emptyMap()
        val pool = library.photos.filter { it.group == FlexLibrary.GROUP_BODY }.ifEmpty { library.photos }
        val rank = ruled.photoRank(c)
        fun dayOf(p: FlexPhotoInfo) = epochDayOfMillis(p.dateMs)
        fun nearest(target: Int, not: String?): FlexPhotoInfo? =
            pool.filter { it.uri != not }.sortedWith(compareBy<FlexPhotoInfo> { abs(dayOf(it) - target) }.thenByDescending { it.dateMs })
                .distinctBy { it.uri }.getOrNull(rank)
        val after = v.photoUri?.let { u -> pool.firstOrNull { it.uri == u } ?: FlexPhotoInfo(u, "", "", 0L) } ?: nearest(days.after, null)
        val before = v.beforePhotoUri?.let { u -> pool.firstOrNull { it.uri == u } ?: FlexPhotoInfo(u, "", "", 0L) } ?: nearest(days.before, after?.uri)
        fun side(label: String, day: Int, p: FlexPhotoInfo?) =
            flexPhotoSide(shared, label, day, p?.uri, if (p != null && p.dateMs > 0L) flexDayText(dayOf(p), 0) else flexDayText(day, 0))
        val out = LinkedHashMap<Int, FlexContent>()
        out[c.id] = side(FLEX_SIDE_AFTER, days.after, after)
        out[-c.id] = side(FLEX_SIDE_BEFORE, days.before, before)
        // The earlier points of a timeline: the picture nearest each one's day that no later point uses.
        val used = listOfNotNull(after?.uri, before?.uri).toMutableList()
        days.earlier.forEachIndexed { i, day ->
            val p = pool.filter { it.uri !in used }.sortedWith(compareBy<FlexPhotoInfo> { abs(dayOf(it) - day) }.thenByDescending { it.dateMs })
                .distinctBy { it.uri }.getOrNull(rank)
            p?.let { used += it.uri }
            out[flexPointKey(c.id, i + 2)] = side(FLEX_SIDE_BEFORE, day, p)
        }
        return out
    }

    val parts = HashMap<Int, FlexContent>()
    for (b in cards) {
        val v = bindingOf(b)
        if (b.type == FlexBlockType.COMPARE) {
            val days = sideDaysOf(b)
            parts.putAll(flexContainerSides(shared, b, v, days.after, days.before, days.bySession, days.earlier))
            continue
        }
        if (b.isHousing) {
            parts.putAll(housingSides(b, v))
            continue
        }
        when (b.dataNeed()) {
            // The workout's name and day travel with the stats (the card's "Show session & date" line).
            FlexDataNeed.SESSION -> sessionOf(v.sessionId)?.let { parts[b.id] = shared.copy(stats = it.stats, title = it.title, dateText = it.dateText, kicker = spec.pairKicker(b)) }
            FlexDataNeed.SESSION_EXERCISES -> sessionOf(v.sessionId)?.let { parts[b.id] = shared.copy(exercises = it.exercises) }
            FlexDataNeed.LIFTS -> {
                val chosen = v.exerciseNames
                val lifts = when {
                    chosen != null && chosen.isNotEmpty() -> chosen.mapNotNull { liftOf(it) }
                    v.sessionId != null -> sessionOf(v.sessionId)?.lifts.orEmpty()   // a share from a session: that session's best sets
                    primary != null -> primary.lifts            // a poster about a workout: that workout's best sets
                    else -> allLifts()
                }
                parts[b.id] = shared.copy(lifts = lifts)
            }
            FlexDataNeed.WORKOUT -> {
                val id = v.workoutId ?: library.workouts.firstOrNull()?.id
                if (id != null) {
                    val r = runCatching { FlexContentLoader.workoutPlan(workout, id) }.getOrNull()
                    if (r != null) parts[b.id] = shared.copy(workoutPlan = r.workoutPlan)
                }
            }
            FlexDataNeed.STREAKS -> {
                val ids = v.streakIds
                if (ids != null && ids.isNotEmpty()) {
                    val byId = streakItems.associateBy { it.id }
                    parts[b.id] = shared.copy(streaks = ids.mapNotNull { byId[it] })
                }
            }
            FlexDataNeed.DAY_NOTE -> {
                val id = v.noteStreakId ?: library.streaks.firstOrNull { it.latestNote != null }?.id
                if (id != null) {
                    val day = runCatching {
                        v.dayKey?.let { streaks.getSavedDay(id, it) }
                            ?: streaks.savedDaysForStreak(id).first().filter { it.remark.isNotBlank() }.maxByOrNull { it.date }
                    }.getOrNull()
                    parts[b.id] = shared.copy(dayNote = day?.remark.orEmpty(), dateText = day?.let { displayDate(it.date) } ?: "")
                }
            }
            FlexDataNeed.PHOTO -> parts[b.id] = shared.copy(photoUri = v.photoUri ?: shared.photoUri)
            FlexDataNeed.TITLE -> parts[b.id] = titlePart(shared, v, cards, sessionBoxes, bindings, primary, library, workout, streaks)
            // Metric change reads a metric's series over its windows; a Graph card plots the shared series itself (see bound).
            FlexDataNeed.GRAPH -> if (b.type == FlexBlockType.WORKOUT_STATS) {
                metricPart(shared, b, v, library.sessions) { id: Long? -> sessionOf(id) }?.let { parts[b.id] = it }
            }
            FlexDataNeed.PERIOD -> {
                val time = v.time ?: b.time
                parts[b.id] = shared.copy(
                    stats = periodStats(library.graphs, time, shared.anchor()), title = "Activity", dateText = time.mainText(shared.anchor())
                )
            }
            else -> {}     // TEXT and CALENDAR read the shared fields; their choices live on the block (see bound)
        }
    }
    // The cards inside the containers: both sides each, from the container's dates and their own subject.
    for (c in inside) {
        val box = boxes.getValue(c.parent)
        sideDaysOf(box)
        val v = insideBinding(c, box)
        when {
            c.type == FlexBlockType.PHOTO -> parts.putAll(photoSides(c, box, v))
            c.housingKind != null -> {
                // The lifts and exercises the person chose are the card's keys, as they are when it is drawn (see bound).
                val keyed = when {
                    c.type == FlexBlockType.WORKOUT_STATS && c.dataNeed() == FlexDataNeed.LIFTS -> c.copy(keys = v.exerciseNames?.takeIf { it.isNotEmpty() })
                    c.type == FlexBlockType.EXERCISES -> c.copy(keys = v.exerciseNames?.takeIf { it.isNotEmpty() })
                    c.type == FlexBlockType.STREAKS -> c.copy(keys = v.streakIds?.takeIf { it.isNotEmpty() }?.map { "s$it" })
                    else -> c
                }
                parts.putAll(housingSides(keyed, v))
            }
            else -> {}
        }
    }
    shared.copy(parts = parts)
}

/**
 * A Metric change card's part: its stats (see [metricStats]), the metric's name and the window in words. Null when the series is missing.
 * Compared by Session ([FlexMeasure.SESSION]) it holds the exercise's sets in the two sessions instead ([FlexContent.setsCompare]); [load]
 * reads a session's content by its id.
 */
private suspend fun metricPart(
    shared: FlexContent, b: FlexBlock, v: FlexBinding, sessions: List<FlexSessionInfo>, load: suspend (Long?) -> FlexContent?
): FlexContent? {
    val line = b.metricLine(v) ?: return null
    val metric = line.kind ?: return null
    val time = v.time ?: b.time
    val anchor = shared.anchor()
    val exercise = line.subject
    if (b.hasMeasure && b.measureFor(v) == FlexMeasure.SESSION && exercise != null) {
        val pair = exerciseSessions(sessions, exercise, anchor, time.earlier(anchor)?.end)
        suspend fun side(info: FlexSessionInfo?): FlexSetsSide? {
            if (info == null) return null
            val item = load(info.id)?.exercises?.firstOrNull { it.name.equals(exercise, ignoreCase = true) } ?: return null
            return FlexSetsSide(FlexContentLoader.date(info.startedAt), item.sets)
        }
        val compare = FlexSetsCompare(exercise, side(pair.then), side(pair.now))
        return shared.copy(setsCompare = compare, title = exercise, dateText = time.compare?.gap?.label().orEmpty())
    }
    val series = shared.seriesOf(line) ?: return null
    return shared.copy(stats = metricStats(series, metric, time, anchor, v.focus ?: b.focus), title = series.label, dateText = time.mainText(anchor))
}

/** A title card's part: its kicker, default title (when the card has no text of its own) and date. */
private suspend fun titlePart(
    shared: FlexContent, v: FlexBinding, cards: List<FlexBlock>, sessionBoxes: List<FlexBlock>, bindings: FlexBindings, primary: FlexContent?,
    library: FlexLibrary, workout: WorkoutViewModel, streaks: StreakViewModel
): FlexContent {
    var kicker = ""
    var title = ""
    var subtitle = ""
    val workoutCard = cards.firstOrNull { it.dataNeed() == FlexDataNeed.WORKOUT }
    val noteCard = cards.firstOrNull { it.dataNeed() == FlexDataNeed.DAY_NOTE }
    // The poster's subject: a kicker and a default title only when it is about ONE session, workout, streak day or exercise.
    // Several different sessions or lifts (a comparison) have no single subject: no kicker.
    val sessionIds = (cards.filter { it.dataNeed() == FlexDataNeed.SESSION || it.dataNeed() == FlexDataNeed.SESSION_EXERCISES } + sessionBoxes)
        .map { bindings[it.id]?.sessionId ?: library.sessions.firstOrNull()?.id }.distinct()
    val liftNames = cards.filter { it.dataNeed() == FlexDataNeed.LIFTS }.map { bindings[it.id]?.exerciseNames.orEmpty() }
    val oneExercise = liftNames.isNotEmpty() && liftNames.all { it.size == 1 } && liftNames.map { it.first() }.distinct().size == 1
    val kinds = listOf(sessionIds.isNotEmpty(), workoutCard != null, noteCard != null).count { it }
    val single = kinds == 1 && sessionIds.size <= 1
    when {
        single && primary != null -> { kicker = "Session"; title = primary.title }
        single && workoutCard != null -> {
            val id = bindings[workoutCard.id]?.workoutId ?: library.workouts.firstOrNull()?.id
            val r = id?.let { runCatching { FlexContentLoader.workoutPlan(workout, it) }.getOrNull() }
            if (r != null) { kicker = "Workout"; title = r.title; subtitle = r.subtitle }
        }
        single && noteCard != null -> {
            val nb = bindings[noteCard.id]
            val id = nb?.noteStreakId ?: library.streaks.firstOrNull { it.latestNote != null }?.id
            val info = library.streaks.firstOrNull { it.id == id }
            if (info != null) {
                kicker = info.name
                val day = (nb?.dayKey ?: info.latestNoteDay)?.let { k -> runCatching { streaks.getSavedDay(info.id, k) }.getOrNull() }
                title = if (day != null) "Day ${day.streakCountAtSave}" else info.name
            }
        }
        kinds == 0 && oneExercise -> { kicker = "Exercise"; title = liftNames.first().first() }
        else -> title = "My progress"
    }
    val date = v.dateMs?.let { FlexContentLoader.date(it) } ?: shared.dateText
    return shared.copy(kicker = kicker, title = title, subtitle = subtitle, dateText = date)
}
