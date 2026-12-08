package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.TileTree

// ---------------------------------------------------------------------------------------------
// What a card needs, what a screen supplies, and the cards that are still empty ("slots").
// Plain Kotlin (no Android), so the rules can be tested on the JVM; FlexBindings.kt loads the data and holds the store.
// ---------------------------------------------------------------------------------------------

/** What one card shows at export time; a null field = nothing chosen yet (see [FlexBlock.isUnfilled]). */
data class FlexBinding(
    val sessionId: Long? = null,            // EXERCISES, WORKOUT_STATS(SESSION); of a before / after card, its AFTER session
    /** A before / after card of a session: its BEFORE session while the comparison is unlinked ([FlexCompare.linked] false); null = the one nearest the gap before the after session (see [housingBeforeSession]). */
    val beforeSessionId: Long? = null,
    val exerciseNames: List<String>? = null,// WORKOUT_STATS(TOP_SET/ONE_RM): lifts, empty = Auto; EXERCISES: exercises within the session, null = all
    val workoutId: Long? = null,            // WORKOUT (a workout template's id)
    val streakIds: List<Long>? = null,      // STREAKS: empty = Auto
    val noteStreakId: Long? = null,         // DAY_NOTE: latest note of this streak (or the note of [dayKey])
    val photoUri: String? = null,           // PHOTO; inside a Before / after container: the AFTER side's picture, null = the one nearest the after date
    /** A PHOTO inside a Before / after container: the BEFORE side's picture, null = the one nearest the before date. */
    val beforePhotoUri: String? = null,
    val text: String? = null,               // TEXT text, HEADER title
    val dateMs: Long? = null,               // HEADER date, null = today
    val graph: FlexGraphConfig? = null,     // GRAPH, Metric change: the metric lines with their subjects, null = the card's own
    val time: FlexTime? = null,             // GRAPH, Period totals, Metric change, and any before / after card: the windows, null = the card's own
    val then: FlexCompare? = null,          // a Then session card: its gap, link and steps, null = the card's own
    val measure: FlexMeasure? = null,       // Metric change of an exercise: 1RM, best set or session, null = the card's own
    val focus: FlexFocus? = null,           // Metric change: which number leads, null = the card's own
    val cal: FlexCalendarSpec? = null,      // CALENDAR (source + period), null = the card's own
    /** DAY_NOTE and the calendar's month: the streak day a share started from ("yyyy-MM-dd"), null = the streak's latest note. */
    val dayKey: String? = null
)

typealias FlexBindings = Map<Int, FlexBinding>   // by FlexBlock.id

/** What a card needs the person to choose; the order of the entries is not the poster order. */
enum class FlexDataNeed { TITLE, TEXT, SESSION, SESSION_EXERCISES, LIFTS, WORKOUT, STREAKS, GRAPH, PHOTO, CALENDAR, DAY_NOTE, PERIOD }

/**
 * The choice this card asks for; null = nothing to choose: a disabled card, the 3D model (hidden until it is real), and a
 * photo card that shows one of its screen's own pictures (keys + [FLEX_SCREEN_PHOTO]; those are fixed by the preset).
 * An empty photo card ([FLEX_NO_PHOTO]) still needs its picture, so it is [FlexDataNeed.PHOTO].
 */
