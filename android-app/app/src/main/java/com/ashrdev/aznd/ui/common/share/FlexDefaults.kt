package com.ashrdev.aznd.ui.common.share

import android.content.Context
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Menu presets: a preset flagged for an app screen with a Share button ([FlexCardPreset.menus]) is what sharing from that screen
// starts from; the flagged preset that is the screen's default opens first (see [FlexPresetStore.defaultFor]). Such a preset is a
// "blueprint": a FlexSpec the person designs on sample data; sharing from the screen fills it with that screen's data (see
// [prepareScreenShare]). In a blueprint every Photo card is a slot: "the screen's photo #n" (the n-th photo card that is on, in
// card order); its own keys are only what the editor draws (a sample picture).
// ---------------------------------------------------------------------------------------------

/** The screen's name where the person picks screens (filter chips, Menu screens dialog, preset names). */
fun FlexPreset.defaultsName(): String = when (this) {
    FlexPreset.HOME -> "Home"
    FlexPreset.SESSION -> "Session"
    FlexPreset.WORKOUT -> "Workout"
    FlexPreset.EXERCISE -> "Exercise"
    FlexPreset.STREAK_DAY -> "Streak day"
}

/** The card types a preset flagged for this screen may hold: the screen's own list plus Title and Text. */
fun FlexPreset.allowedTypes(): Set<FlexBlockType> = when (this) {
    FlexPreset.HOME -> setOf(FlexBlockType.HEADER, FlexBlockType.STREAKS, FlexBlockType.WORKOUT_STATS, FlexBlockType.PHOTO, FlexBlockType.TEXT)
    FlexPreset.SESSION -> setOf(FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.PHOTO, FlexBlockType.TEXT)
    FlexPreset.WORKOUT -> setOf(FlexBlockType.HEADER, FlexBlockType.WORKOUT_PLAN, FlexBlockType.TEXT)
    FlexPreset.EXERCISE -> setOf(FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.GRAPH, FlexBlockType.TEXT)
    FlexPreset.STREAK_DAY -> setOf(FlexBlockType.HEADER, FlexBlockType.PHOTO, FlexBlockType.DAY_NOTE, FlexBlockType.STREAKS, FlexBlockType.TEXT)
}

/** The stats a Workout stats card of this screen's blueprint may show (empty when the screen has no such card). */
fun FlexPreset.allowedStats(): List<FlexWorkoutStat> = when (this) {
    FlexPreset.SESSION -> listOf(FlexWorkoutStat.SESSION, FlexWorkoutStat.TOP_SET)
    FlexPreset.EXERCISE -> listOf(FlexWorkoutStat.ONE_RM, FlexWorkoutStat.TOP_SET)
    else -> emptyList()
}

/** The card types every one of [screens] can show (null for no screens: any type). */
fun menuAllowedTypes(screens: Set<FlexPreset>): Set<FlexBlockType>? =
    if (screens.isEmpty()) null else screens.map { it.allowedTypes() }.reduce { a, b -> a intersect b }

/** The Workout stats a preset flagged for [screens] may show: those every screen that limits them allows (null = all of them). */
fun menuAllowedStats(screens: Set<FlexPreset>): List<FlexWorkoutStat>? {
    val limited = screens.map { it.allowedStats() }.filter { it.isNotEmpty() }
    if (limited.isEmpty()) return null
    return limited.reduce { a, b -> a.filter { it in b } }.takeIf { it.isNotEmpty() }
}

/**
 * Why this poster cannot be flagged for [screen] ("Has a Graph card; Session can't show it."), null when it can: every card it
 * has must be a type of [FlexPreset.allowedTypes], and its Workout stats cards must use only [FlexPreset.allowedStats].
 */
fun FlexSpec.menuBlocker(screen: FlexPreset): String? {
    val name = screen.defaultsName()
    val allowed = screen.allowedTypes()
    blocks.firstOrNull { it.type !in allowed }?.let {
        val label = it.type.label
        val article = if (label.first().lowercaseChar() in "aeiou") "an" else "a"
        return "Has $article $label card; $name can't show it."
    }
    val stats = screen.allowedStats()
    if (stats.isNotEmpty()) {
        val bad = blocks.filter { it.type == FlexBlockType.WORKOUT_STATS && it.stat !in stats }.map { it.stat.label }.distinct()
        if (bad.isNotEmpty()) return "Uses stats $name can't show: ${bad.joinToString(", ")}."
    }
    return null
}

