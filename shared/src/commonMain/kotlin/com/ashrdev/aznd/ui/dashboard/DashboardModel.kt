package com.ashrdev.aznd.ui.dashboard

import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.theme.BorderKind
import com.ashrdev.aznd.ui.theme.FillAnchor
import com.ashrdev.aznd.ui.theme.FillBase
import com.ashrdev.aznd.ui.theme.FillStyle
import com.ashrdev.aznd.ui.theme.GradientKind
import com.ashrdev.aznd.ui.theme.GradientSpec
import com.ashrdev.aznd.ui.theme.PatternSpec
import com.ashrdev.aznd.ui.theme.TaperLine

enum class DashWidgetType(val id: String, val label: String, val blurb: String) {
    CALORIES("calories", "Calories", "Today's calories on a ring"),
    STREAK("streak", "Streak counter", "A running streak and its days"),
    LATEST_WORKOUT("latest_workout", "Latest workout", "Your last session at a glance"),
    GRAPH("graph", "Graph", "One or two variables over time"),
    BODY_MODEL("body_model", "3D model", "The body model for strength, tape or composition"),
    SHORTCUT("shortcut", "Shortcut", "Jump straight to a screen"),
    TOP_LIFT("top_lift", "Top lift", "One of your heaviest lifts by estimated 1RM"),
    LOOKBACK("lookback", "Lookback", "Recaps: recent weeks, on this day, records, month vs month");

    companion object {
        fun fromId(id: String?): DashWidgetType? = entries.firstOrNull { it.id == id }
    }
}

enum class DashSize(val id: String, val label: String, val factor: Float) {
    SMALL("s", "S", 0.85f),
    NORMAL("m", "M", 1f),
    LARGE("l", "L", 1.25f);