fun FlexBlock.dataNeed(): FlexDataNeed? {
    if (!enabled) return null
    // A card inside a Before / after container never asks for dates or a session: the container holds them (see [FlexBlock.parent]).
    if (parent != 0 && showsSession) return null
    return when (type) {
        FlexBlockType.HEADER -> FlexDataNeed.TITLE
        FlexBlockType.TEXT -> FlexDataNeed.TEXT
        FlexBlockType.STREAKS -> FlexDataNeed.STREAKS
        FlexBlockType.WORKOUT_STATS -> when (stat) {
            FlexWorkoutStat.SESSION -> FlexDataNeed.SESSION
            FlexWorkoutStat.PERIOD -> FlexDataNeed.PERIOD
            FlexWorkoutStat.METRIC -> FlexDataNeed.GRAPH
            else -> FlexDataNeed.LIFTS
        }
        FlexBlockType.EXERCISES -> FlexDataNeed.SESSION_EXERCISES
        FlexBlockType.WORKOUT_PLAN -> FlexDataNeed.WORKOUT
        FlexBlockType.GRAPH -> FlexDataNeed.GRAPH
        FlexBlockType.DAY_NOTE -> FlexDataNeed.DAY_NOTE
        FlexBlockType.PHOTO -> if (keys != null && text == FLEX_SCREEN_PHOTO) null else FlexDataNeed.PHOTO
        FlexBlockType.CALENDAR -> FlexDataNeed.CALENDAR
        FlexBlockType.MODEL -> null
        // A Before / after container asks once for its dates (the windows, see [FlexBinding.time]) and, when it holds session cards, its
        // session (see [FlexSpec.holdsSessions]): the dates have a default, so it is never an empty slot. Its cards ask only for their own subject.
        FlexBlockType.COMPARE -> FlexDataNeed.PERIOD
    }
}

/**
 * Where a share started (FlexScreen's preset/a/b/s). [a] / [b] / [s] mean what they do in [FlexPreset]:
 * SESSION a = session id; WORKOUT a = workout (template) id; EXERCISE a = workout id, b = the template's exercise id;
 * STREAK_DAY a = streak id, s = day key. HOME has none.
 */
data class FlexShareContext(val source: FlexPreset, val a: Long, val b: Long, val s: String)

// ---------------------------------------------------------------------------------------------
// What a screen supplies
// ---------------------------------------------------------------------------------------------

/**
 * The kinds of card data a share from this screen fills in by itself (the title and text cards need none and are not listed):
 *  - Workout session: the session ([FlexDataNeed.SESSION]), its exercises, its top sets ([FlexDataNeed.LIFTS] fed by the session) and its photo
 *  - Workout: the workout's plan
 *  - Exercise: that exercise's lifts
 *  - Streak day: the streak, its day note and its photo
 * Home supplies nothing. Any other card on a poster shared from a screen stays an empty slot until the person fills it.
 * A Graph card is not in this list: it is supplied when the screen supplies the kind of subject its metric asks for
 * ([suppliesSubjects], [suppliedBy]).
 */
fun FlexPreset.supplies(): Set<FlexDataNeed> = when (this) {
    FlexPreset.HOME -> emptySet()
    FlexPreset.SESSION -> setOf(FlexDataNeed.SESSION, FlexDataNeed.SESSION_EXERCISES, FlexDataNeed.LIFTS, FlexDataNeed.PHOTO)
    FlexPreset.WORKOUT -> setOf(FlexDataNeed.WORKOUT)
    FlexPreset.EXERCISE -> setOf(FlexDataNeed.LIFTS)
    FlexPreset.STREAK_DAY -> setOf(FlexDataNeed.STREAKS, FlexDataNeed.DAY_NOTE, FlexDataNeed.PHOTO)
}

/**
 * The kinds of subject a share from this screen fills into the graphs (see FlexMetrics.kt): the exercise of Exercise, the streak of Streak day,
 * the workout of Workout. A workout session supplies none yet (no metric is about a workout).
 */
fun FlexPreset.suppliesSubjects(): Set<FlexSubjectKind> = when (this) {
    FlexPreset.HOME, FlexPreset.SESSION -> emptySet()
    FlexPreset.WORKOUT -> setOf(FlexSubjectKind.WORKOUT)
    FlexPreset.EXERCISE -> setOf(FlexSubjectKind.EXERCISE)
    FlexPreset.STREAK_DAY -> setOf(FlexSubjectKind.STREAK)
}

/** Whether a share from [screen] fills this card by itself: its kind of data is supplied, or (a graph) its metric's kind of subject is. */
fun FlexBlock.suppliedBy(screen: FlexPreset): Boolean {
    val need = dataNeed() ?: return false
    if (readsMetric) return graph.lines.any { line -> line.kind?.let { it.asksSubject && it.subject in screen.suppliesSubjects() } == true }
    return need in screen.supplies()
}

