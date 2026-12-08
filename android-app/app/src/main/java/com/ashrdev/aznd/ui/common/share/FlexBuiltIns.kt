package com.ashrdev.aznd.ui.common.share

import com.ashrdev.aznd.domain.streaks.epochDayOf
import com.ashrdev.aznd.ui.calendar.CalendarZoom
import com.ashrdev.aznd.ui.common.tiling.TileGroup
import com.ashrdev.aznd.ui.common.tiling.TileLeaf
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.theme.BorderKind

// ---------------------------------------------------------------------------------------------
// The built-in designs: the menu blueprints (one per screen with a Share button, shipped as "<Screen> share" presets assigned to
// their screen) and the comparison presets of the Presets list. Pure data (no Android): the JVM harness compiles this file.
// Every spec is explicit. A spec with layout = null is arranged by the tiling engine (auto align on open). Some presets
// whose story depends on the arrangement (two equal heroes) ship a hand-made tree instead, which the editor keeps.
// The comparison presets are Before / after containers ([FlexBlockType.COMPARE]) holding the cards they compare: "Then vs now" holds the
// session's stats and exercises, the month / year presets period totals and a volume graph, the progress ones a hero number and a graph (or
// the progress photo and the weight). The container owns the two dates, the labels and the layout; each card inside keeps its own settings.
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

/** The card groups ([FlexBlock.group]) of "Then vs now" as saved by older versions: [FLEX_GROUP_NOW] its before / after cards, [FLEX_GROUP_THEN] the earlier session's cards. The preset itself no longer uses groups: its container holds both sessions. */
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
    } + flexPhotoPresets()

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
    focus: FlexFocus = FlexFocus.CHANGE,
    spacing: FlexSpacing = FlexSpacing.PACKED,
    hAlign: FlexAlign = FlexAlign.START,
    vAlign: FlexVAlign = FlexVAlign.TOP,
    photoRatio: Float = 0f,
    overlay: Boolean = false,
    pair: FlexPair? = null,
    parent: Int = 0
) = FlexBlock(
    id = id, type = type, enabled = enabled, variant = variant, keys = null, limit = limit, text = text, flag = flag,
    stat = stat, graph = graph, time = time, cal = cal, group = group, then = then, focus = focus,
    spacing = spacing, hAlign = hAlign, vAlign = vAlign, photoRatio = photoRatio, overlay = overlay, pair = pair, parent = parent
)

/** A card that is the poster's one big number (a hero): its content sits in the middle of its tile. Every other card is aligned to the start. */
private fun hero(id: Int, type: FlexBlockType, variant: Int, limit: Int = 3, flag: Boolean = true, stat: FlexWorkoutStat = FlexWorkoutStat.TOP_SET,
    graph: FlexGraphConfig = FlexGraphConfig(), time: FlexTime = FlexTime(), focus: FlexFocus = FlexFocus.CHANGE, group: Int = 0, then: FlexCompare? = null,
    pair: FlexPair? = null, parent: Int = 0) =
    builtIn(id, type, variant = variant, limit = limit, flag = flag, stat = stat, graph = graph, time = time, focus = focus, group = group, then = then,
        hAlign = FlexAlign.CENTER, vAlign = FlexVAlign.CENTER, pair = pair, parent = parent)

