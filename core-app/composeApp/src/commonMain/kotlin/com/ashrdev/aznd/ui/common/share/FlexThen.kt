package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOf
import com.ashrdev.aznd.domain.streaks.epochDayOfMillis
import com.ashrdev.aznd.domain.streaks.keyOfEpochDay
import com.ashrdev.aznd.domain.streaks.weekdayOfEpochDay
import com.ashrdev.aznd.platform.javaRound
import com.ashrdev.aznd.ui.calendar.firstMonth
import com.ashrdev.aznd.ui.calendar.lastMonth
import com.ashrdev.aznd.ui.calendar.monthKeyOf
import com.ashrdev.aznd.ui.workout.formatDuration
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileTree
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ---------------------------------------------------------------------------------------------
// "Then vs now" for sessions: the Then cards ([FlexBlock.then]) show the session of the SAME workout nearest to
// (the Now session's date minus a gap). Plain Kotlin (no Android), tested on the JVM.
// ---------------------------------------------------------------------------------------------

data class FlexSessionInfo(
    val id: Long, val name: String, val startedAt: Long, val volumeKg: Double,
    val exerciseNames: List<String>, val workoutId: Long?
)

/**
 * The session [then] looks for, seen from [now]: of the other sessions of the same workout that are before [now] (a freestyle session,
 * one without a workout, matches by name), the one whose day is nearest to [now]'s day moved back by the gap (and by [FlexCompare.back] more gaps).
 * Two equally near: the older one. Null when there is none: the card is then an empty slot the person fills.
 */
fun thenSession(sessions: List<FlexSessionInfo>, now: FlexSessionInfo, then: FlexCompare): FlexSessionInfo? {
    val nowDay = epochDayOfMillis(now.startedAt)
    val target = flexShift(nowDay, then.gap.length * (1 + then.back.coerceAtLeast(0)), then.gap.unit)
    fun sameWorkout(s: FlexSessionInfo) = if (now.workoutId != null) s.workoutId == now.workoutId else s.workoutId == null && s.name == now.name
    return sessions
        .filter { it.id != now.id && sameWorkout(it) && epochDayOfMillis(it.startedAt) < nowDay }
        .minWithOrNull(compareBy<FlexSessionInfo> { abs(epochDayOfMillis(it.startedAt) - target) }.thenBy { it.startedAt })
}

/** The cards that show the later session of a pair: in a group, with no [FlexBlock.then] of their own. */
private fun FlexSpec.nowCards(): List<FlexBlock> = blocks.filter { it.group != 0 && it.then == null && it.showsSession }

/** The cards that show the earlier session of a pair ([FlexBlock.then] is set). */
private fun FlexSpec.thenCards(): List<FlexBlock> = blocks.filter { it.then != null && it.showsSession }

/**
 * The word over the stats of a card of a Then vs now pair: "THEN" on the earlier session's cards, "NOW" on the later one's (a card in a group with
 * a Then card); blank for any other card.
 */
fun FlexSpec.pairKicker(b: FlexBlock): String = when {
    b.then != null && b.showsSession -> "THEN"
    b.group != 0 && b.showsSession && blocks.any { it.group == b.group && it.then != null } -> "NOW"
    else -> ""
}

/** The compare a Then card follows: the person's own change (its binding), else the preset's. */
fun FlexBlock.thenOf(binding: FlexBinding?): FlexCompare? = binding?.then ?: then

/** The Now session of [spec] under these choices: the first Now card that has one. */
private fun FlexBindings.nowSession(spec: FlexSpec, sessions: List<FlexSessionInfo>): FlexSessionInfo? {
    val id = spec.nowCards().firstNotNullOfOrNull { this[it.id]?.sessionId } ?: return null
    return sessions.firstOrNull { it.id == id }
}

/**
 * These choices with the Then cards of [spec] that are linked following the Now session: each shows the session [thenSession] finds,
 * or none (an empty slot) when there is none. Nothing changes while no Now card has a session, and a Then card that is not linked stays as it is.
 */
fun FlexBindings.followingNow(spec: FlexSpec, sessions: List<FlexSessionInfo>): FlexBindings {
    val now = nowSession(spec, sessions) ?: return this
    var out = this
    for (card in spec.thenCards()) {
        val compare = card.thenOf(this[card.id]) ?: continue
        if (!compare.linked) continue
        val found = thenSession(sessions, now, compare)
        out = out + (card.id to (out[card.id] ?: FlexBinding()).copy(sessionId = found?.id, exerciseNames = null, then = compare))
    }
    return out
}

/**
 * These choices with the Then pair of the card [id] set to [compare] (more or fewer gaps back, linked or not): every card of its group takes
 * it and shows the session looked up again from the Now session. Linking again starts from one gap back. While unlinked, a later change of the
 * Now session leaves the Then session alone ([followingNow]).
 */
fun FlexBindings.withThen(spec: FlexSpec, sessions: List<FlexSessionInfo>, id: Int, compare: FlexCompare): FlexBindings {
    val card = spec.blocks.firstOrNull { it.id == id && it.then != null } ?: return this
    val relinked = compare.linked && card.thenOf(this[id])?.linked == false
    val next = if (relinked) compare.copy(back = 0) else compare
    val now = nowSession(spec, sessions)
    val found = if (now == null) null else thenSession(sessions, now, next)
    var out = this
    for (c in spec.thenCards().filter { it.id == id || (card.group != 0 && it.group == card.group) }) {
        out = out + (c.id to (out[c.id] ?: FlexBinding()).copy(then = next, sessionId = found?.id, exerciseNames = null))
    }
    return out
}

/**
 * These choices with [chosen] for the card [id] ([choosing]) and the Then cards following. Picking the Now session picks the Then one again
 * (the linked Then cards); picking a Then session by hand sets it and unlinks that pair, so it stays when Now changes.
 */
fun FlexBindings.choosingThen(spec: FlexSpec, sessions: List<FlexSessionInfo>, id: Int, chosen: FlexBinding): FlexBindings {
    val out = choosing(spec, id, chosen)
    val card = spec.blocks.firstOrNull { it.id == id } ?: return out
    if (!card.showsSession || chosen.sessionId == this[id]?.sessionId) return out
    if (card.then == null) return out.followingNow(spec, sessions)
    val unlinked = card.thenOf(this[id])?.copy(linked = false) ?: return out
    var next = out
    for (c in spec.thenCards().filter { it.id == id || (card.group != 0 && it.group == card.group) }) {
        next = next + (c.id to (next[c.id] ?: FlexBinding()).copy(then = unlinked))
    }
    return next
}