/** The supplied data in words, for the reason under a screen that cannot be assigned ("the session, its exercises ..."). */
private fun FlexPreset.suppliesText(): String = when (this) {
    FlexPreset.HOME -> "nothing"
    FlexPreset.SESSION -> "the session, its exercises, its top sets or its photo"
    FlexPreset.WORKOUT -> "the workout's plan"
    FlexPreset.EXERCISE -> "the exercise's lifts or a graph of an exercise"
    FlexPreset.STREAK_DAY -> "the streak, its day note or its photo"
}

/**
 * Why this poster cannot be assigned to [screen] ("Needs a card for the workout's plan."), null when it can: it must have at
 * least one card on that shows data the screen supplies ([supplies]). Cards of other kinds do not matter.
 */
fun FlexSpec.assignBlocker(screen: FlexPreset): String? {
    if (blocks.any { it.suppliedBy(screen) }) return null
    return "Needs a card for ${screen.suppliesText()}."
}

/** The day windows end on for a share that is about a day (a streak day: its date), else null: the session or today decides ([flexAnchorKey]). */
fun FlexShareContext.anchorDay(): String? = if (source == FlexPreset.STREAK_DAY) s.takeIf { it.isNotBlank() } else null

/** The subjects this share holds, by kind: the shared exercise (when [exerciseName] is known), streak or workout. */
internal fun FlexShareContext.subjectsOf(exerciseName: String?): Map<FlexSubjectKind, String> = when (source) {
    FlexPreset.EXERCISE -> if (exerciseName != null) mapOf(FlexSubjectKind.EXERCISE to exerciseName) else emptyMap()
    FlexPreset.STREAK_DAY -> mapOf(FlexSubjectKind.STREAK to a.toString())
    FlexPreset.WORKOUT -> mapOf(FlexSubjectKind.WORKOUT to a.toString())
    else -> emptyMap()
}

/**
 * What a share from [source] puts in [block] from the share alone: the session, workout, exercise or streak (day) it started
 * on. Null when the screen supplies nothing for the card, or needs more than the share holds: a title's text and date, a
 * graph's own subject when the screen has none of that kind, and a photo come from the library and the item's pictures (see prepareScreenShare). [exerciseName] is
 * the shared exercise's name (the EXERCISE share's `b`, looked up by the caller).
 */
fun FlexShareContext.supplyFor(block: FlexBlock, exerciseName: String?): FlexBinding? {
    val need = block.dataNeed() ?: return null
    if (!block.suppliedBy(source)) return null
    if (block.readsMetric) return FlexBinding(graph = block.graph.withSubjects(subjectsOf(exerciseName)))
    return when (source) {
        FlexPreset.SESSION -> when (need) {
            FlexDataNeed.SESSION, FlexDataNeed.SESSION_EXERCISES, FlexDataNeed.LIFTS -> FlexBinding(sessionId = a)
            else -> null
        }
        FlexPreset.WORKOUT -> if (need == FlexDataNeed.WORKOUT) FlexBinding(workoutId = a) else null
        FlexPreset.EXERCISE ->
            if (need == FlexDataNeed.LIFTS && exerciseName != null) FlexBinding(exerciseNames = listOf(exerciseName)) else null
        FlexPreset.STREAK_DAY -> when (need) {
            FlexDataNeed.STREAKS -> FlexBinding(streakIds = listOf(a))
            FlexDataNeed.DAY_NOTE -> FlexBinding(noteStreakId = a, dayKey = s.takeIf { it.isNotBlank() })
            else -> null
        }
        FlexPreset.HOME -> null
    }
}

// ---------------------------------------------------------------------------------------------
// Empty cards (slots)
// ---------------------------------------------------------------------------------------------

/**
 * True when this card needs data and [binding] has none yet: the card is an empty slot (drawn like an empty photo card with a +).
 * A card that needs nothing (a title, a text) and a card that is off is never a slot. Null / empty lists are not the same:
 * an empty list of lifts or streaks is "Auto", a choice the person made; null is nothing chosen.
 */