/** [top] laid over [base] at [alpha] (0..1), opaque: the colour a translucent layer shows as, worked out so a solid colour can stand in for it. */
private fun blendOver(top: Int, base: Int, alpha: Float): Int {
    fun ch(shift: Int): Int = (((top shr shift) and 0xFF) * alpha + ((base shr shift) and 0xFF) * (1f - alpha) + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * The look of a built-in: the palette on the given card size, with every tile in a card of its own. A tile is a filled panel (the
 * text colour at 5 % over the background) with a clean 2 px border (the text colour at 14 % over that panel, written as the solid
 * colour it comes to, so it draws the same whatever the painter does with a border's alpha), 24 px corners, 40 px margins and
 * padding (linked), and square card corners.
 */
private fun builtInLook(palette: FlexPalette, aspect: FlexAspect): FlexStyle {
    val ground = blendOver(palette.bgB, palette.bgA, 0.5f)
    val panel = blendOver(palette.text, ground, 0.05f)
    return flexStyleOf(palette, aspect).withPadding(40).copy(
        panel = FlexPanel.FILLED, panelColor = palette.text, panelAlpha = 0.05f, panelRadius = 24,
        panelBorderWidth = 2, panelBorderColor = blendOver(palette.text, panel, 0.14f), panelBorderKind = BorderKind.OUTLINE,
        cardRadius = 0
    )
}

/**
 * The look of a built-in that wears a shipped poster style ([key], see [FlexPosterStyles]): the poster style's text, decorations and its own
 * theme (colours, panels, corners), on the built-in margins. Used where the preset's story is the style's story (a receipt, a scoreboard).
 */
private fun styledLook(key: String, aspect: FlexAspect): FlexStyle {
    val theme = checkNotNull(FlexPosterStyles.shippedByKey(key)?.theme) { "shipped poster style $key has no theme" }
    return builtInLook(FlexPalettes.Midnight, aspect).copy(posterStyleId = FlexPosterStyles.shippedId(key)).withThemeOf(theme)
}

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

/** A Metric change card (without its what-and-when heading: the poster's title and the graph say it): [metric]'s value now, in the earlier window and the change, leading with [focus]. Variant 2 is the Hero look. */
private fun metricCard(id: Int, metric: String, time: FlexTime = FlexTime(), focus: FlexFocus = FlexFocus.CHANGE, variant: Int = 2) =
    hero(id, FlexBlockType.WORKOUT_STATS, variant = variant, flag = false, stat = FlexWorkoutStat.METRIC, graph = lines(metric), time = time, focus = focus)

/**
 * A Before / after container: [time] is each side's span and the gap between them (its windows are linked). Its two labels follow the time
 * ([FlexPair.autoLabels]) unless [labels] (before, after) are given. The cards inside are the cards that name it as their `parent` (see
 * [inside]); they take its windows.
 */
private fun compareBox(id: Int, time: FlexTime, labels: Pair<String, String>? = null) =
    builtIn(
        id, FlexBlockType.COMPARE, time = time,
        pair = if (labels == null) FlexPair() else FlexPair(beforeLabel = labels.first, afterLabel = labels.second, autoLabels = false)
    )

/** [card] placed inside the container [box]. A card inside takes its windows from the container when it is drawn ([asInside]), so its own time is left at the default. */
private fun inside(box: Int, card: FlexBlock): FlexBlock = card.copy(parent = box, time = FlexTime())

/** A Period totals card (sessions, volume, sets, time) over [time] (left out for a card inside a container, which takes the container's windows). */
private fun periodCard(id: Int, time: FlexTime = FlexTime(), variant: Int = 0) =
    if (variant == 2) hero(id, FlexBlockType.WORKOUT_STATS, variant = variant, flag = false, stat = FlexWorkoutStat.PERIOD, time = time)
    else builtIn(id, FlexBlockType.WORKOUT_STATS, variant = variant, flag = false, stat = FlexWorkoutStat.PERIOD, time = time)

/**
 * The blueprint a screen ships with (its "<Screen> share" preset): hand-designed, at most one photo slot (a slot turns itself off when the item has no picture),
 * the optional extras (Text, a second stat) off. They follow the poster's roles ([FlexRole]) and ONE focal point: a title leads with a few
 * statistics and a short list under it, the spare room left empty; or a photo leads, takes the room the text leaves, and the title and
 * statistics sit below it. A big number (a hero) is the focal point only where it is the story. [FlexPreset.HOME] has no blueprint (its Share opens the Presets list); it gets
 * a small overview only so the function is total.
 */
fun flexBuiltInBlueprint(source: FlexPreset): FlexSpec = when (source) {
    // The photo leads when the session has one (it takes a 4:3 share of the width); with none it is left out and the title leads.
    // The list is the short Compact one: the title and the statistics stay big.
    FlexPreset.SESSION -> FlexSpec(
        builtInLook(FlexPalettes.Ember, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.PHOTO, variant = 0, photoRatio = 4f / 3f),
            builtIn(2, FlexBlockType.HEADER, variant = 0),
            builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, flag = false, stat = FlexWorkoutStat.SESSION),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 0, limit = 1, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.EXERCISES, variant = 1, limit = 3, flag = true),
            builtIn(6, FlexBlockType.TEXT, enabled = false, text = "Another one done.")
        ),
        layout = col(leaf(1), leaf(2), leaf(3), leaf(5))
    )

    // A receipt for the workout: a big title at the top of the slip and the plan as lines at its foot, the room between left empty.
    FlexPreset.WORKOUT -> FlexSpec(
        styledLook("receipt", FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 1),
            builtIn(2, FlexBlockType.WORKOUT_PLAN, variant = 0, limit = 5, flag = true, spacing = FlexSpacing.EVEN),
            builtIn(3, FlexBlockType.TEXT, enabled = false, text = "Try it with me.")
        )
    )

    // The best lift is the focal point; its 1RM over the past six months under it. The Exercise screen supplies the exercise.
    FlexPreset.EXERCISE -> FlexSpec(
        builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.HEADER, variant = 0),
            hero(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, stat = FlexWorkoutStat.ONE_RM),
            builtIn(3, FlexBlockType.GRAPH, graph = lines("e1rm"), time = FlexTime(SIX_MONTHS)),
            builtIn(4, FlexBlockType.WORKOUT_STATS, enabled = false, variant = 1, limit = 3, stat = FlexWorkoutStat.TOP_SET),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "New best.")
        )
    )

    // The streak's number is the focal point; the photo (when the day has one) leads above the title and the note ends the poster.
    FlexPreset.STREAK_DAY -> FlexSpec(
        builtInLook(FlexPalettes.Violet, FlexAspect.PORTRAIT),
        listOf(
            builtIn(1, FlexBlockType.PHOTO, variant = 0),
            builtIn(2, FlexBlockType.HEADER, variant = 0),
            hero(3, FlexBlockType.STREAKS, variant = 2, limit = 1),
            builtIn(4, FlexBlockType.DAY_NOTE, variant = 0),
            builtIn(5, FlexBlockType.TEXT, enabled = false, text = "Showing up.")
        ),
        layout = col(leaf(1), leaf(2), evenRow(leaf(3), leaf(4)))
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
                    builtIn(1, FlexBlockType.HEADER, text = "Month vs last month"),
                    // The month so far (after) against the same days of last month (before): the period totals side by side, the volume of both
                    // months on one graph under them.
                    compareBox(2, FlexTime(MONTH_TO_DATE, 0, MONTH_EARLIER)),
                    inside(2, periodCard(4, variant = 1)),
                    inside(2, builtIn(3, FlexBlockType.GRAPH, graph = lines("volume")))
                )
            )
        ),
        FlexComparisonPreset(
            "this_vs_last_year", "This year vs last year",
            FlexSpec(
                builtInLook(FlexPalettes.Sunset, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Year vs last year"),
                    // The year so far (after) against the same days of last year (before), the same two cards.
                    compareBox(2, FlexTime(YEAR_TO_DATE, 0, YEAR_EARLIER)),
                    inside(2, periodCard(4, variant = 1)),
                    inside(2, builtIn(3, FlexBlockType.GRAPH, graph = lines("volume")))
                )
            )
        ),
        FlexComparisonPreset(
            "calendar_month_vs_month", "Training days, month vs month",
            FlexSpec(
                builtInLook(FlexPalettes.Ocean, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Month vs month"),
                    // The two months' calendars side by side, the streak's run on each side under them.
                    compareBox(2, FlexTime(MONTH_TO_DATE, 0, MONTH_EARLIER)),
                    inside(2, builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "workouts"))),
                    inside(2, builtIn(4, FlexBlockType.STREAKS, variant = 0, limit = 1, flag = false))
                )
            )
        ),
        FlexComparisonPreset(
            "past_3_months", "Past 3 months",
            FlexSpec(
                builtInLook(FlexPalettes.MonoDark, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Past 3 months"),
                    builtIn(2, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(zoom = CalendarZoom.QUADRANT, source = "workouts")),
                    builtIn(4, FlexBlockType.STREAKS, variant = 0, limit = 1),
                    builtIn(3, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(THREE_MONTHS))
                ),
                // The calendar is the focal point on the left, as big as the room gives it; the streak and the volume graph stack beside it.
                layout = col(leaf(1), evenRow(leaf(2), col(leaf(4), leaf(3))))
            )
        ),
        FlexComparisonPreset(
            "then_vs_now", "Then vs now",
            FlexSpec(
                styledLook("swiss", FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Then vs now"),
                    // The container holds both sessions: AFTER is the session the poster is about, BEFORE the session of the same workout nearest to
                    // three months earlier (see FlexThen.kt); the person can pick either session, or unlink them. Inside: the Session stats
                    // (the day, the stats as rows) and the exercises, their rows lined up across the two sides.
                    compareBox(2, FlexTime(compare = THEN_GAP)),
                    inside(2, builtIn(4, FlexBlockType.WORKOUT_STATS, variant = 1, flag = false, stat = FlexWorkoutStat.SESSION)),
                    inside(2, builtIn(3, FlexBlockType.EXERCISES, variant = 1, limit = 3, flag = false, spacing = FlexSpacing.EVEN))
                ),
                layout = col(leaf(1), leaf(2))
            ),
            setOf(FlexPreset.SESSION)
        ),
        FlexComparisonPreset(
            "lift_vs_lift", "Lift vs lift",
            FlexSpec(
                styledLook("scoreboard", FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Lift vs lift"),
                    // Two equal heroes, one per lift: the numbers are the scoreboard.
                    hero(2, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, flag = false, stat = FlexWorkoutStat.ONE_RM),
                    hero(3, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, flag = false, stat = FlexWorkoutStat.ONE_RM),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("e1rm", "e1rm"), time = FlexTime(SIX_MONTHS))
                ),
                // The two lifts side by side under the title, the compare graph across the full width under them.
                layout = col(leaf(1), evenRow(leaf(2), leaf(3)), leaf(4))
            )
        ),
        FlexComparisonPreset(
            "lift_progress", "Lift progress",
            FlexSpec(
                builtInLook(FlexPalettes.Ember, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Lift progress"),
                    // The best 1RM of the last six months (hero) against the six months ending a year ago, and the 1RM graph of both windows under it.
                    compareBox(2, FlexTime(SIX_MONTHS, 0, YEAR_EARLIER)),
                    inside(2, hero(3, FlexBlockType.WORKOUT_STATS, variant = 0, limit = 1, flag = false, stat = FlexWorkoutStat.ONE_RM)),
                    inside(2, builtIn(4, FlexBlockType.GRAPH, graph = lines("e1rm")))
                )
            ),
            setOf(FlexPreset.EXERCISE)
        ),
        FlexComparisonPreset(
            "weight_year_ago", "Weight, 1 year ago",
            FlexSpec(
                builtInLook(FlexPalettes.Forest, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Weight, {gap} ago"),
                    // The weight a year ago (before) and now (after) with the change between; the graph under it draws both windows.
                    compareBox(2, FlexTime(THREE_MONTHS, 0, YEAR_EARLIER)),
                    inside(2, metricCard(4, "bodyweight", focus = FlexFocus.NOW)),
                    inside(2, builtIn(3, FlexBlockType.GRAPH, graph = lines("bodyweight")))
                )
            )
        ),
        FlexComparisonPreset(
            "body_progress", "Body progress",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Body progress"),
                    // The progress photo of each side (the picture nearest its date; the person can pick either) with the weight of each side under it.
                    compareBox(2, FlexTime(FlexSpan(1, FlexTimeUnit.MONTH), 0, FlexCompare(FlexGap(3, FlexTimeUnit.MONTH))), labels = "Before" to "After"),
                    inside(2, builtIn(3, FlexBlockType.PHOTO, photoRatio = 3f / 4f)),
                    inside(2, metricCard(4, "bodyweight", focus = FlexFocus.NOW))
                )
            )
        ),
        FlexComparisonPreset(
            "body_fat_year_ago", "Body fat, 1 year ago",
            FlexSpec(
                builtInLook(FlexPalettes.Sunset, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Body fat, {gap} ago"),
                    compareBox(2, FlexTime(THREE_MONTHS, 0, YEAR_EARLIER)),
                    inside(2, metricCard(4, "body_fat", focus = FlexFocus.NOW)),
                    inside(2, builtIn(3, FlexBlockType.GRAPH, graph = lines("body_fat")))
                )
            )
        ),
        FlexComparisonPreset(
            "progress", "6 months of training",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.WIDE),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "Progress"),
                    // One graph (the volume) is the focal point: the title runs across the top, the top lifts sit beside the graph under it.
                    builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, limit = 3, stat = FlexWorkoutStat.ONE_RM, spacing = FlexSpacing.EVEN),
                    builtIn(2, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(SIX_MONTHS))
                ),
                layout = col(leaf(1), evenRow(leaf(3), leaf(2)))
            )
        ),
        FlexComparisonPreset(
            "streak_board", "Streak board",
            FlexSpec(
                builtInLook(FlexPalettes.Violet, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, variant = 2, text = "Streaks"),
                    builtIn(2, FlexBlockType.STREAKS, variant = 0, limit = 3, flag = false, spacing = FlexSpacing.EVEN),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "streak:1")),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("streak_progress"))
                ),
                // The streaks lead; the month's calendar and the progress graph share the row under them so neither is a thin sliver.
                layout = col(leaf(1), leaf(2), evenRow(leaf(3), leaf(4)))
            )
        ),
        FlexComparisonPreset(
            "month_in_review", "Month in review",
            FlexSpec(
                styledLook("editorial", FlexAspect.STORY),
                listOf(
                    builtIn(1, FlexBlockType.HEADER, text = "{month} in review"),
                    // One hero (the month's sessions, its volume, sets and time under it) and two supporting cards.
                    periodCard(2, FlexTime(MONTH_TO_DATE), variant = 2),
                    builtIn(3, FlexBlockType.CALENDAR, cal = FlexCalendarSpec(source = "workouts")),
                    builtIn(4, FlexBlockType.GRAPH, graph = lines("volume"), time = FlexTime(MONTH_TO_DATE))
                ),
                // The hero over the calendar and the volume graph side by side.
                layout = col(leaf(1), leaf(2), evenRow(leaf(3), leaf(4)))
            )
        )
    )
}