// ---------------------------------------------------------------------------------------------
// Before / after housing ([FlexBlock.pair]): one card showing its own content twice, an earlier window or session (BEFORE) and the
// main one (AFTER), with the change between them. The loader (FlexBindings.kt) and the sample content build both sides with the
// functions below; the painter reads them through [FlexContent.beforeFor] (before) and [FlexContent.forBlock] (after).
//
// What a side holds (a [FlexContent] of the shared fields, plus):
//  - kicker      the side's label, [FLEX_SIDE_BEFORE] / [FLEX_SIDE_AFTER]
//  - dateText    the side's date in words: a session's day, "Week of 10 Nov", "Nov 2026", or the window ("Past 3 months · ending 12 Nov")
//  - anchorDay   the day the side ends on (a day key); calendarDay is the same. Draw each side with the card's time as [FlexTime.sideTime]
//                (its span, no comparison): the side's content already sits at its own date.
//  - the card's own fields as that side's data: stats / exercises / lifts / streaks / graphs / calendars (see [flexWindowSide],
//    [flexSessionSide]). Session sides also keep `exercises` and `lifts` of the (merged) session, whatever the card shows.
//  - the change between the sides: [flexPairDelta].
// ---------------------------------------------------------------------------------------------

/** Where the data of a before / after card's sides comes from: a session (or the week / month around it), or a date window. */
enum class FlexHousingKind { SESSION, WINDOW }

/** How this card's data is made when housed; null for a card type that cannot be housed (title, text, photo, plan, note, model). */
val FlexBlock.housingKind: FlexHousingKind?
    get() = when (type) {
        FlexBlockType.EXERCISES -> FlexHousingKind.SESSION
        FlexBlockType.WORKOUT_STATS -> if (stat == FlexWorkoutStat.SESSION) FlexHousingKind.SESSION else FlexHousingKind.WINDOW
        FlexBlockType.GRAPH, FlexBlockType.CALENDAR, FlexBlockType.STREAKS -> FlexHousingKind.WINDOW
        else -> null
    }

/** Whether the card is a before / after housing that can be drawn as one ([FlexBlock.pair] set on a card type that supports it). */
val FlexBlock.isHousing: Boolean get() = pair != null && housingKind != null

/** The labels of the two sides (the side content's kicker). */
const val FLEX_SIDE_BEFORE = "BEFORE"
const val FLEX_SIDE_AFTER = "AFTER"

/** Which of [FlexPair.per] / [FlexPair.item] this card's data honours (the other settings do nothing for it; the controls can grey them out). */
val FlexBlock.housingHonoursPer: Boolean
    get() = type == FlexBlockType.GRAPH || (type == FlexBlockType.WORKOUT_STATS && (stat == FlexWorkoutStat.SESSION || stat == FlexWorkoutStat.PERIOD)) || type == FlexBlockType.EXERCISES
val FlexBlock.housingHonoursItem: Boolean
    get() = type == FlexBlockType.EXERCISES || (type == FlexBlockType.WORKOUT_STATS && stat != FlexWorkoutStat.METRIC)

/** The time of this housing card for [binding]: the person's, else the card's own, with a comparison ([FLEX_HOUSING_GAP] when none). */
fun FlexBlock.housingTime(binding: FlexBinding?): FlexTime = (binding?.time ?: time).forHousing()

/** The days of the [per] period that holds [day]: the day itself, its week (Monday first) or its month. */
fun flexPeriodDays(day: Int, per: FlexPer): FlexDays = when (per) {
    FlexPer.SESSION -> FlexDays(day, day)
    FlexPer.WEEK -> (day - weekdayOfEpochDay(day)).let { FlexDays(it, it + 6) }
    FlexPer.MONTH -> flexCivil(day).let { c -> FlexDays(epochDayOf(c.year, c.month, 1), epochDayOf(c.year, c.month + 1, 1) - 1) }
}

private val MONTHS_LONG = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** The [per] period of [day] in words: the day ("12 Nov 2025"), "Week of 10 Nov 2025" or "Nov 2025" (the year is always said). */
fun flexPeriodText(day: Int, per: FlexPer): String = when (per) {
    FlexPer.SESSION -> flexDayText(day, 0)
    FlexPer.WEEK -> "Week of " + flexDayText(flexPeriodDays(day, per).start ?: day, 0)
    FlexPer.MONTH -> flexCivil(day).let { "${MONTHS_LONG[it.month - 1]} ${it.year}" }
}

/** "UPPER_CHEST" as a heading: "Upper chest". */
fun flexMuscleLabel(name: String): String = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/**
 * The BEFORE session of a before / after card of a session, seen from [now] (its after session): the session the person picked while the
 * comparison is unlinked, else the one of the same workout nearest the gap before [now] ([thenSession]). Null when there is none.
 */
fun FlexBlock.housingBeforeSession(binding: FlexBinding?, sessions: List<FlexSessionInfo>, now: FlexSessionInfo): FlexSessionInfo? {
    val compare = housingTime(binding).compare ?: FLEX_HOUSING_GAP
    if (!compare.linked) binding?.beforeSessionId?.let { id -> sessions.firstOrNull { it.id == id }?.let { return it } }
    return thenSession(sessions, now, compare.copy(back = 0))
}

/**
 * The session of point [k] (2 or more) of a timeline, seen from [now]: the one of the same workout nearest [k] gaps before it ([thenSession] with
 * `back = k - 1`). Only the after and the before session can be picked by the person; the further points are always automatic. Null when there is none.
 */
fun FlexBlock.housingPointSession(binding: FlexBinding?, sessions: List<FlexSessionInfo>, now: FlexSessionInfo, k: Int): FlexSessionInfo? {
    val compare = housingTime(binding).compare ?: FLEX_HOUSING_GAP
    return thenSession(sessions, now, compare.copy(back = k - 1))
}

// ---- Sessions as numbers ----

private fun FlexSetLine.volume(): Double = if (seconds > 0 || reps <= 0) 0.0 else weightKg * reps

private fun FlexExerciseItem.volume(): Double = sets.sumOf { it.volume() }

/** The volume (weight x reps) of every set a content's exercises hold. */
fun FlexContent.sessionVolume(): Double = exercises.sumOf { it.volume() }

private fun bestSetIndex(sets: List<FlexSetLine>): Int =
    sets.indices.maxByOrNull { i -> val s = sets[i]; if (s.seconds > 0) s.seconds / 1000.0 else s.weightKg * (1.0 + s.reps / 30.0) } ?: 0