fun FlexBlock.isUnfilled(binding: FlexBinding?): Boolean = when (dataNeed()) {
    null, FlexDataNeed.TITLE, FlexDataNeed.TEXT, FlexDataNeed.PERIOD -> false
    FlexDataNeed.SESSION, FlexDataNeed.SESSION_EXERCISES -> binding?.sessionId == null
    FlexDataNeed.LIFTS -> binding?.exerciseNames == null && binding?.sessionId == null
    FlexDataNeed.WORKOUT -> binding?.workoutId == null
    FlexDataNeed.STREAKS -> binding?.streakIds == null
    FlexDataNeed.GRAPH -> !chosenGraph(binding).isFilled
    // A photo inside a Before / after container picks the picture nearest each side's date by itself (see [FlexBinding.beforePhotoUri]).
    FlexDataNeed.PHOTO -> parent == 0 && binding?.photoUri.isNullOrBlank()
    FlexDataNeed.CALENDAR -> binding?.cal == null
    FlexDataNeed.DAY_NOTE -> binding?.noteStreakId == null
}

/**
 * Where the choice dialog of an empty card starts: nothing picked, except what the dialog itself shows as its first option and
 * the person confirms with Done: "Auto" for lifts and streaks, the card's own period for a calendar (when there are days to show),
 * and a graph starts as the preset made it: its metric fixed, its subject still to be asked.
 */
fun FlexBlock.startingChoice(hasCalendars: Boolean): FlexBinding = when (dataNeed()) {
    FlexDataNeed.LIFTS -> FlexBinding(exerciseNames = emptyList())
    FlexDataNeed.STREAKS -> FlexBinding(streakIds = emptyList())
    FlexDataNeed.GRAPH -> FlexBinding(graph = graph)
    FlexDataNeed.CALENDAR -> if (hasCalendars) FlexBinding(cal = cal) else FlexBinding()
    else -> FlexBinding()
}

/** These choices with what [b] needs taken out, so the card is an empty slot ([isUnfilled]) the person fills in. */
internal fun FlexBinding.withoutData(b: FlexBlock): FlexBinding = when (b.dataNeed()) {
    FlexDataNeed.SESSION, FlexDataNeed.SESSION_EXERCISES -> copy(sessionId = null, beforeSessionId = null)
    FlexDataNeed.LIFTS -> copy(sessionId = null, exerciseNames = null)
    FlexDataNeed.WORKOUT -> copy(workoutId = null)
    FlexDataNeed.STREAKS -> copy(streakIds = null)
    FlexDataNeed.GRAPH -> copy(graph = (graph ?: b.graph).let { g -> g.copy(lines = g.lines.map { it.copy(subject = null) }) })
    FlexDataNeed.DAY_NOTE -> copy(noteStreakId = null)
    FlexDataNeed.PHOTO -> copy(photoUri = null, beforePhotoUri = null)
    else -> this
}

/**
 * This card as an empty slot is drawn: an empty photo card ([FLEX_NO_PHOTO]), whatever the card is. A real photo card keeps its
 * look; any other card takes the plain one. The poster is laid out and exported with it, so the + / delete buttons the editor
 * puts over it never reach the picture.
 */
fun FlexBlock.asEmptySlot(): FlexBlock = copy(
    type = FlexBlockType.PHOTO,
    keys = listOf(FLEX_NO_PHOTO),
    text = "",
    variant = if (type == FlexBlockType.PHOTO) variant else 0,
    photoRatio = if (type == FlexBlockType.PHOTO) photoRatio else 0f
)

/** The ids of the cards of this poster that are empty slots for these choices. */
fun FlexSpec.emptyCards(bindings: FlexBindings): List<Int> = blocks.filter { it.isUnfilled(bindings[it.id]) }.map { it.id }

/** The poster without the cards [ids], taken out of the tiling too. The cards left in a group ([FlexBlock.group]) stay together. */
fun FlexSpec.withoutCards(ids: Set<Int>): FlexSpec {
    val rest = blocks.filter { it.id !in ids }
    return copy(blocks = rest, layout = layout?.let { TileTree.prune(it, rest.map { b -> b.id }.toSet()) })
}