    companion object {
        fun fromId(id: String?): DashSize = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class DashCalorieView(val id: String, val label: String) {
    NET("net", "Net"),
    MACROS("macros", "Macros");

    companion object {
        fun fromId(id: String?): DashCalorieView = entries.firstOrNull { it.id == id } ?: NET
    }
}

/** What a Lookback widget recaps. */
enum class DashLookbackMode(val id: String, val label: String) {
    RECENT("recent", "Recent weeks recap"),
    ON_THIS_DAY("on_this_day", "On this day"),
    RECORDS("records", "Records & milestones"),
    MONTH_VS_MONTH("month_vs_month", "Month vs last month");

    companion object {
        fun fromId(id: String?): DashLookbackMode = entries.firstOrNull { it.id == id } ?: RECENT
    }
}

/** How far back the "Recent weeks recap" looks. */
enum class DashLookbackSpan(val id: String, val label: String, val days: Int) {
    WEEK("week", "Past week", 7),
    FOUR_WEEKS("4weeks", "Past 4 weeks", 28);

    companion object {
        fun fromId(id: String?): DashLookbackSpan = entries.firstOrNull { it.id == id } ?: WEEK
    }
}

/** How a streak widget shows its streak: the number, or a calendar of its days. */
enum class DashStreakView(val id: String, val label: String) {
    NUMBER("number", "Number"),
    MONTH("month", "Month grid"),
    WEEK("week", "Week strip"),
    YEAR("year", "Year heatmap");

    val calendar: Boolean get() = this != NUMBER

    companion object {
        fun fromId(id: String?): DashStreakView = entries.firstOrNull { it.id == id } ?: NUMBER
    }
}

/** The meal a "Log food" shortcut opens the food logger on (the logger names the entry after it). */
enum class DashMeal(val id: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack");

    companion object {
        fun fromId(id: String?): DashMeal = entries.firstOrNull { it.id == id } ?: LUNCH
    }
}

enum class DashModel(val id: String, val label: String) {
    STRENGTH("strength", "Strength"),
    MEASUREMENTS("measurements", "Measurements"),
    COMPOSITION("composition", "Composition");

    companion object {
        fun fromId(id: String?): DashModel = entries.firstOrNull { it.id == id } ?: STRENGTH
    }
}

enum class DashShortcut(val id: String, val label: String) {
    WORKOUTS("workouts", "Workouts"),
    WORKOUT("workout", "Workout"),
    WORKOUT_HISTORY("workout_history", "Workout history"),
    STREAKS("streaks", "Routines"),
    NEW_STREAK("new_streak", "New streak"),
    SAVED_DAYS("saved_days", "Saved days"),
    MACROS("macros", "Nutrition"),
    LOG_FOOD("log_food", "Log food to a meal"),
    BODY("body", "Body"),
    BODY_HISTORY("body_history", "Body history"),
    SHARE("share", "Flex"),
    SETTINGS("settings", "Settings"),
    MANAGE_DATA("manage_data", "Manage data");

    companion object {
        fun fromId(id: String?): DashShortcut = entries.firstOrNull { it.id == id } ?: WORKOUTS
    }
}

data class DashWidget(
    val id: Int,
    val type: DashWidgetType,
    val size: DashSize = DashSize.NORMAL,
    val rank: Int = 1,
    val streakId: Long = -1L,
    val variables: List<String> = emptyList(),
    val shortcut: DashShortcut = DashShortcut.WORKOUTS,
    val workoutId: Long = -1L,
    val calorieView: DashCalorieView = DashCalorieView.NET,
    val model: DashModel = DashModel.STRENGTH,
    val lookback: DashLookbackMode = DashLookbackMode.RECENT,
    val span: DashLookbackSpan = DashLookbackSpan.WEEK,
    val streakView: DashStreakView = DashStreakView.NUMBER,
    val meal: DashMeal = DashMeal.LUNCH
)

object DashDefaults {
    const val MAX_WIDGETS = 12
    const val MAX_PRESETS = 20
    const val NAME_MAX = 30
    const val FIRST_PRESET_NAME = "Main"
    const val MAX_VARIABLES = 2
    const val MAX_RANK = 10
    const val FIRST_GRAPH_VARIABLE = "bodyweight"

    /** How many of the starting presets are shown as pages (the first ones). */
    const val START_PAGES = 3

    /** The widgets a preset starts with: the Overview set. A new preset ([DashPresetStart.DEFAULTS]) and a user-made preset that is reset get it. */
    fun widgets(largeDevice: Boolean = false): List<DashWidget> = widgetsOf(DashTemplate.OVERVIEW, largeDevice)

    /**
     * The widgets of template [t]. [largeDevice]: where room allows, a few more (a second and third streak, more lifts, more Lookbacks).
     * Every graph variable is one of [DashboardSeries]'s.
     */
    fun widgetsOf(t: DashTemplate, largeDevice: Boolean = false): List<DashWidget> = when (t) {
        DashTemplate.OVERVIEW -> buildList {
            add(DashWidgetType.CALORIES.new())
            // Large windows: the ring has a graph of the same food beside it, and the pair takes the room the text tiles leave.
            if (largeDevice) add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.CALORIES)))
            add(DashWidgetType.STREAK.new(rank = 1))
            if (largeDevice) add(DashWidgetType.STREAK.new(rank = 2))
            add(DashWidgetType.LATEST_WORKOUT.new())
            // There is no shortcut that starts a workout without naming one, so the Workouts list is the way in.
            add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.WORKOUTS))
            add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.LOG_FOOD, meal = DashMeal.LUNCH))
            if (largeDevice) add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.WORKOUT_HISTORY))
        }
        DashTemplate.STATISTICS -> buildList {
            add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.BODYWEIGHT)))
            add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.VOLUME)))
            // Three graphs side by side on a wide window are each tall and narrow, and most people log no body fat: two graphs and the four lifts.
            if (!largeDevice) add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.BODY_FAT)))
            for (r in 1..(if (largeDevice) 4 else 2)) add(DashWidgetType.TOP_LIFT.new(rank = r))
        }
        DashTemplate.LOOKBACK -> buildList {
            add(DashWidgetType.LOOKBACK.new(lookback = DashLookbackMode.RECENT, span = DashLookbackSpan.WEEK))
            if (largeDevice) {
                add(DashWidgetType.LOOKBACK.new(lookback = DashLookbackMode.MONTH_VS_MONTH))
                add(DashWidgetType.LOOKBACK.new(lookback = DashLookbackMode.RECORDS))
                // The year of days and the volume behind the recaps: the pictures that fill what the three text tiles leave.
                add(DashWidgetType.STREAK.new(rank = 1, streakView = DashStreakView.YEAR))
                add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.VOLUME)))
            }
        }
        // "calories" (Calories eaten) is the graph series that is about food.
        DashTemplate.NUTRITION -> buildList {
            add(DashWidgetType.CALORIES.new())
            add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.CALORIES)))
            add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.LOG_FOOD, meal = DashMeal.LUNCH))
            if (largeDevice) add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.MACROS))
        }
        DashTemplate.STRENGTH -> buildList {
            for (r in 1..4) add(DashWidgetType.TOP_LIFT.new(rank = r))
            add(DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.VOLUME)))
            add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.WORKOUTS))
            if (largeDevice) add(DashWidgetType.SHORTCUT.new(shortcut = DashShortcut.WORKOUT_HISTORY))
        }
        DashTemplate.BODY -> listOf(
            DashWidgetType.BODY_MODEL.new(model = DashModel.STRENGTH),
            DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.BODY_FAT)),
            DashWidgetType.GRAPH.new(variables = listOf(DashboardSeries.BODYWEIGHT))
        )
        // Large windows show the streak as its month of days, a picture that sits beside the ring and fills the page with it.
        DashTemplate.MINIMAL -> listOf(
            DashWidgetType.CALORIES.new(),
            DashWidgetType.STREAK.new(rank = 1, streakView = if (largeDevice) DashStreakView.MONTH else DashStreakView.NUMBER)
        )
    }.mapIndexed { i, w -> w.copy(id = i + 1) }

    /** The widgets that resetting [p] restores: its template's, or for a preset made by hand the Overview set. */
    fun resetWidgets(p: DashPreset, largeDevice: Boolean = false): List<DashWidget> =
        widgetsOf(DashTemplate.fromId(p.template) ?: DashTemplate.OVERVIEW, largeDevice)

    /** The same words the "Reset page" dialogs show. */
    fun resetNote(p: DashPreset): String {
        val t = DashTemplate.fromId(p.template)
        return if (t != null) "Back to the ${t.label} widgets, arranged automatically."
        else "This page was made by hand, so it goes back to the Overview widgets (calories, streak, latest workout and shortcuts), arranged automatically."
    }

    /** What a fresh dashboard holds: every template as a preset, the first [START_PAGES] of them shown as pages. */
    fun presets(largeDevice: Boolean = false): List<DashPreset> =
        DashTemplate.entries.mapIndexed { i, t -> DashPreset(i + 1, t.label, widgetsOf(t, largeDevice), template = t.id) }

    /** The pages of a fresh dashboard: Overview, Statistics and Lookback. */
    fun pages(largeDevice: Boolean = false): List<DashPreset> = presets(largeDevice).take(START_PAGES)

    private fun DashWidgetType.new(
        rank: Int = 1,
        variables: List<String> = emptyList(),
        shortcut: DashShortcut = DashShortcut.WORKOUTS,
        model: DashModel = DashModel.STRENGTH,
        lookback: DashLookbackMode = DashLookbackMode.RECENT,
        span: DashLookbackSpan = DashLookbackSpan.WEEK,
        meal: DashMeal = DashMeal.LUNCH,
        streakView: DashStreakView = DashStreakView.NUMBER
    ) = DashWidget(0, this, rank = rank, variables = variables, shortcut = shortcut, model = model, lookback = lookback, span = span, meal = meal, streakView = streakView)

    fun fresh(type: DashWidgetType, existing: List<DashWidget>): DashWidget {
        val id = (existing.maxOfOrNull { it.id } ?: 0) + 1
        return when (type) {
            DashWidgetType.STREAK -> DashWidget(id, type, rank = (existing.count { it.type == type } + 1).coerceAtMost(MAX_RANK))
            DashWidgetType.TOP_LIFT -> DashWidget(id, type, rank = (existing.count { it.type == type } + 1).coerceAtMost(MAX_RANK))
            DashWidgetType.GRAPH -> DashWidget(id, type, variables = listOf(FIRST_GRAPH_VARIABLE))
            else -> DashWidget(id, type)
        }
    }
}