private fun parseSeconds(text: String): Int {
    if (':' in text) return text.split(':').mapNotNull { it.trim().toIntOrNull() }.fold(0) { a, b -> a * 60 + b }
    var total = 0
    Regex("(\\d+)\\s*([hms])").findAll(text).forEach { m ->
        val n = m.groupValues[1].toInt()
        total += when (m.groupValues[2]) { "h" -> n * 3600; "m" -> n * 60; else -> n }
    }
    return total
}

private fun volumeText(kg: Double): String = "${flexCount(kg.roundToLong())} kg"

/** The Session stats rows (Duration, Volume, Sets, Exercises) of [exercises] done in [seconds]; the volume is left out when it is zero. */
internal fun flexSessionStats(seconds: Int, exercises: List<FlexExerciseItem>): List<FlexStat> = buildList {
    add(FlexStat("Duration", formatDuration(seconds)))
    val volume = exercises.sumOf { it.volume() }
    if (volume > 0.0) add(FlexStat("Volume", volumeText(volume)))
    add(FlexStat("Sets", flexCount(exercises.sumOf { it.sets.size }.toLong())))
    add(FlexStat("Exercises", exercises.size.toString()))
}

/**
 * Several sessions as one (a week or a month of training): exercises merged by name (their sets one after another), the best set of each,
 * totals added. One session comes back as it is; none gives null.
 */
internal fun flexMergedSessions(parts: List<FlexContent>): FlexContent? {
    if (parts.size <= 1) return parts.firstOrNull()
    val byName = LinkedHashMap<String, MutableList<FlexSetLine>>()
    parts.forEach { p -> p.exercises.forEach { byName.getOrPut(it.name) { ArrayList() } += it.sets } }
    val exercises = byName.map { (name, sets) -> FlexExerciseItem(name, sets, bestSetIndex(sets)) }
    val lifts = parts.flatMap { it.lifts }.groupBy { it.name }.values.map { g -> g.maxByOrNull { it.e1rm }!! }.sortedByDescending { it.e1rm }
    val seconds = parts.sumOf { p -> p.stats.firstOrNull { it.label == "Duration" }?.let { parseSeconds(it.value) } ?: 0 }
    return parts[0].copy(
        title = "", exercises = exercises, lifts = lifts, stats = flexSessionStats(seconds, exercises),
        photoUri = parts.firstNotNullOfOrNull { it.photoUri }
    )
}

/** The exercises of [content] grouped for [item]: (heading, its exercises); one group per exercise, or per muscle group by [muscleOf] (blank: "Other"). */
private fun itemGroups(content: FlexContent, item: FlexPerItem, muscleOf: (String) -> String): List<Pair<String, List<FlexExerciseItem>>> = when (item) {
    FlexPerItem.TOTAL -> emptyList()
    FlexPerItem.EXERCISE -> content.exercises.map { it.name to listOf(it) }
    FlexPerItem.MUSCLE -> content.exercises.groupBy { muscleOf(it.name).ifBlank { "Other" } }.map { (k, v) -> k to v }
}

/** Session stats rows for [item]: one row per exercise or muscle group (its volume, or its sets when there is none), biggest first. TOTAL: the content's own stats. */
private fun itemStats(content: FlexContent, item: FlexPerItem, muscleOf: (String) -> String): List<FlexStat> {
    if (item == FlexPerItem.TOTAL) return content.stats
    return itemGroups(content, item, muscleOf)
        .map { (label, items) -> Triple(label, items.sumOf { it.volume() }, items.sumOf { it.sets.size }) }
        .sortedByDescending { it.second }
        .map { (label, volume, sets) -> FlexStat(label, if (volume > 0.0) volumeText(volume) else "$sets sets", "$sets sets") }
}

/** The exercise list for [item]: by muscle group the sets of each group's exercises under its name; otherwise the content's own. */
private fun itemExercises(content: FlexContent, item: FlexPerItem, muscleOf: (String) -> String): List<FlexExerciseItem> {
    if (item != FlexPerItem.MUSCLE) return content.exercises
    return itemGroups(content, item, muscleOf).map { (label, items) ->
        val sets = items.flatMap { it.sets }
        FlexExerciseItem(label, sets, bestSetIndex(sets))
    }
}

/** The lifts for [item]: by muscle group the strongest lift of each group, named after it; otherwise [lifts] as they are. */
private fun itemLifts(lifts: List<FlexLiftItem>, item: FlexPerItem, muscleOf: (String) -> String): List<FlexLiftItem> {
    if (item != FlexPerItem.MUSCLE) return lifts
    return lifts.groupBy { muscleOf(it.name).ifBlank { "Other" } }
        .map { (label, g) -> g.maxByOrNull { it.e1rm }!!.copy(name = label) }.sortedByDescending { it.e1rm }
}

// ---- The sides ----

/**
 * One side of a before / after card of a session: [sessions] are the session contents the side covers (the session itself for
 * [FlexPer.SESSION], every session of its week or month otherwise; none leaves the side empty), [day] the session's day (epoch day)
 * and [side] its label. The card's [FlexPair.item] shapes the rows: its stats by exercise / muscle group, its list by muscle group.
 */
fun flexSessionSide(
    shared: FlexContent, block: FlexBlock, side: String, day: Int, sessions: List<FlexContent>, muscleOf: (String) -> String = { "" }
): FlexContent {
    val pair = block.pair ?: FlexPair()
    val key = keyOfEpochDay(day)
    val empty = shared.copy(kicker = side, dateText = flexPeriodText(day, pair.per), anchorDay = key, calendarDay = key)
    val merged = flexMergedSessions(sessions) ?: return empty
    val title = if (sessions.size == 1) merged.title else flexPeriodText(day, pair.per)
    val stats = if (block.type == FlexBlockType.WORKOUT_STATS) itemStats(merged, pair.item, muscleOf) else merged.stats
    val exercises = if (block.type == FlexBlockType.EXERCISES) itemExercises(merged, pair.item, muscleOf) else merged.exercises
    return empty.copy(
        title = title, stats = stats, exercises = exercises, lifts = merged.lifts, photoUri = merged.photoUri ?: shared.photoUri
    )
}

/**
 * The BEFORE side of a session container's card with its exercises in the order of the AFTER side's, matched by name (case ignored): the
 * exercises both sessions have come first, in AFTER's order, so a row compares the same lift on both sides; the ones only BEFORE has follow,
 * in their own order. Everything else of the side is as it was. Both sides of a container's card with exercises go through this
 * (the loader in FlexBindings.kt and [flexHousingParts]).
 */
