package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode

// ---------------------------------------------------------------------------------------------
// The built-in designs: the menu blueprints (one per screen with a Share button, shipped as "<Screen> share" presets flagged for
// their screen) and the comparison presets of the Presets list. Pure data (no Android): the JVM harness compiles this file.
// Every spec is explicit. A spec with layout = null is arranged by the tiling engine (auto align on open). Some presets
// whose story depends on the arrangement (two equal heroes) ship a hand-made tree instead, which the editor keeps.
// "Then vs now" leaves the arrangement to the engine and only ties each session's cards together ([FlexBlock.group]).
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
    SESSION("session", "Session"),
    WORKOUT("workout", "Workout"),
    EXERCISE("exercise", "Exercise"),
    STREAK_DAY("streak_day", "Streak day");

    companion object {
        fun fromId(id: String?): FlexPreset = entries.firstOrNull { it.id == id } ?: HOME
    }
}

/**
 * A built-in preset of the Presets list: a stable [key] (stored on the preset), its [name] and the [spec] it ships with.
 * [menus] are the screens it ships flagged for (and as the default of); empty for the comparison presets.
 */
data class FlexComparisonPreset(val key: String, val name: String, val spec: FlexSpec, val menus: Set<FlexPreset> = emptySet())

/** The screens with a Share button that a preset can be flagged for (never Home: its Share opens the Presets list), in list order. */
val FLEX_MENU_SCREENS: List<FlexPreset> =
    listOf(FlexPreset.SESSION, FlexPreset.WORKOUT, FlexPreset.EXERCISE, FlexPreset.STREAK_DAY)

/** The two card groups ([FlexBlock.group]) of "Then vs now": the earlier session's cards and the later one's. */
const val FLEX_GROUP_THEN = 1
const val FLEX_GROUP_NOW = 2

/** The shipped key of the "<Screen> share" preset of [source]. */
fun flexMenuShippedKey(source: FlexPreset): String = "menu_${source.id}"

/**
 * Every built-in preset in list order: the comparison presets, then one "<Screen> share" per menu screen
 * ([flexBuiltInBlueprint], flagged for its screen and the default of it).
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
    cal: FlexCalendarSpec = FlexCalendarSpec(),
    group: Int = 0
) = FlexBlock(
    id = id, type = type, enabled = enabled, variant = variant, keys = null, limit = limit, text = text, flag = flag,
    stat = stat, graph = graph, cal = cal, group = group
)

/**
 * The blueprint a screen ships with (its "<Screen> share" preset): hand-designed, at most one photo slot (a slot turns itself off when the item has no picture),
 * the optional extras (Text, a second stat) off. They follow the poster's roles ([FlexRole]): a title, a few statistics, a list in
 * body size, spare room left empty or given to the photo: a photo card leads the poster and takes the room the text leaves. [FlexPreset.HOME] has no blueprint (its Share opens the Presets list); it gets
 * a small overview only so the function is total.
 */
fun flexBuiltInBlueprint(source: FlexPreset): FlexSpec = when (source) {
    FlexPreset.SESSION -> FlexSpec(
        flexStyleOf(FlexPalettes.Ember, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.PHOTO, variant = 0),
            builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 0, flag = false, stat = FlexWorkoutStat.SESSION),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 0, limit = 1, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.EXERCISES, variant = 1, limit = 6, flag = false),
            builtIn(6, FlexBlockType.TEXT, enabled = false, text = "Another one done.")
        ),
        // The photo leads and takes the room the text leaves; with no photo the title leads and the room stays empty.
        layout = col(leaf(2), leaf(1), leaf(3), leaf(5))
    )

    FlexPreset.WORKOUT -> FlexSpec(
        flexStyleOf(FlexPalettes.Forest, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.WORKOUT_PLAN, variant = 0, limit = 10, flag = true),
            builtIn(3, FlexBlockType.TEXT, enabled = false, text = "Try it with me.")
        )
    )

    FlexPreset.EXERCISE -> FlexSpec(
        flexStyleOf(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
            // "This exercise's 1RM": the editor draws the sample exercise's series, sharing swaps in the shared exercise's own.
            builtIn(3, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf(FLEX_SCREEN_EXERCISE_1RM), FlexGraphRange.ALL)),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 1, limit = 3, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "New best.")
        )
    )

    FlexPreset.STREAK_DAY -> FlexSpec(
        flexStyleOf(FlexPalettes.Violet, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            builtIn(2, FlexBlockType.STREAKS, variant = 2, limit = 1),
            builtIn(3, FlexBlockType.PHOTO, variant = 0),
            builtIn(4, FlexBlockType.DAY_NOTE, variant = 0),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "Showing up.")
        ),
        // The streak and the photo are equal tiles side by side (the photo is a real tile, not a strip), the note under them.
        layout = col(leaf(1), evenRow(leaf(2), leaf(3)), leaf(4))
    )

    FlexPreset.HOME -> FlexSpec(
        flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER),
            builtIn(2, FlexBlockType.STREAKS, variant = 0, limit = 3),
            builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM)
        )
    )
}

