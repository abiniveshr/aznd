package com.ashrdev.aznd.ui.calendar

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.ashrdev.aznd.ui.theme.CalendarHighlight
import com.ashrdev.aznd.ui.theme.CalendarKind
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.calendarOf
import com.ashrdev.aznd.ui.theme.readableOn
import androidx.compose.runtime.compositionLocalOf

/** What fills the day's square. */
sealed interface DayFill {
    /** Nothing. */
    object None : DayFill

    /** The calendar's base colour (the theme's accent, at full opacity) at [CalendarColors.HIGHLIGHT_ALPHA]. */
    object Highlight : DayFill

    /** Any colour you like, e.g. a score colour on the Dashboard. Text colour adapts. */
    data class Custom(val color: Color) : DayFill

    /**
     * The calendar's base colour at a strength from 0 to 1. The strength *is* the colour's
     * opacity: 1 is solid (the brightest) and smaller values fade toward the background.
     * Any non-zero [fraction] is kept at or above [minAlpha] so a tiny value never vanishes.
     * Build it from raw numbers with [intensityFill], which does the normalising.
     */
    data class Intensity(
        val fraction: Float,
        val minAlpha: Float = DEFAULT_MIN_INTENSITY_ALPHA
    ) : DayFill {
        val alpha: Float
            get() = if (fraction <= 0f) 0f else fraction.coerceIn(minAlpha, 1f)
    }
}

/** Faintest opacity an [DayFill.Intensity] day can have (unless its value is zero). */
const val DEFAULT_MIN_INTENSITY_ALPHA = 0.15f

enum class BadgePosition { TOP_START, TOP_END, BOTTOM_CENTER }

/** Small extra indicator drawn on top of a day. A day can carry any number of these. */
sealed interface DayBadge {
    val position: BadgePosition

    data class Dot(
        val color: Color,
        override val position: BadgePosition = BadgePosition.BOTTOM_CENTER
    ) : DayBadge

    data class Symbol(
        val icon: ImageVector,
        val tint: Color,
        override val position: BadgePosition = BadgePosition.TOP_END
    ) : DayBadge
}

/**
 * Everything the calendar needs to draw one day. Screens build these; the calendar never knows
 * what they mean. Outline (ring) and fill are independent, so a day can have either, both, or
 * neither, plus any badges.
 */
@Immutable
data class DayDecoration(
    val outline: Boolean = false,
    val outlineColor: Color? = null,
    val fill: DayFill = DayFill.None,
    val textColor: Color? = null,
    val badges: List<DayBadge> = emptyList()
) {
    companion object {
        val None = DayDecoration()
    }
}

/** Colour a day from a 0..1 score, for the future Dashboard heat-map. */
fun scoreFill(score: Float, low: Color, high: Color): DayFill =
    DayFill.Custom(lerp(low, high, score.coerceIn(0f, 1f)))

/**
 * Highlight a day in proportion to [value] / [max], as opacity of the calendar's base colour.
 * [max] is the value that should look brightest, e.g. the heaviest lift in the range being
 * shown, so every day is judged against the same ceiling:
 *
 *     val best = bestLiftByDay.values.max()
 *     decorate = { day -> DayDecoration(fill = intensityFill(bestLiftByDay[day] ?: 0f, best)) }
 *
 * Zero, negative or missing data (and a non-positive [max]) gives no fill at all.
 */
fun intensityFill(
    value: Float,
    max: Float,
    minAlpha: Float = DEFAULT_MIN_INTENSITY_ALPHA
): DayFill =
    if (value <= 0f || max <= 0f) DayFill.None
    else DayFill.Intensity(value / max, minAlpha)

/**
 * The theme colours a calendar day needs, read once in composition so each day can be resolved in a draw with plain
 * functions.
 */