fun flexFollowingExercises(before: FlexContent, after: FlexContent): FlexContent {
    if (before.exercises.size < 2 || after.exercises.isEmpty()) return before
    fun key(e: FlexExerciseItem) = e.name.trim().lowercase()
    val order = after.exercises.map { key(it) }
    val (shared, only) = before.exercises.partition { key(it) in order }
    val sorted = shared.sortedBy { order.indexOf(key(it)) } + only
    return if (sorted == before.exercises) before else before.copy(exercises = sorted)
}

/** The lifts a window holds, from the exercise series: per exercise (of [names], else all) its best 1RM in [days] with the best set weight (reps worked back from the two). Strongest first. */
internal fun flexLiftsInWindow(graphs: List<FlexGraphSeries>, days: FlexDays, names: List<String>?): List<FlexLiftItem> {
    val out = graphs.filter { it.metric == "e1rm" && (names == null || it.subject in names) }.mapNotNull { s ->
        val best = s.inDays(days).maxByOrNull { it.value } ?: return@mapNotNull null
        val name = s.subject.orEmpty()
        val top = graphs.firstOrNull { it.id == FlexGraphLine("top_set", name).seriesId() }?.inDays(days)?.maxOfOrNull { it.value } ?: best.value * 0.8
        val reps = (30.0 * (best.value / top - 1.0)).roundToInt().coerceIn(1, 30)
        FlexLiftItem(name, top, reps, null, best.value, best.timeMs)
    }
    return if (names == null) out.sortedByDescending { it.e1rm } else out.sortedBy { names.indexOf(it.name) }
}

/** The streaks as they stood on [end]: the run on that day (the last point of its progress series up to it) and the longest run so far; a streak with no series is left as it is. */
internal fun flexStreaksAt(shared: FlexContent, end: Int): List<FlexStreakItem> = shared.streaks.map { s ->
    val id = FlexGraphLine("streak_progress", s.id.toString()).seriesId()
    val series = shared.graphs.firstOrNull { it.id == id } ?: return@map s
    val upTo = series.points.filter { epochDayOfMillis(it.timeMs) <= end }.sortedBy { it.timeMs }
    if (upTo.isEmpty()) s.copy(days = 0, longest = 0) else s.copy(days = upTo.last().value.toInt(), longest = upTo.maxOf { it.value }.toInt())
}

/**
 * One side of a before / after card of a window (graph, period totals, metric change, top set / 1RM, streaks, calendar): [end] is the day
 * the side's window ends on, [side] its label. The side's graphs are grouped by [FlexPair.per]; period totals show per-week / per-month
 * averages for it and break down by [FlexPair.item] from [sessions] (the session contents inside the window); lifts come from [lifts]
 * (exact top sets, when the caller has them) else the exercise series. [muscleOf] names an exercise's muscle group.
 */
fun flexWindowSide(
    shared: FlexContent, block: FlexBlock, binding: FlexBinding?, side: String, end: Int,
    sessions: List<FlexContent> = emptyList(), muscleOf: (String) -> String = { "" }, lifts: List<FlexLiftItem>? = null
): FlexContent {
    val pair = block.pair ?: FlexPair()
    val time = block.housingTime(binding).sideTime()
    val days = time.sideDays(end)
    val key = keyOfEpochDay(end)
    val base = shared.copy(kicker = side, dateText = time.sideText(end, shared.anchor()), anchorDay = key, calendarDay = key)
    return when (block.type) {
        FlexBlockType.GRAPH -> base.copy(graphs = shared.graphs.map { it.grouped(pair.per) })
        FlexBlockType.STREAKS -> base.copy(streaks = flexStreaksAt(shared, end))
        FlexBlockType.WORKOUT_STATS -> when (block.stat) {
            FlexWorkoutStat.PERIOD -> {
                val merged = if (pair.item == FlexPerItem.TOTAL) null else flexMergedSessions(sessions)
                // A housing keeps to the three numbers that matter (sessions, volume, time): the sets add a row and no story.
                val stats = if (merged == null) periodStats(shared.graphs, time, end, pair.per).filter { !it.label.startsWith("Sets") } else itemStats(merged, pair.item, muscleOf)
                base.copy(stats = stats, title = "Activity")
            }
            FlexWorkoutStat.METRIC -> {
                val line = block.metricLine(binding)
                val metric = line?.kind
                val series = line?.let { shared.seriesOf(it) }
                if (metric == null || series == null) base
                else base.copy(stats = metricStats(series, metric, time, end, block.focus), title = series.label)
            }
            FlexWorkoutStat.TOP_SET, FlexWorkoutStat.ONE_RM -> {
                val found = lifts ?: flexLiftsInWindow(shared.graphs, days, block.keys).ifEmpty { shared.lifts }
                base.copy(lifts = itemLifts(found, pair.item, muscleOf))
            }
            FlexWorkoutStat.SESSION -> base
        }
        else -> base
    }
}

/**
 * Both sides of every before / after card of [spec] from [base] alone (the sample and placeholder content, the harness). Keys: the card's id
 * (after) and the negative id (before), as [FlexContent.beforeFor] reads them.
 *  - A Before / after container ([FlexBlockType.COMPARE]): its own two sides hold the headings' labels and dates (kicker, dateText).
 *  - Each card inside it ([FlexBlock.parent]), read with the container's rules ([FlexSpec.withInsideRules]): a window card's sides come from its
 *    series, a session card's AFTER side is [base] as a session and its BEFORE side a slightly lighter one (so the change shows), a photo's
 *    sides are two different sample pictures (the k-th photo of a container takes the k-th pair).
 *  - A card of the poster that carries its own [FlexBlock.pair] (a card saved before containers; see [withCompareContainers]) as before.
 */
