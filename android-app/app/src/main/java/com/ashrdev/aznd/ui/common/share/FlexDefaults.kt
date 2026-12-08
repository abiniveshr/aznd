package com.ashrdev.aznd.ui.common.share

import android.content.Context
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Assigned presets: a preset assigned to an app screen with a Share button ([FlexCardPreset.menus]) is listed when sharing from that
// screen. Such a preset is a "blueprint": a FlexSpec the person designs on sample data; opening it from the screen fills it with that
// screen's data (see [prepareScreenShare]). In a blueprint every Photo card is a slot: "the screen's photo #n" (the n-th photo card that
// is on, in card order); its own keys are only what the editor draws (a sample picture).
// ---------------------------------------------------------------------------------------------

/** The screen's name where the person picks screens (filter chips, the Assign dialog, preset names). */
fun FlexPreset.defaultsName(): String = when (this) {
    FlexPreset.HOME -> "Home"
    FlexPreset.SESSION -> "Workout session"
    FlexPreset.WORKOUT -> "Workout"
    FlexPreset.EXERCISE -> "Exercise"
    FlexPreset.STREAK_DAY -> "Streak day"
}

/**
 * This poster in blueprint form for a preset assigned to a screen: a Photo card is an empty slot (the shared item's picture
 * goes in it). A Graph card needs no change: it already fixes its kind of metric and leaves the subject to the screen.
 */
fun FlexSpec.asMenuBlueprint(): FlexSpec {
    val next = blocks.map { b ->
        when {
            b.type == FlexBlockType.PHOTO -> if (b.keys == null && b.text.isEmpty()) b else b.copy(keys = null, text = "")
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
 * card text / graph from the blueprint (an assigned preset), and the blueprint with a text card that has no text turned off.
 *
 * A card of a kind the screen does not supply gets no binding, so it opens as an empty slot ([isUnfilled]) the person fills in.
 * So does a card of a kind the screen supplies ([FlexPreset.supplies]) when the item has no data for it (a Photo card on a
 * session without a photo): its choice is cleared and it stays on, as an empty slot.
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
    /** Whether this screen fills the card's data itself (a Graph card: the subject of its metric); the title and text cards need none. */
    fun supplies(b: FlexBlock): Boolean =
        b.suppliedBy(source) || (b.type == FlexBlockType.COMPARE && source == FlexPreset.SESSION && all.holdsSessions(b.id))
    // The titles' names come from the defaults; every other card keeps only what the screen supplies (no "smart" defaults).
    val base = defaultBindings(all, library, emptyMap(), share).filter { (id, _) ->
        all.blocks.firstOrNull { it.id == id }?.let { b -> supplies(b) || b.dataNeed() == FlexDataNeed.TITLE } == true
    }
    val exerciseName = if (source == FlexPreset.EXERCISE) library.templateExerciseNames[share.b]?.takeIf { it.isNotBlank() } else null

    // The item's pictures in order: a workout's photo; a streak day's photo, then the streak's other pictures.
    val photos = withContext(Dispatchers.Default) { itemPhotos(share, workout, streaks) }
    // A photo inside a Before / after container is not a slot of the screen: it finds the pictures nearest each side's date by itself.
    val photoBlocks = all.blocks.filter { it.type == FlexBlockType.PHOTO && it.parent == 0 }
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
            FlexBlockType.PHOTO -> if (b.parent == 0) {
                val uri = photoOf[b.id]
                v = v.copy(photoUri = uri)
                nb = b.copy(keys = listOf(uri ?: FLEX_NO_PHOTO), text = "")
            }
            else -> {}
        }
        // A graph keeps its kind of metric; the screen's own item is its subject (the binding holds it, the preset does not).
        if (b.readsMetric && supplies(b)) v = v.copy(graph = b.graph.withSubjects(share.subjectsOf(exerciseName)))
        // The item is the screen's own, whether or not the library lists it.
        if (supplies(b)) when (source) {
            FlexPreset.SESSION -> v = v.copy(sessionId = share.a)
            FlexPreset.WORKOUT -> v = v.copy(workoutId = share.a)
            FlexPreset.EXERCISE ->
                if (b.type == FlexBlockType.WORKOUT_STATS && b.dataNeed() == FlexDataNeed.LIFTS) v = v.copy(exerciseNames = exerciseName?.let { listOf(it) })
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
    // A Then session card (Then vs now) shows the session of the same workout nearest to the Now session's date, a gap earlier.
    val following = bindings.followingNow(all, library.sessions)
    if (following !== bindings) following.forEach { (id, v) -> bindings[id] = v }
    // Before / after cards of a group share their dates.
    bindings.sharingGroupDates(all).also { linked -> if (linked !== bindings) linked.forEach { (id, v) -> bindings[id] = v } }
    val bound = all.copy(blocks = blocks)
    val content = loadBoundContent(context, bound, bindings, library, workout, streaks, shareDay = share.anchorDay())

    val finalBlocks = blocks.map { b ->
        val v = bindings.getValue(b.id)
        val part = content.forBlock(b.id)
        val hasData = when (b.type) {
            FlexBlockType.HEADER -> true
            FlexBlockType.TEXT -> b.text.isNotBlank()
            FlexBlockType.WORKOUT_STATS -> when (b.stat) {
                FlexWorkoutStat.SESSION, FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> part.stats.isNotEmpty()
                else -> part.lifts.isNotEmpty() && (source != FlexPreset.EXERCISE || exerciseName != null)
            }
            FlexBlockType.EXERCISES -> part.exercises.isNotEmpty()
            FlexBlockType.WORKOUT_PLAN -> part.workoutPlan.isNotEmpty()
            FlexBlockType.STREAKS -> !v.streakIds.isNullOrEmpty() && part.streaks.isNotEmpty()
            FlexBlockType.GRAPH -> hasGraphData(b, v, content)
            FlexBlockType.DAY_NOTE -> part.dayNote.isNotBlank()
            FlexBlockType.PHOTO -> v.photoUri != null || b.parent != 0
            FlexBlockType.CALENDAR -> part.calendars.isNotEmpty()
            FlexBlockType.MODEL -> false
            // A container stays on; its cards decide what it shows.
            FlexBlockType.COMPARE -> true
        }
        // A card of a kind the screen does not supply stays on as an empty slot, whatever the item holds.
        val slot = b.isUnfilled(v) && !supplies(b)
        // A card the screen supplies stays on too when the item has no data for it: with its choice cleared it is an empty slot.
        if (supplies(b) && !hasData) bindings[b.id] = v.withoutData(b)
        b.copy(enabled = wasOn[b.id] == true && (slot || hasData || supplies(b)))
    }
    // The 3D model never comes along; everything else keeps its place in the blueprint (and its tile in the layout).
    val spec = blueprint.copy(blocks = blueprint.blocks.map { orig -> finalBlocks.firstOrNull { it.id == orig.id } ?: orig.copy(enabled = false) })
    return FlexScreenShare(spec, bindings)
}

/** True when one of the graph's lines has points in the card's window. */
private fun hasGraphData(b: FlexBlock, v: FlexBinding, content: FlexContent): Boolean {
    val days = (v.time ?: b.time).main(content.anchor())
    return b.chosenGraph(v).lines.any { line -> content.seriesOf(line)?.inDays(days)?.isNotEmpty() == true }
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