@Immutable
internal class CalendarColors(
    val onSurface: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val background: Color,
    val onSurfaceVariant: Color,
    val onPrimary: Color,
    /** Theme's calendar look: the base colour of a marked day, its opacity, the shape of the mark. */
    val highlightColor: Color = primary,
    val dayText: Color = onSurface,
    val todayColor: Color = onSurface.copy(alpha = 0.6f),
    val outlineColor: Color = primary,
    val highlightAlpha: Float = HIGHLIGHT_ALPHA,
    val type: CalendarHighlight = CalendarHighlight.FILL,
    /** The heat scale's levels (low -> high) when the theme uses a harmonised gradient; empty: one colour's opacity steps. */
    val heat: List<Color> = emptyList()
) {
    /**
     * The calendar's base colour: the theme's accent at full opacity, whatever opacity the theme gives it. The
     * calendar sets the opacity itself: [HIGHLIGHT_ALPHA] for a marked day, a day's strength for [DayFill.Intensity]
     * (later: progress, score or intensity per day).
     */
    val base: Color = highlightColor.copy(alpha = 1f)

    /** The colour a fill paints (transparent for none). Intensity keeps its opacity here. */
    fun fillColor(fill: DayFill): Color = when (fill) {
        DayFill.None -> Color.Transparent
        DayFill.Highlight -> base.copy(alpha = highlightAlpha)
        is DayFill.Custom -> fill.color
        is DayFill.Intensity -> base.copy(alpha = fill.alpha)
    }

    /** Readable text colour for a day with this fill. See-through fills are judged as they look on screen. */
    fun fillTextColor(fill: DayFill): Color = when (fill) {
        DayFill.None -> dayText
        is DayFill.Custom -> readableOn(fill.color.compositeOver(background))
        else -> readableOn(fillColor(fill).compositeOver(background))
    }

    companion object {
        /** How strongly a marked ([DayFill.Highlight]) day shows the base colour. */
        const val HIGHLIGHT_ALPHA = 0.6f
    }
}

/** Which calendar is being drawn, when it is not just its zoom level (the streak calendar sets STREAK). */
internal val LocalCalendarKind = compositionLocalOf<CalendarKind?> { null }

@Composable
internal fun rememberCalendarColors(kind: CalendarKind = LocalCalendarKind.current ?: CalendarKind.MONTH): CalendarColors {
    val c = MaterialTheme.colorScheme
    val look = LocalAzndStyle.current.calendarOf(kind)
    return remember(c.onSurface, c.primary, c.primaryContainer, c.onPrimaryContainer, c.background, c.onSurfaceVariant, c.onPrimary, look, kind) {
        CalendarColors(
            c.onSurface, c.primary, c.primaryContainer, c.onPrimaryContainer, c.background, c.onSurfaceVariant, c.onPrimary,
            highlightColor = look.highlight, dayText = look.day, todayColor = look.today, outlineColor = look.outline,
            highlightAlpha = look.opacity, type = look.type, heat = look.heat
        )
    }
}

/** The colour a fill paints (transparent for none). Intensity keeps its opacity here. */
@Composable
internal fun DayFill.resolveColor(): Color = rememberCalendarColors().fillColor(this)

/** Readable text colour for a day with this fill. Faded fills are judged as they look on screen. */
@Composable
internal fun DayFill.defaultTextColor(): Color = rememberCalendarColors().fillTextColor(this)

@Stable
class CalendarState(
    initialMonth: MonthKey,
    initialSelectedDay: String?,
    initialZoom: CalendarZoom = CalendarZoom.YEAR
) {
    var visibleMonth by mutableStateOf(initialMonth)
    var selectedDay by mutableStateOf(initialSelectedDay)
    var zoom by mutableStateOf(initialZoom)

    companion object {
        val Saver: Saver<CalendarState, Any> = listSaver<CalendarState, Any>(
            save = {
                listOf(
                    it.visibleMonth.year,
                    it.visibleMonth.month,
                    it.selectedDay ?: "",
                    it.zoom.name
                )
            },
            restore = {
                CalendarState(
                    MonthKey(it[0] as Int, it[1] as Int),
                    (it[2] as String).ifEmpty { null },
                    (it.getOrNull(3) as? String)
                        ?.let { name -> CalendarZoom.values().firstOrNull { z -> z.name == name } }
                        ?: CalendarZoom.YEAR
                )
            }
        )
    }
}

@Composable
fun rememberCalendarState(
    initialMonth: MonthKey = currentMonth(),
    initialSelectedDay: String? = todayDayKey(),
    initialZoom: CalendarZoom = CalendarZoom.YEAR
): CalendarState = rememberSaveable(saver = CalendarState.Saver) {
    CalendarState(initialMonth, initialSelectedDay, initialZoom)
}