/**
 * The photo-led alternatives of the menu screens, listed after each screen's own "<Screen> share": the photo is the poster's backdrop
 * (full bleed) with the title and the numbers over it, where the scrim keeps them legible (the layout engine places them); and a photo card
 * with the title and the figures laid on it (overlay cards). A screen without a picture drops the photo and the rest still stands.
 */
fun flexPhotoPresets(): List<FlexComparisonPreset> {
    val backdrop = FLEX_PHOTO_BACKGROUND_VARIANT
    return listOf(
        FlexComparisonPreset(
            "session_photo", "Workout session on a photo",
            FlexSpec(
                builtInLook(FlexPalettes.Midnight, FlexAspect.PORTRAIT).copy(scrim = 0.6f),
                listOf(
                    builtIn(1, FlexBlockType.PHOTO, variant = backdrop),
                    builtIn(2, FlexBlockType.HEADER, variant = 0),
                    builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, flag = false, stat = FlexWorkoutStat.SESSION),
                    builtIn(4, FlexBlockType.EXERCISES, variant = 1, limit = 3, flag = true)
                )
            ),
            setOf(FlexPreset.SESSION)
        ),
        FlexComparisonPreset(
            "streak_day_photo", "Streak day on a photo",
            FlexSpec(
                builtInLook(FlexPalettes.Violet, FlexAspect.PORTRAIT).copy(scrim = 0.6f),
                listOf(
                    builtIn(1, FlexBlockType.PHOTO, variant = backdrop),
                    builtIn(2, FlexBlockType.HEADER, variant = 0),
                    hero(3, FlexBlockType.STREAKS, variant = 2, limit = 1),
                    builtIn(4, FlexBlockType.DAY_NOTE, variant = 0)
                )
            ),
            setOf(FlexPreset.STREAK_DAY)
        ),
        FlexComparisonPreset(
            "session_photo_card", "Workout session photo card",
            FlexSpec(
                builtInLook(FlexPalettes.Ember, FlexAspect.PORTRAIT),
                listOf(
                    builtIn(1, FlexBlockType.PHOTO, variant = 0),
                    builtIn(2, FlexBlockType.HEADER, variant = 0, overlay = true),
                    builtIn(3, FlexBlockType.WORKOUT_STATS, variant = 1, flag = false, stat = FlexWorkoutStat.SESSION, overlay = true),
                    builtIn(4, FlexBlockType.EXERCISES, variant = 1, limit = 3, flag = true)
                )
            ),
            setOf(FlexPreset.SESSION)
        )
    )
}