/** The blocks of this poster that [source] may hold, the poster reconciled; the poster itself when nothing is left out. */
fun FlexSpec.restrictedTo(source: FlexPreset): FlexSpec {
    val allowed = source.allowedTypes()
    val kept = blocks.filter { it.type in allowed }
    return (if (kept.size == blocks.size) this else copy(blocks = kept)).reconciled()
}

/**
 * This poster in blueprint form for a preset flagged for [screens]: a Photo card is an empty slot (the shared item's picture
 * goes in it) and, with Exercise among the screens, a Graph card plots "this exercise's 1RM" ([FLEX_SCREEN_EXERCISE_1RM]).
 */
fun FlexSpec.asMenuBlueprint(screens: Set<FlexPreset>): FlexSpec {
    val next = blocks.map { b ->
        when {
            b.type == FlexBlockType.PHOTO -> if (b.keys == null && b.text.isEmpty()) b else b.copy(keys = null, text = "")
            b.type == FlexBlockType.GRAPH && FlexPreset.EXERCISE in screens ->
                b.copy(graph = b.graph.copy(variables = listOf(FLEX_SCREEN_EXERCISE_1RM)))
            else -> b
        }
    }
    return if (next == blocks) this else copy(blocks = next)
}

// ---------------------------------------------------------------------------------------------
// Sharing from a screen
// ---------------------------------------------------------------------------------------------

/** The use screen's starting point when sharing from a screen: the poster spec and the data choices behind it. */
data class FlexScreenShare(val spec: FlexSpec, val bindings: FlexBindings)

/**
 * The use screen's starting point when sharing from a screen: bindings from the share context only (no remembered values),
 * card text / graph / calendar from the blueprint (the screen's flagged preset), and the blueprint with every card the item has no data for turned off.
 *
 * Cards the blueprint has off stay off, but get their bindings too, so the use screen can turn them on with data behind them.
 */
