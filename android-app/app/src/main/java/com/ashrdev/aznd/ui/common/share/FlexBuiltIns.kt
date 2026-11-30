package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.calendar.CalendarZoom
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode

// ---------------------------------------------------------------------------------------------
// The built-in designs: the menu blueprints (one per screen with a Share button, shipped as "<Screen> share" presets assigned to
// their screen) and the comparison presets of the Presets list. Pure data (no Android): the JVM harness compiles this file.
// Every spec is explicit. A spec with layout = null is arranged by the tiling engine (auto align on open). Some presets
// whose story depends on the arrangement (two equal heroes) ship a hand-made tree instead, which the editor keeps.
// "Then vs now" is hand-made too: Then and Now are two equal columns ([FlexBlock.group] ties each session's cards together).
// ---------------------------------------------------------------------------------------------

/**
 * One preset per place a card can be shared from. A preset decides which blocks a card starts with and
 * how it looks; the person's edits are remembered per preset (see [FlexPresetStore]). The arguments a
 * preset needs travel in the route: [a] / [b] are ids, [s] is a text key.
 *
 *  HOME        none                         the general "flex" card: streaks, top lifts
 *  SESSION     a = session id               one finished session
 *  WORKOUT     a = workout id               a saved workout (template)
 *  EXERCISE    a = workout id, b = exercise id   one exercise's 1RM progress
 *  STREAK_DAY  a = streak id, s = date      one saved streak day
 */
enum class FlexPreset(val id: String, val label: String) {
    HOME("home", "Flex"),
    SESSION("session", "Workout session"),
    WORKOUT("workout", "Workout"),
    EXERCISE("exercise", "Exercise"),
    STREAK_DAY("streak_day", "Streak day");

    companion object {
        fun fromId(id: String?): FlexPreset = entries.firstOrNull { it.id == id } ?: HOME
    }
}

/**
 * A built-in preset of the Presets list: a stable [key] (stored on the preset), its [name] and the [spec] it ships with.
 * [menus] are the screens it ships assigned to; empty for the comparison presets.
 */
data class FlexComparisonPreset(val key: String, val name: String, val spec: FlexSpec, val menus: Set<FlexPreset> = emptySet())

/** The screens with a Share button that a preset can be assigned to (never Home: its Share opens the Presets list), in list order. */
val FLEX_MENU_SCREENS: List<FlexPreset> =
    listOf(FlexPreset.SESSION, FlexPreset.WORKOUT, FlexPreset.EXERCISE, FlexPreset.STREAK_DAY)

/** The two card groups ([FlexBlock.group]) of "Then vs now": the earlier session's cards and the later one's. */
const val FLEX_GROUP_THEN = 1
const val FLEX_GROUP_NOW = 2

/** How far before Now the Then session of "Then vs now" is looked for. */
private val THEN_GAP = FlexCompare(FlexGap(3, FlexTimeUnit.MONTH))

/** The shipped key of the "<Screen> share" preset of [source]. */
fun flexMenuShippedKey(source: FlexPreset): String = "menu_${source.id}"

/**
 * Every built-in preset in list order: the comparison presets, then one "<Screen> share" per menu screen
 * ([flexBuiltInBlueprint], assigned to its screen).
 */
fun flexShippedPresets(): List<FlexComparisonPreset> =
    flexComparisonPresets() + FLEX_MENU_SCREENS.map { s ->
        FlexComparisonPreset(flexMenuShippedKey(s), "${s.label} share", flexBuiltInBlueprint(s), setOf(s))
    }

private fun leaf(id: Int): TileNode = TileLeaf(id)

/** A column of tiles (heights follow the content). */
private fun col(vararg n: TileNode): TileNode = TileGroup(true, n.toList(), List(n.size) { 0f })

/** A row of tiles with equal widths. */
private fun evenRow(vararg n: TileNode): TileNode = TileGroup(false, n.toList(), List(n.size) { 1f })