// ---------------------------------------------------------------------------------------------
// The spec as drawn
// ---------------------------------------------------------------------------------------------

/**
 * The spec as drawn for these choices: an empty slot is drawn as an empty photo card ([asEmptySlot]); the other cards take
 * the binding fields that live on the block (text, graph, calendar, the chosen lifts / exercises / streaks as
 * [FlexBlock.keys], the photo as its key). A card with no choice that needs none is untouched; an empty list of lifts, exercises
 * or streaks means Auto / all and clears the keys of a list card.
 */
fun FlexSpec.bound(bindings: FlexBindings): FlexSpec = copy(blocks = blocks.map { b ->
    if (b.isUnfilled(bindings[b.id])) return@map b.asEmptySlot()
    val v = bindings[b.id] ?: return@map b
    when (b.type) {
        FlexBlockType.HEADER -> if (v.text != null) b.copy(text = v.text) else b
        FlexBlockType.TEXT -> if (v.text != null) b.copy(text = v.text) else b
        FlexBlockType.GRAPH -> b.withChoice(v)
        FlexBlockType.CALENDAR -> if (v.cal != null) b.copy(cal = v.cal) else b
        // A binding without a picture leaves the block as it is: an empty photo card (see [FLEX_NO_PHOTO]) stays empty.
        FlexBlockType.PHOTO -> if (v.photoUri != null && b.parent == 0) b.copy(keys = listOf(v.photoUri)) else b
        FlexBlockType.WORKOUT_STATS -> when (b.stat) {
            FlexWorkoutStat.SESSION -> b
            FlexWorkoutStat.PERIOD, FlexWorkoutStat.METRIC -> b.withChoice(v)
            else -> b.copy(keys = v.exerciseNames?.takeIf { it.isNotEmpty() })
        }
        FlexBlockType.EXERCISES -> b.copy(keys = v.exerciseNames?.takeIf { it.isNotEmpty() })
        FlexBlockType.STREAKS -> b.copy(keys = v.streakIds?.takeIf { it.isNotEmpty() }?.map { "s$it" })
        else -> b
    }.let { shown -> if (shown.pair != null && v.time != null) shown.copy(time = v.time) else shown }
}).withInsideRules().followingMeasure()

/** The card with the metric and windows the person chose (see [FlexBinding.graph], [FlexBinding.time]); what they did not choose stays the card's own. */
private fun FlexBlock.withChoice(v: FlexBinding): FlexBlock {
    val chosen = copy(graph = chosenGraph(v), time = v.time ?: time, focus = v.focus ?: focus)
    return if (hasMeasure) chosen.withMeasure(measureFor(v)) else chosen
}

/**
 * The graph this card shows for [binding]: the person's (the subjects they chose) when it asks for the same kinds of metric as the
 * card, which the preset fixes; else the card's own.
 */
internal fun FlexBlock.chosenGraph(binding: FlexBinding?): FlexGraphConfig {
    val chosen = binding?.graph ?: return graph
    return if (chosen.lines.map { it.metric } == graph.lines.map { it.metric }) chosen else graph
}

/**
 * [next] (made from the poster as it is drawn, [shown]: the preset's spec with the person's data choices applied by
 * [bound]) put back on the preset's own spec [base]: the fields the choices decide (the card's type and look when it is an
 * empty slot, text, items, count, graph, calendar) keep the preset's values unless [next] changed them, so a choice never
 * leaks into the preset.
 */