/**
 * The presets that ship in the Presets list, in list order. Their cards carry sample ids (Exercise A / B, Streak A, the dashboard's
 * volume and bodyweight series); [defaultBindings] turns those into the person's own data (two different workouts, their top two
 * lifts, their top streak ...).
 */
fun flexComparisonPresets(): List<FlexComparisonPreset> {
    val exA = FlexGraphLoader.exerciseId("Exercise A")
    val exB = FlexGraphLoader.exerciseId("Exercise B")
    val streakProgress = FlexGraphLoader.streakId(1L, "progress")
    return listOf(
        FlexComparisonPreset(
            "then_vs_now", "Then vs now",
            FlexSpec(
                flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Then vs now"),
                    // "Then" first: the Session stats say which session and day they are ("Show session & date").
                    builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 1, flag = true, stat = FlexWorkoutStat.SESSION, group = FLEX_GROUP_THEN),
                    builtIn(3, FlexBlockType.EXERCISES, variant = 2, limit = 4, flag = false, group = FLEX_GROUP_THEN),
                    builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 1, flag = true, stat = FlexWorkoutStat.SESSION, group = FLEX_GROUP_NOW),
                    builtIn(5, FlexBlockType.EXERCISES, variant = 2, limit = 4, flag = false, group = FLEX_GROUP_NOW)
                )
            )
        ),
        FlexComparisonPreset(
            "lift_vs_lift", "Lift vs lift",
            FlexSpec(
                flexStyleOf(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Strength check"),
                    builtIn(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(4, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf(exA, exB), FlexGraphRange.MONTHS_6))
                ),
                // Two equal heroes side by side, the compare graph across the full width under them.
                layout = col(leaf(1), evenRow(leaf(2), leaf(3)), leaf(4))
            )
        ),
        FlexComparisonPreset(
            "progress", "Progress",
            FlexSpec(
                flexStyleOf(FlexPalettes.Midnight, FlexAspect.WIDE),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Progress"),
                    builtIn(2, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf("volume"), FlexGraphRange.MONTHS_3)),
                    builtIn(3, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf("bodyweight"), FlexGraphRange.MONTHS_3)),
                    builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM)
                )
            )
        ),
        FlexComparisonPreset(
            "streak_board", "Streak board",
            FlexSpec(
                flexStyleOf(FlexPalettes.Violet, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Streaks"),
                    builtIn(2, FlexBlockType.STREAKS, variant = 0, limit = 3),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "streak:1")),
                    builtIn(4, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf(streakProgress), FlexGraphRange.MONTHS_3))
                )
            )
        ),
        FlexComparisonPreset(
            "month_in_review", "Month in review",
            FlexSpec(
                flexStyleOf(FlexPalettes.Sunset, FlexAspect.STORY),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "This month"),
                    builtIn(2, FlexBlockType.GRAPH, graph = FlexGraphConfig(listOf("volume"), FlexGraphRange.WEEKS_4)),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "workouts")),
                    builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(5, FlexBlockType.STREAKS, variant = 0, limit = 3)
                ),
                // The calendar next to the 1RM rows and the streaks, so its tile is about as tall as it is.
                layout = col(leaf(1), leaf(2), row(leaf(3), leaf(4)), leaf(5))
            )
        )
    )
}