/** A row of tiles whose widths follow their content. */
private fun row(vararg n: TileNode): TileNode = TileGroup(false, n.toList(), List(n.size) { 0f })

private fun builtIn(
    id: Int,
    type: FlexBlockType,
    enabled: Boolean = true,
    variant: Int = 0,
    limit: Int = 3,
    flag: Boolean = true,
    text: String = "",
    stat: FlexWorkoutStat = FlexWorkoutStat.TOP_SET,
    graph: FlexGraphConfig = FlexGraphConfig(),
    time: FlexTime = FlexTime(),
    cal: FlexCalendarSpec = FlexCalendarSpec(),
    group: Int = 0,
    then: FlexCompare? = null,
    focus: FlexFocus = FlexFocus.CHANGE
) = FlexBlock(
    id = id, type = type, enabled = enabled, variant = variant, keys = null, limit = limit, text = text, flag = flag,
    stat = stat, graph = graph, time = time, cal = cal, group = group, then = then, focus = focus
)

/** The look of a built-in: the palette on the given card size, with no filled panels behind the cards (the poster stays open, empty room stays empty). */
private fun builtInLook(palette: FlexPalette, aspect: FlexAspect): FlexStyle = flexStyleOf(palette, aspect).copy(panel = FlexPanel.NONE)

/** A graph of these metrics (their subjects are asked when the poster is made). */
private fun lines(vararg metric: String) = FlexGraphConfig(metric.map { FlexGraphLine(it) })

// The windows the built-ins use (see FlexTime.kt). "To date" windows start on the 1st of the month / year and end on the anchor.
private val THREE_MONTHS = FlexSpan(3, FlexTimeUnit.MONTH)
private val SIX_MONTHS = FlexSpan(6, FlexTimeUnit.MONTH)
private val MONTH_TO_DATE = FlexSpan(1, FlexTimeUnit.MONTH, calendar = true)
private val YEAR_TO_DATE = FlexSpan(1, FlexTimeUnit.YEAR, calendar = true)

/** The earlier window of a comparison: the same window one month / one year before (linked: stepping one steps both). */
private val MONTH_EARLIER = FlexCompare(FlexGap(1, FlexTimeUnit.MONTH))
private val YEAR_EARLIER = FlexCompare(FlexGap(1, FlexTimeUnit.YEAR))

/** A Metric change card: [metric]'s value now, in the earlier window and the change, leading with [focus]. Variant 2 is the Hero look. */
private fun metricCard(id: Int, metric: String, time: FlexTime, focus: FlexFocus = FlexFocus.CHANGE, variant: Int = 2) =
    builtIn(id, FlexBlockType.WORKOUT_STATS, variant = variant, stat = FlexWorkoutStat.METRIC, graph = lines(metric), time = time, focus = focus)

/** A Period totals card (sessions, volume, sets, time) over [time]; with a comparison each label says the change. */
private fun periodCard(id: Int, time: FlexTime, variant: Int = 0) =
    builtIn(id, FlexBlockType.WORKOUT_STATS, variant = variant, flag = false, stat = FlexWorkoutStat.PERIOD, time = time)

/**
 * The blueprint a screen ships with (its "<Screen> share" preset): hand-designed, at most one photo slot (a slot turns itself off when the item has no picture),
 * the optional extras (Text, a second stat) off. They follow the poster's roles ([FlexRole]) and ONE focal point: a title leads with a few
 * statistics and a short list under it, the spare room left empty; or a photo leads, takes the room the text leaves, and the title and
 * statistics sit below it. A big number (a hero) is the focal point only where it is the story. [FlexPreset.HOME] has no blueprint (its Share opens the Presets list); it gets
 * a small overview only so the function is total.
 */