internal fun rebaseSpec(next: FlexSpec, shown: FlexSpec, base: FlexSpec): FlexSpec {
    if (shown == base) return next
    val baseBy = base.blocks.associateBy { it.id }
    val shownBy = shown.blocks.associateBy { it.id }
    return next.copy(blocks = next.blocks.map { b ->
        val o = baseBy[b.id]
        val s = shownBy[b.id]
        if (o == null || s == null) b else b.copy(
            type = if (b.type == s.type) o.type else b.type,
            variant = if (b.variant == s.variant) o.variant else b.variant,
            photoRatio = if (b.photoRatio == s.photoRatio) o.photoRatio else b.photoRatio,
            keys = if (b.keys == s.keys) o.keys else b.keys,
            limit = if (b.limit == s.limit) o.limit else b.limit,
            text = if (b.text == s.text) o.text else b.text,
            graph = if (b.graph == s.graph) o.graph else b.graph,
            time = if (b.time == s.time) o.time else b.time,
            measure = if (b.measure == s.measure) o.measure else b.measure,
            focus = if (b.focus == s.focus) o.focus else b.focus,
            cal = if (b.cal == s.cal) o.cal else b.cal
        )
    })
}

/** Whether the card shows one session (the one in its [FlexBinding.sessionId]). */
internal val FlexBlock.showsSession: Boolean
    get() = type == FlexBlockType.EXERCISES || type == FlexBlockType.WORKOUT_STATS && stat == FlexWorkoutStat.SESSION

/**
 * These choices with [chosen] for the card [id]. The cards of a group show the same session: picking another session
 * for one of them picks it for the others too (which then show all of its exercises). [spec] is the preset's own poster
 * (the cards with their real types), not the one drawn with empty slots.
 */
fun FlexBindings.choosing(spec: FlexSpec, id: Int, chosen: FlexBinding): FlexBindings {
    val out = this + (id to chosen)
    val card = spec.blocks.firstOrNull { it.id == id } ?: return out
    if (card.group == 0) return out
    // Before / after cards of a group share their dates: the sessions on each side and the windows (see [sharingGroupDates]).
    val linked = if (card.isHousing) out.sharingGroupDates(spec, id) else out
    if (!card.showsSession || chosen.sessionId == this[id]?.sessionId) return linked
    val others = spec.blocks.filter { it.id != id && it.group == card.group && it.showsSession && !(card.isHousing && it.isHousing) }
    return linked + others.associate { it.id to (linked[it.id] ?: FlexBinding()).copy(sessionId = chosen.sessionId, exerciseNames = null) }
}

/**
 * These choices with the before / after cards ([FlexBlock.isHousing]) of every group made to share the dates of [lead] (the first of
 * the group when null): the after and before sessions, and the windows' position (how far back, the gap and its link; each card keeps its
 * own span length). Cards of no group are left alone. The poster's loader applies this too, so a group is never out of step.
 */
fun FlexBindings.sharingGroupDates(spec: FlexSpec, lead: Int? = null): FlexBindings {
    var out = this
    for (members in spec.blocks.filter { it.isHousing && it.group != 0 }.groupBy { it.group }.values) {
        if (members.size < 2) continue
        val from = members.firstOrNull { it.id == lead } ?: members.first()
        val v = out[from.id] ?: continue
        val vt = v.time ?: from.time
        for (m in members) {
            if (m.id == from.id) continue
            val mine = out[m.id] ?: FlexBinding()
            val mt = mine.time ?: m.time
            val moved = mt.copy(back = vt.back, compare = vt.compare)
            // A session card follows the session of the lead; a window card never reads a session.
            val sessions = if (m.showsSession && from.showsSession) mine.copy(sessionId = v.sessionId, beforeSessionId = v.beforeSessionId) else mine
            out = out + (m.id to sessions.copy(time = moved))
        }
    }
    return out
}

/**
 * These choices with the cards [added] to them (a card just put on the poster, with what the screen supplies). One that joins a
 * group takes the session the group already shows.
 */
fun FlexBindings.adding(spec: FlexSpec, added: FlexBindings): FlexBindings = this + added.mapValues { (id, default) ->
    val card = spec.blocks.firstOrNull { it.id == id }
    if (card == null || card.group == 0 || !card.showsSession) return@mapValues default
    val mate = spec.blocks.firstOrNull { it.id != id && it.group == card.group && it.showsSession && this[it.id]?.sessionId != null }
    if (mate == null) default else default.copy(sessionId = this[mate.id]?.sessionId, beforeSessionId = if (card.isHousing && mate.isHousing) this[mate.id]?.beforeSessionId else default.beforeSessionId)
}