fun flexHousingParts(spec: FlexSpec, base: FlexContent): Map<Int, FlexContent> {
    val out = LinkedHashMap<Int, FlexContent>()
    val anchor = base.anchor()
    val eff = spec.withInsideRules()
    val containers = eff.blocks.filter { it.type == FlexBlockType.COMPARE && it.enabled }.associateBy { it.id }
    fun sides(b: FlexBlock, kind: FlexHousingKind) {
        val time = b.housingTime(null)
        val afterEnd = time.afterEnd(anchor)
        val beforeEnd = time.beforeEnd(anchor)
        val points = (b.pair ?: FlexPair()).points
        if (kind == FlexHousingKind.WINDOW) {
            // The sample series only reach a few months back: the earlier side reads the same history moved back by the gap and a little lower.
            val shiftMs = (afterEnd - beforeEnd).coerceAtLeast(0) * 86_400_000L
            val earlier = base.copy(graphs = base.graphs.map { g -> g.copy(points = g.points.map { FlexChartPoint(it.timeMs - shiftMs, it.value * 0.92) }) })
            out[b.id] = flexWindowSide(base, b, null, FLEX_SIDE_AFTER, afterEnd, listOf(base))
            out[-b.id] = flexWindowSide(earlier, b, null, FLEX_SIDE_BEFORE, beforeEnd, listOf(flexLighterSession(base)))
            // The points of a timeline: each one gap further back and a little lower again.
            var lower = flexLighterSession(base)
            for (k in 2 until points) {
                val end = time.pointEnd(k, anchor)
                val shift = (afterEnd - end).coerceAtLeast(0) * 86_400_000L
                lower = flexLighterSession(lower)
                val older = base.copy(graphs = base.graphs.map { g -> g.copy(points = g.points.map { FlexChartPoint(it.timeMs - shift, it.value * 0.92.pow(k.toDouble())) }) })
                out[flexPointKey(b.id, k)] = flexWindowSide(older, b, null, FLEX_SIDE_BEFORE, end, listOf(lower))
            }
        } else {
            val gap = (time.compare ?: FLEX_HOUSING_GAP).gap
            val beforeDay = gap.from(afterEnd)
            val after = flexSessionSide(base, b, FLEX_SIDE_AFTER, afterEnd, listOf(base))
            out[b.id] = after
            out[-b.id] = flexFollowingExercises(flexSessionSide(base, b, FLEX_SIDE_BEFORE, beforeDay, listOf(flexLighterSession(base))), after)
            var lower = flexLighterSession(base)
            for (k in 2 until points) {
                lower = flexLighterSession(lower)
                val day = flexShift(afterEnd, k * gap.length, gap.unit)
                out[flexPointKey(b.id, k)] = flexFollowingExercises(flexSessionSide(base, b, FLEX_SIDE_BEFORE, day, listOf(lower)), after)
            }
        }
    }
    for (b in eff.blocks) {
        if (!b.enabled) continue
        if (b.type == FlexBlockType.COMPARE) {
            val time = b.housingTime(null)
            val afterEnd = time.afterEnd(anchor)
            val points = (b.pair ?: FlexPair()).points
            out.putAll(flexContainerSides(base, b, null, afterEnd, time.beforeEnd(anchor), eff.holdsSessions(b.id), (2 until points).map { time.pointEnd(it, anchor) }))
            continue
        }
        if (b.parent != 0) {
            val container = containers[b.parent] ?: continue
            if (b.type == FlexBlockType.PHOTO) {
                val time = container.housingTime(null)
                val pool = base.photos.map { it.uri }.ifEmpty { listOfNotNull(base.photoUri) }
                val k = eff.photoRank(b)
                val afterDay = time.afterEnd(anchor)
                val beforeDay = time.beforeEnd(anchor)
                out[b.id] = flexPhotoSide(base, FLEX_SIDE_AFTER, afterDay, pool.getOrNull((2 * k + 1) % pool.size.coerceAtLeast(1)), flexDayText(afterDay, 0))
                out[-b.id] = flexPhotoSide(base, FLEX_SIDE_BEFORE, beforeDay, pool.getOrNull((2 * k) % pool.size.coerceAtLeast(1)), flexDayText(beforeDay, 0))
                // The earlier points of a timeline take the pictures before them in the pool.
                for (p in 2 until (container.pair ?: FlexPair()).points) {
                    val day = time.pointEnd(p, anchor)
                    out[flexPointKey(b.id, p)] = flexPhotoSide(base, FLEX_SIDE_BEFORE, day, pool.getOrNull((2 * k + 1 - p).mod(pool.size.coerceAtLeast(1))), flexDayText(day, 0))
                }
            } else b.housingKind?.let { sides(b, it) }
            continue
        }
        if (b.pair != null) b.housingKind?.let { sides(b, it) }
    }
    return out
}

/** [session] as an earlier, lighter one: weights at 90 % (to the nearest 0.5 kg), the last set of each exercise dropped when it has more than one. */
private fun flexLighterSession(session: FlexContent): FlexContent {
    val exercises = session.exercises.map { e ->
        val sets = e.sets.map { s -> if (s.weightKg > 0.0) s.copy(weightKg = javaRound(s.weightKg * 0.9 * 2.0) / 2.0) else s }
            .let { if (it.size > 1) it.dropLast(1) else it }
        FlexExerciseItem(e.name, sets, bestSetIndex(sets))
    }
    val seconds = session.stats.firstOrNull { it.label == "Duration" }?.let { parseSeconds(it.value) } ?: 0
    val lifts = session.lifts.map { it.copy(weightKg = javaRound(it.weightKg * 0.9 * 2.0) / 2.0, e1rm = it.e1rm * 0.9) }
    return session.copy(exercises = exercises, lifts = lifts, stats = flexSessionStats((seconds * 0.9).toInt(), exercises))
}

// ---- The change between the sides ----

/**
 * The change from the BEFORE side to the AFTER side of a before / after card: [text] is the signed amount with its unit ("+1,200 kg",
 * "-2.4 kg"), [sign] its direction (1 up, -1 down, 0 no change; whether up is good depends on the metric, so the painter colours by
 * [sign] unless it knows better). Null when a side has nothing to compare.
 */
data class FlexDelta(val text: String, val sign: Int)

private fun deltaOf(after: Double, before: Double, unit: String): FlexDelta {
    val d = after - before
    val text = flexSigned(d)
    val sign = if (text == flexNumber(0.0)) 0 else if (d > 0) 1 else -1
    return FlexDelta(if (unit.isBlank()) text else "$text $unit", sign)
}

/**
 * What changed for [block] between its sides in [content] ([FlexContent.beforeFor] to [FlexContent.forBlock]): session cards the volume (the
 * sets when no set has a weight), a graph / metric its metric's value (as its total says) and period totals the volume in the window, lifts
 * the 1RM of the first lift both sides have, streaks the run of the first streak both have, a calendar the days marked. Null when there is
 * nothing to compare. [block] is the card as drawn (its choices applied, see [bound]). [oldest] is the point the change starts from: 1 (the before
 * side) for Before / after, the oldest point of a timeline otherwise.
 */