fun flexBuiltInBlueprint(source: FlexPreset): FlexSpec = when (source) {
    // The photo leads when the session has one; with none it is left out and the title leads.
    FlexPreset.SESSION -> FlexSpec(
        builtInLook(FlexPalettes.Ember, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.PHOTO, variant = 0),
            builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, flag = false, stat = FlexWorkoutStat.SESSION),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 0, limit = 1, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.EXERCISES, variant = 1, limit = 5, flag = false),
            builtIn(6, FlexBlockType.TEXT, enabled = false, text = "Another one done.")
        ),
        layout = col(leaf(2), leaf(1), leaf(3), leaf(5))
    )

    // The title and the plan, nothing else.
    FlexPreset.WORKOUT -> FlexSpec(
        builtInLook(FlexPalettes.Forest, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.WORKOUT_PLAN, variant = 0, limit = 8, flag = true),
            builtIn(3, FlexBlockType.TEXT, enabled = false, text = "Try it with me.")
        )
    )

    // The best lift is the focal point; its 1RM over the past six months under it. The Exercise screen supplies the exercise.
    FlexPreset.EXERCISE -> FlexSpec(
        builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
            builtIn(3, FlexBlockType.GRAPH, graph = lines("e1rm"), time = FlexTime(SIX_MONTHS)),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 1, limit = 3, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "New best.")
        )
    )

    // The streak's number is the focal point; the photo (when the day has one) leads and the note ends the poster.
    FlexPreset.STREAK_DAY -> FlexSpec(
        builtInLook(FlexPalettes.Violet, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 2),
            builtIn(2, FlexBlockType.STREAKS, variant = 2, limit = 1),
            builtIn(3, FlexBlockType.PHOTO, variant = 0),
            builtIn(4, FlexBlockType.DAY_NOTE, variant = 0),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "Showing up.")
        ),
        layout = col(leaf(3), leaf(1), leaf(2), leaf(4))
    )

    FlexPreset.HOME -> FlexSpec(
        builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER),
            builtIn(2, FlexBlockType.STREAKS, variant = 0, limit = 3),
            builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM)
        )
    )
}

/**
 * The presets that ship in the Presets list, in list order. Their graphs fix the kind of metric and leave the subject (which exercise,
 * which streak) to be asked when the poster is made; [defaultBindings] can start them from the person's own data (their top two
 * lifts, their top streak ...). Each has one focal point: the title (a few statistics, a graph or a list under it), or a hero number
 * where the number is the story. The windows of a comparison are linked ([FlexCompare.linked]), so stepping one steps both.
 */