/** The starting presets. A preset remembers which one it came from (hidden), so "Reset page" can restore it. */
enum class DashTemplate(val id: String, val label: String) {
    OVERVIEW("overview", "Overview"),
    STATISTICS("statistics", "Statistics"),
    LOOKBACK("lookback", "Lookback"),
    NUTRITION("nutrition", "Nutrition"),
    STRENGTH("strength", "Strength"),
    BODY("body", "Body"),
    MINIMAL("minimal", "Minimal");

    companion object {
        fun fromId(id: String?): DashTemplate? = entries.firstOrNull { it.id == id }
    }
}

/**
 * A saved dashboard: its widgets and, once arranged by hand, its tiling. The dashboard shows the
 * presets listed as its active pages, one above the other.
 */
data class DashPreset(
    val id: Int,
    val name: String,
    val widgets: List<DashWidget> = emptyList(),
    val layout: TileNode? = null,
    /** The [DashTemplate] id this preset started from (hidden); null for one made by hand. */
    val template: String? = null
)

/** What a new preset starts with. */
enum class DashPresetStart(val label: String) {
    DEFAULTS("Overview widgets"),
    EMPTY("Empty")
}

enum class DashBgMode(val id: String, val label: String) {
    THEME("theme", "App theme"),
    SOLID("solid", "Solid"),
    GRADIENT("gradient", "Gradient"),
    PHOTO("photo", "Photo");