suspend fun prepareScreenShare(
    context: Context,
    blueprint: FlexSpec,
    share: FlexShareContext,
    library: FlexLibrary,
    workout: WorkoutViewModel,
    streaks: StreakViewModel
): FlexScreenShare {
    val source = share.source
    val wasOn = blueprint.blocks.associate { it.id to it.enabled }
    // Every card (except the 3D model) is bound as if on, so a card the blueprint or the data turned off has its data ready.
    val all = blueprint.copy(blocks = blueprint.blocks.filter { it.type != FlexBlockType.MODEL }.map { it.copy(enabled = true) })
    val base = defaultBindings(all, library, emptyMap(), share)
    val exerciseName = if (source == FlexPreset.EXERCISE) library.templateExerciseNames[share.b]?.takeIf { it.isNotBlank() } else null

    // The item's pictures in order: a workout's photo; a streak day's photo, then the streak's other pictures (as FlexContentLoader).
    val photos = withContext(Dispatchers.Default) { itemPhotos(share, workout, streaks) }
    val photoBlocks = all.blocks.filter { it.type == FlexBlockType.PHOTO }
    // Slots: the blueprint's photo cards that are on take the pictures first, the cards that are off the rest.
    val slotOrder = photoBlocks.filter { wasOn[it.id] == true } + photoBlocks.filter { wasOn[it.id] != true }
    val photoOf = HashMap<Int, String?>()
    slotOrder.forEachIndexed { i, b -> photoOf[b.id] = photos.getOrNull(i) }

    val bindings = LinkedHashMap<Int, FlexBinding>()
    val blocks = all.blocks.map { b ->
        var v = base[b.id] ?: FlexBinding()
        var nb = b
        when (b.type) {
            // The card's own text; a Title with none shows the item's name (what the defaults hold).
            FlexBlockType.HEADER -> v = v.copy(text = b.text.ifBlank { v.text.orEmpty() }.ifBlank { null })
            FlexBlockType.TEXT -> v = v.copy(text = b.text)
            FlexBlockType.GRAPH -> {
                val vars = b.graph.variables.mapNotNull { id ->
                    if (id != FLEX_SCREEN_EXERCISE_1RM) id
                    else exerciseName?.let { FlexGraphLoader.exerciseId(it) }?.takeIf { e -> library.graphs.any { it.id == e } }
                }
                val g = b.graph.copy(variables = vars)
                nb = b.copy(graph = g)
                v = v.copy(graph = g)
            }
            FlexBlockType.CALENDAR -> v = v.copy(cal = b.cal)
            FlexBlockType.PHOTO -> {
                val uri = photoOf[b.id]
                v = v.copy(photoUri = uri)
                nb = b.copy(keys = listOf(uri ?: FLEX_NO_PHOTO), text = "")
            }
            else -> {}
        }
        // The item is the screen's own, whether or not the library lists it.
        when (source) {
            FlexPreset.SESSION -> v = v.copy(sessionId = share.a)
            FlexPreset.WORKOUT -> v = v.copy(workoutId = share.a)
            FlexPreset.EXERCISE -> if (b.type == FlexBlockType.WORKOUT_STATS) v = v.copy(exerciseNames = exerciseName?.let { listOf(it) })
            FlexPreset.STREAK_DAY -> when (b.type) {
                FlexBlockType.STREAKS -> v = v.copy(streakIds = listOf(share.a))
                FlexBlockType.DAY_NOTE -> v = v.copy(noteStreakId = share.a, dayKey = share.s.takeIf { it.isNotBlank() })
                else -> {}
            }
            FlexPreset.HOME -> {}
        }
        bindings[b.id] = v
        nb
    }
    val bound = all.copy(blocks = blocks)
    val content = loadBoundContent(context, bound, bindings, library, workout, streaks)

    val finalBlocks = blocks.map { b ->
        val v = bindings.getValue(b.id)
        val part = content.forBlock(b.id)
        val hasData = when (b.type) {
            FlexBlockType.HEADER -> true
            FlexBlockType.TEXT -> b.text.isNotBlank()
            FlexBlockType.WORKOUT_STATS ->
                if (b.stat == FlexWorkoutStat.SESSION) part.stats.isNotEmpty()
                else part.lifts.isNotEmpty() && (source != FlexPreset.EXERCISE || exerciseName != null)
            FlexBlockType.EXERCISES -> part.exercises.isNotEmpty()
            FlexBlockType.WORKOUT_PLAN -> part.workoutPlan.isNotEmpty()
            FlexBlockType.STREAKS -> !v.streakIds.isNullOrEmpty() && part.streaks.isNotEmpty()
            FlexBlockType.GRAPH -> hasGraphData(b.graph, content)
            FlexBlockType.DAY_NOTE -> part.dayNote.isNotBlank()
            FlexBlockType.PHOTO -> v.photoUri != null
            FlexBlockType.CALENDAR -> part.calendars.isNotEmpty()
            FlexBlockType.MODEL -> false
        }
        b.copy(enabled = wasOn[b.id] == true && hasData)
    }
    // The 3D model never comes along; everything else keeps its place in the blueprint (and its tile in the layout).
    val spec = blueprint.copy(blocks = blueprint.blocks.map { orig -> finalBlocks.firstOrNull { it.id == orig.id } ?: orig.copy(enabled = false) })
    return FlexScreenShare(spec, bindings)
}

/** True when one of the graph's variables has points in its range. */
private fun hasGraphData(g: FlexGraphConfig, content: FlexContent): Boolean {
    val cutoff = g.range.days?.let { System.currentTimeMillis() - it * 86_400_000L }
    return g.variables.any { id ->
        content.graphs.firstOrNull { it.id == id }?.points?.any { cutoff == null || it.timeMs >= cutoff } == true
    }
}

/** The pictures of the shared item, in order (distinct uris). Empty for a workout and an exercise. */
private suspend fun itemPhotos(share: FlexShareContext, workout: WorkoutViewModel, streaks: StreakViewModel): List<String> = when (share.source) {
    FlexPreset.SESSION ->
        listOfNotNull(runCatching { workout.getSession(share.a)?.session?.photoUri }.getOrNull()?.takeIf { it.isNotBlank() })
    FlexPreset.STREAK_DAY -> {
        val own = runCatching { streaks.getSavedDay(share.a, share.s)?.photoUri }.getOrNull()?.takeIf { it.isNotBlank() }
        val others = runCatching { streaks.savedDaysForStreak(share.a).first() }.getOrDefault(emptyList())
            .filter { it.date != share.s && !it.photoUri.isNullOrBlank() }
            .sortedByDescending { it.date }
            .mapNotNull { it.photoUri }
        (listOfNotNull(own) + others).distinct()
    }
    else -> emptyList()
}