fun flexPairDelta(block: FlexBlock, content: FlexContent, oldest: Int = 1): FlexDelta? {
    val before = content.pointFor(block.id, oldest) ?: return null
    val after = content.forBlock(block.id)
    val time = block.housingTime(null).sideTime()
    fun valueOf(side: FlexContent, series: FlexGraphSeries?, how: FlexTotal): Double? = series?.totalIn(time.sideDays(side.anchor()), how)
    return when (block.housingKind) {
        null -> null
        FlexHousingKind.SESSION -> {
            val a = after.sessionVolume()
            val b = before.sessionVolume()
            if (a > 0.0 || b > 0.0) deltaOf(a, b, "kg")
            else {
                val sa = after.exercises.sumOf { it.sets.size }
                val sb = before.exercises.sumOf { it.sets.size }
                if (sa == 0 && sb == 0) null else deltaOf(sa.toDouble(), sb.toDouble(), "sets")
            }
        }
        FlexHousingKind.WINDOW -> when {
            block.type == FlexBlockType.GRAPH || (block.type == FlexBlockType.WORKOUT_STATS && block.stat == FlexWorkoutStat.METRIC) -> {
                val line = block.graph.lines.firstOrNull() ?: return null
                val metric = line.kind ?: return null
                val sa = after.seriesOf(line)
                val sb = before.seriesOf(line)
                val a = valueOf(after, sa, metric.total) ?: return null
                val b = valueOf(before, sb, metric.total) ?: return null
                deltaOf(a, b, sa?.unit.orEmpty())
            }
            block.type == FlexBlockType.WORKOUT_STATS && block.stat == FlexWorkoutStat.PERIOD -> {
                val a = valueOf(after, after.graphs.firstOrNull { it.id == "volume" }, FlexTotal.SUM) ?: return null
                val b = valueOf(before, before.graphs.firstOrNull { it.id == "volume" }, FlexTotal.SUM) ?: return null
                deltaOf(a, b, "kg")
            }
            block.type == FlexBlockType.WORKOUT_STATS -> {
                val shared = before.lifts.firstOrNull { l -> after.lifts.any { it.name == l.name } } ?: return null
                val a = after.lifts.first { it.name == shared.name }
                deltaOf(a.e1rm, shared.e1rm, "kg")
            }
            block.type == FlexBlockType.STREAKS -> {
                val s = before.streaks.firstOrNull { l -> after.streaks.any { it.id == l.id } } ?: return null
                deltaOf(after.streaks.first { it.id == s.id }.days.toDouble(), s.days.toDouble(), "days")
            }
            block.type == FlexBlockType.CALENDAR -> {
                fun marked(side: FlexContent): Int? {
                    val source = side.calendars.sourceFor(block.cal.source) ?: return null
                    val view = block.cal.view(flexCalendarAnchor(side.calendarDay, side.calendarToday))
                    val first = view.firstMonth()
                    val last = view.lastMonth()
                    return source.days.keys.count { k -> monthKeyOf(k).let { it >= first && it <= last } }
                }
                val a = marked(after) ?: return null
                val b = marked(before) ?: return null
                deltaOf(a.toDouble(), b.toDouble(), "days")
            }
            else -> null
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Before / after container ([FlexBlockType.COMPARE])
// A container is a card of the poster that holds other cards ([FlexBlock.parent] = its id). It owns the two sides: its [FlexBlock.time] (each side's
// span, [FlexTime.compare] the gap / link / steps) and [FlexBlock.pair] (layout, labels, change chips, overlay). Its binding ([FlexBinding]) holds the
// person's dates: [FlexBinding.time], and for session cards [FlexBinding.sessionId] (after) / [FlexBinding.beforeSessionId] (before, while unlinked).
// The cards inside keep their own settings (stat, variant, limit, metric, exercises ...) and their own subject choices (which exercise, which
// streak, which calendar source); they take their windows and sessions from the container.
//
// Content: the container's two sides sit in parts[id] (after) and parts[-id] (before): kicker = the side's label key (FLEX_SIDE_AFTER /
// FLEX_SIDE_BEFORE), dateText = the side's date in words. Every card inside has its own two sides under its id and the negative id, as a housing card
// had; a PHOTO inside has `photoUri` = that side's picture and `dateText` = that picture's day.
// ---------------------------------------------------------------------------------------------

/** The cards inside container [containerId] that are on, in card order. */
fun FlexSpec.compareChildren(containerId: Int): List<FlexBlock> = blocks.filter { it.parent == containerId && it.enabled }

/** The container [b] sits inside; null for a card of the poster and for a card whose container is missing. */
fun FlexSpec.containerOf(b: FlexBlock): FlexBlock? =
    if (b.parent == 0) null else blocks.firstOrNull { it.id == b.parent && it.type == FlexBlockType.COMPARE }

/** Whether container [containerId] holds a card of one session (Session stats, Exercises): then it asks for the session, and its sides are days. */
fun FlexSpec.holdsSessions(containerId: Int): Boolean = compareChildren(containerId).any { it.showsSession }

/** Whether a card inside container [containerId] groups its data per session / week / month (see [FlexPair.per]); the container's Shown per control only matters then. */
fun FlexSpec.compareUsesPer(containerId: Int): Boolean = compareChildren(containerId).any { it.housingHonoursPer }

/** Whether a card inside container [containerId] breaks its data down by exercise / muscle group (see [FlexPair.item]). */
fun FlexSpec.compareUsesItem(containerId: Int): Boolean = compareChildren(containerId).any { it.housingHonoursItem }

/** Whether container [containerId] holds a graph (then Overlay graphs matters). */
fun FlexSpec.compareHoldsGraph(containerId: Int): Boolean = compareChildren(containerId).any { it.type == FlexBlockType.GRAPH }

/** The place of photo [b] among the photos inside its container (0 = the first): the k-th photo takes the k-th nearest picture of each side. */
fun FlexSpec.photoRank(b: FlexBlock): Int =
    blocks.filter { it.parent == b.parent && it.enabled && it.type == FlexBlockType.PHOTO }.indexOfFirst { it.id == b.id }.coerceAtLeast(0)

/**
 * The labels of a container's two sides worked out from its [time] (the span and the gap to the earlier window; no anchor needed): a calendar
 * month with a one month gap is "Last month" / "This month", a calendar year with a one year gap "Last year" / "This year", a calendar week
 * with a one week gap "Last week" / "This week", a container that holds sessions ([bySession], its sides are days) "Then" / "Now", any other
 * "<gap> ago" / "Now" ("3 months ago", "1 year ago"). Each is at most [FLEX_LABEL_MAX] characters, as the sides' tags are small.
 */
fun flexAutoLabels(time: FlexTime, bySession: Boolean): Pair<String, String> {
    if (bySession) return "Then" to "Now"
    val gap = (time.forHousing().compare ?: FLEX_HOUSING_GAP).gap
    flexCalendarUnit(time)?.let { return "Last ${it.label}" to "This ${it.label}" }
    return "${gap.unit.count(gap.length)} ago".take(FLEX_LABEL_MAX) to "Now"
}

/** The unit of a time that is "this week / month / year against the last one" (a calendar span of one unit, a gap of one of the same unit, nothing moved back); else null. */
private fun flexCalendarUnit(time: FlexTime): FlexTimeUnit? {
    val t = time.forHousing()
    val c = t.compare ?: FLEX_HOUSING_GAP
    val span = t.span
    val current = t.back == 0 && c.back == 0
    if (!current || span.isAll || !span.calendar || span.length != 1 || c.gap.length != 1 || span.unit != c.gap.unit) return null
    return span.unit.takeIf { it != FlexTimeUnit.DAY }
}

/**
 * The labels of the [points] points of a timeline, oldest first ([flexAutoLabels] for two points, exactly). Point k (0 = now) is "Now" or, for a
 * session container, "Now"; k gaps earlier is "<k x gap> ago" ("1 month ago", "2 months ago"); the calendar case says "This month", "Last month",
 * "2 months ago" ...
 */
fun flexPointLabels(time: FlexTime, bySession: Boolean, points: Int): List<String> {
    if (points <= FLEX_POINTS_MIN) return flexAutoLabels(time, bySession).toList()
    val gap = (time.forHousing().compare ?: FLEX_HOUSING_GAP).gap
    val unit = if (bySession) null else flexCalendarUnit(time)
    return (0 until points).map { k ->
        when {
            k == 0 -> if (unit != null) "This ${unit.label}" else "Now"
            k == 1 && unit != null -> "Last ${unit.label}"
            else -> "${gap.unit.count(k * gap.length)} ago".take(FLEX_LABEL_MAX)
        }
    }.reversed()
}

/**
 * The labels of the points of this container's pair, oldest first. Auto: [flexPointLabels]. With two points they are the pair's two labels as
 * [withAutoLabels] resolves them. Custom labels exist for two points only: with more, the newest point keeps the custom [FlexPair.afterLabel]
 * and the earlier ones read as auto text.
 */
fun FlexPair.pointLabels(time: FlexTime, bySession: Boolean): List<String> {
    if (points <= FLEX_POINTS_MIN) return withAutoLabels(time, bySession).let { listOf(it.beforeLabel, it.afterLabel) }
    val auto = flexPointLabels(time, bySession, points)
    return if (autoLabels) auto else auto.dropLast(1) + afterLabel
}

/** The key under which point [k] of container or card [id] sits in [FlexContent.parts]: the id (0, the after side), its negative (1, the before side), and for a timeline's earlier points a key no card id or negative can be. */
fun flexPointKey(id: Int, k: Int): Int = when {
    k <= 0 -> id
    k == 1 -> -id
    else -> -(id + k * FLEX_POINT_KEY_STEP)
}

/** The step between the keys of a card's points (see [flexPointKey]); ids stay far below it. */
const val FLEX_POINT_KEY_STEP = 1_000_000

/** The longest label of a Before / after side (the Custom label fields keep to it too). */
const val FLEX_LABEL_MAX = 16

/** This pair with its labels worked out from [time] when [FlexPair.autoLabels] is on (see [flexAutoLabels]); as it is otherwise. */
fun FlexPair.withAutoLabels(time: FlexTime, bySession: Boolean): FlexPair =
    if (!autoLabels) this else flexAutoLabels(time, bySession).let { (before, after) -> copy(beforeLabel = before, afterLabel = after) }

/**
 * The rules of [container] as every reader should see them: its pair (the defaults when it has none) with the labels resolved for its time and
 * for whether it holds sessions here. Use this wherever a side's label is read from a poster that may not have gone through [withInsideRules].
 */
fun FlexSpec.pairOf(container: FlexBlock): FlexPair =
    (container.pair ?: FlexPair()).withAutoLabels(container.time, holdsSessions(container.id))

/** [this] card as drawn inside [container]: with the container's rules as its (internal) pair and its windows as its time. */
fun FlexBlock.asInside(container: FlexBlock): FlexBlock =
    copy(pair = container.pair ?: FlexPair(), time = container.time.forHousing(), group = 0)

/**
 * This poster with the rules of every container applied: a container always has a [FlexBlock.pair] and a comparison in its time, and each card
 * inside it carries the container's pair and time ([asInside]), so it reads as a before / after card of the type it is ([FlexBlock.isHousing]).
 * [bound] does this; call it on any spec that did not come through [bound] before measuring, drawing or building content. Safe to repeat.
 */
fun FlexSpec.withInsideRules(): FlexSpec {
    if (blocks.none { it.type == FlexBlockType.COMPARE }) return this
    val normal = blocks.filter { it.type == FlexBlockType.COMPARE }
        .associate { it.id to it.copy(pair = pairOf(it), time = it.time.forHousing()) }
    return copy(blocks = blocks.map { b ->
        when {
            b.type == FlexBlockType.COMPARE -> normal.getValue(b.id)
            b.parent != 0 -> normal[b.parent]?.let { b.asInside(it) } ?: b
            else -> b
        }
    })
}

/** A side of a container: its label key [side], the day it ends on ([day], an epoch day) and the date in words. */
private fun flexSideOf(shared: FlexContent, side: String, day: Int, text: String): FlexContent {
    val key = keyOfEpochDay(day)
    return shared.copy(kicker = side, dateText = text, anchorDay = key, calendarDay = key)
}

/**
 * The two sides of container [container] for its dates: [afterDay] and [beforeDay] are the days the sides end on (a session's day when [bySession],
 * else the last day of each window). The date line says the day ([FlexPair.per] for a session: its day, week or month) or the window ([FlexTime.sideText]).
 * Keys: the container's id (after) and the negative id (before); the earlier points of a timeline ([earlierDays]) under [flexPointKey].
 */
fun flexContainerSides(
    shared: FlexContent, container: FlexBlock, binding: FlexBinding?, afterDay: Int, beforeDay: Int, bySession: Boolean,
    /** The days the earlier points of a timeline end on: point 2, point 3 ... ([FlexPair.points]); none for Before / after. */
    earlierDays: List<Int> = emptyList()
): Map<Int, FlexContent> {
    val pair = container.pair ?: FlexPair()
    val time = container.housingTime(binding)
    fun text(day: Int) = if (bySession) flexPeriodText(day, pair.per) else time.sideText(day, shared.anchor())
    val out = LinkedHashMap<Int, FlexContent>()
    out[container.id] = flexSideOf(shared, FLEX_SIDE_AFTER, afterDay, text(afterDay))
    out[-container.id] = flexSideOf(shared, FLEX_SIDE_BEFORE, beforeDay, text(beforeDay))
    earlierDays.forEachIndexed { i, day -> out[flexPointKey(container.id, i + 2)] = flexSideOf(shared, FLEX_SIDE_BEFORE, day, text(day)) }
    return out
}

/** One side of a PHOTO inside a container: the picture [uri] (null: none found), the side's label and day; [text] is the date line (the picture's own day). */
fun flexPhotoSide(shared: FlexContent, side: String, day: Int, uri: String?, text: String): FlexContent =
    flexSideOf(shared, side, day, text).copy(photoUri = uri)

// ---- Tokens in a title or text card ----

/**
 * What the tokens of a Title / Text card's words stand for ([resolve]): `{gap}` the first Before / after container's gap in words ("1 year"),
 * `{month}` the name of the month the poster is about ("November") and `{year}` its year ("2026"). Empty where there is nothing to say.
 */
class FlexTitleTokens(val gap: String = "", val month: String = "", val year: String = "") {
    /**
     * [text] with its tokens replaced. A token that cannot be resolved (no container for `{gap}`) and any other word in braces (`{title}`)
     * becomes empty, so a token never shows on a poster as it was typed.
     */
    fun resolve(text: String): String {
        if (text.indexOf('{') < 0) return text
        return TOKEN.replace(text) { m ->
            when (m.groupValues[1]) {
                "gap" -> gap
                "month" -> month
                "year" -> year
                else -> ""
            }
        }
    }

    private companion object {
        val TOKEN = Regex("\\{([A-Za-z_]+)\\}")
    }
}

private val MONTHS_FULL = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"
)

/**
 * The tokens for a poster made of [blocks] on [anchor] (an epoch day, see [FlexContent.anchor]).
 *  - `{gap}`: the gap of the first Before / after container that is on ([FlexGap.length] and unit: "1 year", "3 months").
 *  - `{month}` and `{year}`: the day the first window of the poster ends on, else the anchor. The first window is that of the first card
 *    that is on, is not inside a container, asks for a period or a graph (a container, a graph, period totals, metric change) and has a
 *    span that is not all time; a container's is its AFTER window. So "Month in review" says the month it shows: the current one, or
 *    the previous one when it was set to start from it.
 */
fun flexTitleTokens(blocks: List<FlexBlock>, anchor: Int): FlexTitleTokens {
    val gap = blocks.firstOrNull { it.enabled && it.type == FlexBlockType.COMPARE }?.time?.forHousing()?.compare?.gap?.let { it.unit.count(it.length) }.orEmpty()
    val end = blocks.firstNotNullOfOrNull { b ->
        if (!b.enabled || b.parent != 0 || b.time.span.isAll) return@firstNotNullOfOrNull null
        when {
            b.type == FlexBlockType.COMPARE -> b.time.forHousing().afterEnd(anchor)
            b.dataNeed().let { it == FlexDataNeed.PERIOD || it == FlexDataNeed.GRAPH } -> b.time.main(anchor).end
            else -> null
        }
    } ?: anchor
    val day = flexCivil(end)
    return FlexTitleTokens(gap, MONTHS_FULL[day.month - 1], day.year.toString())
}

// ---- Cards saved before containers ----

/** Replaces leaf [from] by leaf [to] in a layout tree. */
private fun flexSwapLeaf(node: TileNode, from: Int, to: Int): TileNode = when (node) {
    is TileLeaf -> if (node.id == from) TileLeaf(to) else node
    is TileGroup -> node.copy(children = node.children.map { flexSwapLeaf(it, from, to) })
}

/**
 * This poster with the before / after cards of the last version (a card of the poster with its own [FlexBlock.pair], [housingKind] set) wrapped in
 * containers: the cards of one [FlexBlock.group] share one container, any other such card gets its own. The container takes the first card's
 * place (in the card order and in the layout), its [FlexPair] and its time; the cards move inside it (their own settings kept, `pair` and `group`
 * cleared). A poster with no such card comes back as it is. Run on every saved spec when it is read; the bindings follow with [forCompareContainers].
 */
fun FlexSpec.withCompareContainers(): FlexSpec {
    val old = blocks.filter { it.parent == 0 && it.type != FlexBlockType.COMPARE && it.pair != null && it.housingKind != null }
    if (old.isEmpty()) return this
    val units = old.groupBy { if (it.group != 0) it.group else -it.id }.values
    var nextId = nextBlockId()
    val boxes = HashMap<Int, FlexBlock>()      // first member's id -> its container
    val moved = HashMap<Int, Int>()            // member id -> container id
    for (members in units) {
        val lead = members.first()
        val pair = lead.pair ?: FlexPair()
        val id = nextId++
        boxes[lead.id] = FlexBlock(
            id = id, type = FlexBlockType.COMPARE, enabled = members.any { it.enabled },
            time = lead.time.forHousing(), pair = pair
        )
        members.forEach { moved[it.id] = id }
    }
    val next = blocks.flatMap { b ->
        val inside = moved[b.id]
        when {
            inside == null -> listOf(b)
            else -> listOfNotNull(boxes[b.id], b.copy(parent = inside, pair = null, group = 0))
        }
    }
    var tree = layout
    if (tree != null) {
        for ((lead, box) in boxes) tree = flexSwapLeaf(tree!!, lead, box.id)
        val gone = moved.keys - boxes.keys
        tree = TileTree.prune(tree, TileTree.leaves(tree).filter { it !in gone }.toSet())
    }
    return copy(blocks = next, layout = tree)
}

/**
 * [this] (the person's choices for [before], the poster as it was) carried over to [after] (= `before.withCompareContainers()`): each new container
 * starts with the dates its first card had (sessions and windows).
 */
fun FlexBindings.forCompareContainers(before: FlexSpec, after: FlexSpec): FlexBindings {
    val known = before.blocks.map { it.id }.toSet()
    var out = this
    for (box in after.blocks.filter { it.type == FlexBlockType.COMPARE && it.id !in known }) {
        val lead = after.blocks.firstOrNull { it.parent == box.id } ?: continue
        val v = this[lead.id] ?: continue
        out = out + (box.id to FlexBinding(sessionId = v.sessionId, beforeSessionId = v.beforeSessionId, time = v.time))
    }
    return out
}

/**
 * How many points in time of a timeline ([FlexPair.points]) the poster of this shape has columns for: all four on a Wide poster, three on a Square
 * or Post one, two on a Story or a free size. A timeline with more points is drawn with its points one under another (never side by side).
 */
fun flexMaxPointColumns(aspect: FlexAspect): Int = when (aspect) {
    FlexAspect.WIDE -> 4
    FlexAspect.SQUARE, FlexAspect.PORTRAIT -> 3
    FlexAspect.STORY, FlexAspect.FREE -> 2
}