/** The shipped key of "Month in review". */
const val FLEX_MONTH_IN_REVIEW = "month_in_review"

/** Before this day of the month "Month in review" starts from the whole previous month: a few days of a new month are not a review. */
private const val FLEX_REVIEW_FROM_DAY = 7

/**
 * The choices a preset starts a poster with when nothing is shared into it (Home's Use). Only "Month in review" has any: while the day of
 * [today] (an epoch day, the poster's anchor) is before the 7th, its cards that still show the month so far (the period totals and the volume
 * graph) show the whole previous month instead, written as the [FlexBinding.time] of each: the previous month's days counted back from
 * the last day of that month. A card the person already gave another window, and any other preset, start with no choices. The title's
 * `{month}` follows the window shown (see [flexTitleTokens]), so it names that month.
 */
fun flexStartBindings(shippedKey: String?, spec: FlexSpec, today: Int): FlexBindings {
    if (shippedKey != FLEX_MONTH_IN_REVIEW) return emptyMap()
    val day = flexCivil(today).day
    if (day >= FLEX_REVIEW_FROM_DAY) return emptyMap()
    val lastOfPrevious = flexCivil(today - day)
    val days = epochDayOf(lastOfPrevious.year, lastOfPrevious.month + 1, 1) - epochDayOf(lastOfPrevious.year, lastOfPrevious.month, 1)
    val whole = FlexTime(FlexSpan(days, FlexTimeUnit.DAY), back = day)
    return spec.blocks
        .filter { it.enabled && it.parent == 0 && it.time == FlexTime(MONTH_TO_DATE) && it.dataNeed().let { n -> n == FlexDataNeed.PERIOD || n == FlexDataNeed.GRAPH } }
        .associate { it.id to FlexBinding(time = whole) }
}