    companion object {
        fun fromId(id: String?): DashBgMode = entries.firstOrNull { it.id == id } ?: THEME
    }
}

enum class DashTileStyle(val id: String, val label: String) {
    THEME("theme", "App theme"),
    FILLED("filled", "Filled"),
    OUTLINE("outline", "Outline"),
    GLASS("glass", "Glass"),
    NONE("none", "None");

    companion object {
        fun fromId(id: String?): DashTileStyle = entries.firstOrNull { it.id == id } ?: THEME
    }
}

/**
 * How every dashboard page looks: Flex's Look settings without its themes. The defaults follow the
 * app theme, so a dashboard nobody has styled looks exactly as before. Sizes are in dp.
 */
data class DashLook(
    val bgMode: DashBgMode = DashBgMode.THEME,
    val bgA: Int = 0xFF141B2D.toInt(),
    val bgB: Int = 0xFF3A2152.toInt(),
    val gradientAngle: Int = 135,
    /** An advanced gradient (any number of colours). Null = the two-colour one from [bgA], [bgB] and [gradientAngle]. */
    val bgGradient: GradientSpec? = null,
    val bgPatterns: List<PatternSpec> = emptyList(),
    val bgGradientAnchor: FillAnchor = FillAnchor.ELEMENT,
    val bgPatternAnchor: FillAnchor = FillAnchor.SCREEN,
    val photoUri: String? = null,
    val photoBlur: Float = 0.3f,
    val photoDim: Float = 0.4f,
    /** Off: text, accent and tiles take the app theme's colours. */
    val customColors: Boolean = false,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val accent: Int = 0xFF8AB4FF.toInt(),
    val tileColor: Int = 0xFF1E2638.toInt(),
    val font: FlexFont = FlexFont.SANS,
    val textScale: Float = 1f,
    /** Every tile's content is drawn this much bigger or smaller (on top of each widget's own S / M / L). */
    val moduleScale: Float = 1f,
    val side: Float = 16f,
    val top: Float = 16f,
    val gap: Float = DashMetrics.GAP,
    val tiles: DashTileStyle = DashTileStyle.THEME,
    val tileAlpha: Float = 1f,
    val tileFill: FillStyle = FillStyle.Plain,
    val tileBorderKind: BorderKind = BorderKind.OUTLINE,
    /** 0 keeps each tile style's own edge (none, a thin outline, a glass rim). */
    val tileBorder: Float = 0f,
    val tileBorderColor: Int = 0xFF8AB4FF.toInt(),
    val tileRadius: Float = 16f,
    val lineTaper: TaperLine = TaperLine()
) {
    fun backgroundFill(): FillStyle = FillStyle(
        base = if (bgMode == DashBgMode.GRADIENT) FillBase.GRADIENT else FillBase.SOLID,
        gradient = bgGradient ?: GradientSpec.of(GradientKind.LINEAR, gradientAngle, bgA, bgB),
        patterns = bgPatterns,
        gradientAnchor = bgGradientAnchor,
        patternAnchor = bgPatternAnchor
    )

    /** What changes the size of a tile's content, so its layout must be worked out again. */
    val sizing: String get() = "$moduleScale/$textScale/${font.name}/$gap"
}