fun flexComparisonPresets(): List<FlexComparisonPreset> {
    return listOf(
        FlexComparisonPreset(
            "this_vs_last_month", "This month vs last month",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "This month vs last month"),
                    // The month so far against the same days of last month: the graph draws last month's volume as an overlay.
                    periodCard(2, FlexTime(MONTH_TO_DATE, 0, MONTH_EARLIER)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(MONTH_TO_DATE, 0, MONTH_EARLIER))
                )
            )
        ),
        FlexComparisonPreset(
            "this_vs_last_year", "This year vs last year",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "This year vs last year"),
                    // The year so far against the same days of last year.
                    periodCard(2, FlexTime(YEAR_TO_DATE, 0, YEAR_EARLIER)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(YEAR_TO_DATE, 0, YEAR_EARLIER))
                )
            )
        ),
        FlexComparisonPreset(
            "past_3_months", "Past 3 months",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Past 3 months"),
                    builtIn(2, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(zoom = CalendarZoom.QUADRANT, source = "workouts")),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(THREE_MONTHS)),
                    builtIn(4, FlexBlockType.STREAKS, variant = 0, limit = 1)
                )
            )
        ),
        FlexComparisonPreset(
            "then_vs_now", "Then vs now",
            FlexSpec(
                builtInLook(FlexPalettes.Ember, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Then vs now"),
                    // Each side is a column: the Session stats (a THEN / NOW kicker, the day, the stats as rows) over its exercises. Then is the
                    // session of the same workout nearest to Now's date three months earlier (see FlexThen.kt); the person can step or unlink it.
                    builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 2, flag = true, stat = FlexWorkoutStat.SESSION, group = FLEX_GROUP_THEN, then = THEN_GAP),
                    builtIn(3, FlexBlockType.EXERCISES, variant = 2, limit = 4, flag = false, group = FLEX_GROUP_THEN, then = THEN_GAP),
                    builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 2, flag = true, stat = FlexWorkoutStat.SESSION, group = FLEX_GROUP_NOW),
                    builtIn(5, FlexBlockType.EXERCISES, variant = 2, limit = 4, flag = false, group = FLEX_GROUP_NOW)
                ),
                // The title on top, Then and Now side by side under it: two equal columns, the stats over the exercises in each.
                layout = col(leaf(1), evenRow(col(leaf(2), leaf(3)), col(leaf(4), leaf(5))))
            ),
            setOf(FlexPreset.SESSION)
        ),
        FlexComparisonPreset(
            "lift_vs_lift", "Lift vs lift",
            FlexSpec(
                builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Lift vs lift"),
                    builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 2, limit = 1, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 2, limit = 1, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("e1rm", "e1rm"), time = FlexTime(SIX_MONTHS))
                ),
                // The two lifts side by side under the title, the compare graph across the full width under them.
                layout = col(leaf(1), evenRow(leaf(2), leaf(3)), leaf(4))
            )
        ),
        FlexComparisonPreset(
            "exercise_progress", "Exercise progress",
            FlexSpec(
                builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER),
                    builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("e1rm"), time = FlexTime(SIX_MONTHS))
                )
            ),
            setOf(FlexPreset.EXERCISE)
        ),
        FlexComparisonPreset(
            "exercise_year_ago", "Same exercise, 1 year ago",
            FlexSpec(
                builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER),
                    // 1RM by default; the card's Metric field (Best set of an exercise) changes what is compared.
                    metricCard(2, "e1rm", FlexTime(THREE_MONTHS, 0, YEAR_EARLIER)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("e1rm"), time = FlexTime(THREE_MONTHS, 0, YEAR_EARLIER))
                )
            ),
            setOf(FlexPreset.EXERCISE)
        ),
        FlexComparisonPreset(
            "weight_year_ago", "Weight, 1 year ago",
            FlexSpec(
                builtInLook(FlexPalettes.Forest, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Weight, 1 year ago"),
                    // The change leads; the card's "Leads with" option makes Now (or the earlier value) lead instead.
                    metricCard(2, "bodyweight", FlexTime(THREE_MONTHS, 0, YEAR_EARLIER)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("bodyweight"), time = FlexTime(THREE_MONTHS, 0, YEAR_EARLIER))
                )
            )
        ),
        FlexComparisonPreset(
            "body_fat_year_ago", "Body fat, 1 year ago",
            FlexSpec(
                builtInLook(FlexPalettes.Forest, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Body fat, 1 year ago"),
                    metricCard(2, "body_fat", FlexTime(THREE_MONTHS, 0, YEAR_EARLIER)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("body_fat"), time = FlexTime(THREE_MONTHS, 0, YEAR_EARLIER))
                )
            )
        ),
        FlexComparisonPreset(
            "progress", "Progress",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.WIDE),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Progress"),
                    builtIn(2, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(SIX_MONTHS)),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("bodyweight"), time = FlexTime(SIX_MONTHS)),
                    builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM)
                )
            )
        ),
        FlexComparisonPreset(
            "streak_board", "Streak board",
            FlexSpec(
                builtInLook(FlexPalettes.Violet, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Streaks"),
                    builtIn(2, FlexBlockType.STREAKS, variant = 0, limit = 3),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "streak:1")),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("streak_progress"))
                )
            )
        ),
        FlexComparisonPreset(
            "month_in_review", "Month in review",
            FlexSpec(
                builtInLook(FlexPalettes.Sunset, FlexAspect.STORY),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "This month"),
                    // One hero (the month's sessions, its volume, sets and time under it) and two supporting cards.
                    periodCard(2, FlexTime(MONTH_TO_DATE), variant = 2),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "workouts")),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(MONTH_TO_DATE))
                )
            )
        )
    )
}
