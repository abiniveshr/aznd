package com.ashrdev.aznd.ui.dashboard

import kotlin.math.max
import kotlin.math.min

interface DashMeasure {
    fun width(text: String, sp: Float, bold: Boolean): Float
    fun line(sp: Float): Float
}

object DashMetrics {
    const val PAD = 16f
    const val GAP = 16f
    const val ICON = 22f
    const val SHORTCUT_ICON = 26f
    const val LABEL = 12f
    const val NAME = 15f
    const val BIG = 30f
    const val VALUE = 18f
    const val SMALL = 11f
    const val ROW = 15f
    const val NAME_MAX = 170f
    const val WORKOUT_NAME_MAX = 210f
    const val FIGURE_GAP = 16f
    const val SIDE_GAP = 16f

    const val STREAK_ROW = 2
    const val STREAK_STACK = 1
    const val WORKOUT_ROW = 4
    const val WORKOUT_SPLIT = 3
    const val WORKOUT_LIST = 1
    const val SHORTCUT_ROW = 2
    const val SHORTCUT_STACK = 1
    const val LIFT_ROW = 2
    const val LIFT_STACK = 1
    const val LOOK_WIDE = 2
    const val LOOK_STACK = 1
    const val DOT = 9f
    const val DOT_GAP = 4f
}

class StreakContent(val name: String, val days: String, val unit: String)

class WorkoutFigure(val label: String, val value: String)

class WorkoutContent(val heading: String, val name: String, val whenText: String, val figures: List<WorkoutFigure>)

class ShortcutContent(val label: String)

class LookFigure(val label: String, val value: String, val delta: String? = null, val trend: Int = 0)

class LookRow(val label: String, val value: String)

/**
 * What a Lookback tile shows: a [heading] (and a small [note]), up to three [figures] (with an up or down [LookFigure.delta]),
 * a [strip] of days (true = something logged; [stripColumns] to a row), and a short list of [rows]. [empty]: said when
 * there is nothing to show.
 */
class LookbackContent(
    val heading: String,
    val note: String? = null,
    val figures: List<LookFigure> = emptyList(),
    val strip: List<Boolean>? = null,
    val stripColumns: Int = 7,
    val rows: List<LookRow> = emptyList(),
    val empty: String? = null
)

class LiftContent(val heading: String, val name: String, val e1rm: String, val topSet: String)

object DashboardShapes {
    private val M = DashMetrics

    fun streak(c: StreakContent, m: DashMeasure, f: Float): DashShape {
        val hw = M.ICON + 6f + min(m.width(c.name, M.NAME, true), M.NAME_MAX)
        val hh = max(M.ICON, m.line(M.NAME))
        val cw = m.width(c.days, M.BIG, true) + 6f + m.width(c.unit, M.LABEL, false)
        val ch = m.line(M.BIG)
        return DashShape.Stat(
            DashboardLayout.stat()
                .layout(M.STREAK_ROW, (2 * M.PAD + hw + M.SIDE_GAP + cw) * f, (2 * M.PAD + max(hh, ch)) * f)
                .layout(M.STREAK_STACK, (2 * M.PAD + max(hw, cw)) * f, (2 * M.PAD + hh + 4f + ch) * f)
                .build(1)
        )
    }

    fun workout(c: WorkoutContent, m: DashMeasure, f: Float): DashShape {
        val hw = maxOf(
            m.width(c.heading, M.LABEL, false),
            min(m.width(c.name, M.NAME, true), M.WORKOUT_NAME_MAX),
            m.width(c.whenText, M.LABEL, false)
        )
        val hh = m.line(M.LABEL) * 2 + m.line(M.NAME) + 4f
        val b = DashboardLayout.stat()
        if (c.figures.isEmpty()) {
            return DashShape.Stat(b.layout(M.WORKOUT_LIST, (2 * M.PAD + hw) * f, (2 * M.PAD + hh) * f).build(M.WORKOUT_LIST))
        }
        val n = c.figures.size
        val cellW = c.figures.map { max(m.width(it.value, M.VALUE, true), m.width(it.label, M.SMALL, false)) }
        val cellH = m.line(M.VALUE) + m.line(M.SMALL)
        val rowW = cellW.sum() + (n - 1) * M.FIGURE_GAP
        val listW = (c.figures.maxOfOrNull { m.width(it.label, M.LABEL, false) } ?: 0f) + 12f +
            (c.figures.maxOfOrNull { m.width(it.value, M.ROW, true) } ?: 0f)
        val listH = n * m.line(M.ROW) + (n - 1) * 2f
        return DashShape.Stat(
            b.layout(M.WORKOUT_ROW, (2 * M.PAD + hw + M.SIDE_GAP + rowW) * f, (2 * M.PAD + max(hh, cellH)) * f)
                .layout(M.WORKOUT_SPLIT, (2 * M.PAD + max(hw, rowW)) * f, (2 * M.PAD + hh + 10f + cellH) * f)
                .layout(M.WORKOUT_LIST, (2 * M.PAD + max(hw, listW)) * f, (2 * M.PAD + hh + 8f + listH) * f)
                .build(M.WORKOUT_ROW)
        )
    }

    fun shortcut(c: ShortcutContent, m: DashMeasure, f: Float): DashShape {
        val lw = min(m.width(c.label, M.NAME, true), M.NAME_MAX)
        val lh = m.line(M.NAME)
        return DashShape.Stat(
            DashboardLayout.stat()
                .layout(M.SHORTCUT_ROW, (2 * M.PAD + M.SHORTCUT_ICON + 10f + lw) * f, (2 * M.PAD + max(M.SHORTCUT_ICON, lh)) * f)
                .layout(M.SHORTCUT_STACK, (2 * M.PAD + max(M.SHORTCUT_ICON, lw)) * f, (2 * M.PAD + M.SHORTCUT_ICON + 6f + lh) * f)
                .build(1)
        )
    }

    fun lift(c: LiftContent, m: DashMeasure, f: Float): DashShape {
        val head = min(m.width(c.heading, M.LABEL, false), M.NAME_MAX)
        val name = min(m.width(c.name, M.NAME, true), M.NAME_MAX)
        val top = min(m.width(c.topSet, M.LABEL, false), M.NAME_MAX)
        val e1 = m.width(c.e1rm, M.VALUE, true)
        val leftH = m.line(M.LABEL) * 2 + m.line(M.NAME)
        return DashShape.Stat(
            DashboardLayout.stat()
                .layout(M.LIFT_ROW, (2 * M.PAD + maxOf(head, name, top) + M.SIDE_GAP + e1) * f, (2 * M.PAD + max(leftH, m.line(M.VALUE))) * f)
                .layout(M.LIFT_STACK, (2 * M.PAD + maxOf(head, name, top, e1)) * f, (2 * M.PAD + leftH + m.line(M.VALUE)) * f)
                .build(1)
        )
    }

    /**
     * A Lookback tile: a statistic. Wide, its heading and figures sit beside its list; stacked, they sit over it.
     */
    fun lookback(c: LookbackContent, m: DashMeasure, f: Float): DashShape {
        val head = min(m.width(c.heading, M.LABEL, false), M.NAME_MAX * 1.5f)
        val note = c.note?.let { min(m.width(it, M.SMALL, false), M.NAME_MAX * 1.5f) } ?: 0f
        val empty = c.empty?.let { min(m.width(it, M.LABEL, false), M.NAME_MAX * 1.5f) } ?: 0f
        val figW = c.figures.map { max(max(m.width(it.value, M.VALUE, true), m.width(it.label, M.SMALL, false)), it.delta?.let { d -> m.width(d, M.SMALL, true) } ?: 0f) }
        val figures = if (c.figures.isEmpty()) 0f else figW.sum() + (c.figures.size - 1) * M.FIGURE_GAP
        val figH = if (c.figures.isEmpty()) 0f else m.line(M.VALUE) + m.line(M.SMALL) + (if (c.figures.any { it.delta != null }) m.line(M.SMALL) else 0f)
        val strip = c.strip
        val stripW = if (strip == null) 0f else c.stripColumns * (M.DOT + M.DOT_GAP) - M.DOT_GAP
        val stripH = if (strip == null) 0f else ((strip.size + c.stripColumns - 1) / c.stripColumns) * (M.DOT + M.DOT_GAP) - M.DOT_GAP
        val rowsW = c.rows.maxOfOrNull { min(m.width(it.label, M.LABEL, false), M.WORKOUT_NAME_MAX * 0.8f) + 12f + m.width(it.value, M.ROW, true) } ?: 0f
        val rowsH = c.rows.size * m.line(M.ROW) + max(0, c.rows.size - 1) * 2f
        val headH = m.line(M.LABEL) + (if (c.note != null) m.line(M.SMALL) else 0f)
        var left = headH
        if (c.figures.isNotEmpty()) left += 8f + figH
        if (strip != null) left += 8f + stripH
        if (c.empty != null) left += 6f + m.line(M.LABEL)
        val leftW = maxOf(head, note, figures, stripW, empty)
        val b = DashboardLayout.stat()
        if (c.rows.isNotEmpty() && (c.figures.isNotEmpty() || strip != null)) {
            b.layout(M.LOOK_WIDE, (2 * M.PAD + leftW + M.SIDE_GAP + rowsW) * f, (2 * M.PAD + max(left, rowsH)) * f)
        }
        val stacked = left + (if (c.rows.isNotEmpty()) 8f + rowsH else 0f)
        b.layout(M.LOOK_STACK, (2 * M.PAD + max(leftW, rowsW)) * f, (2 * M.PAD + stacked) * f)
        return DashShape.Stat(b.build(M.LOOK_STACK))
    }

    /**
     * A streak calendar is a picture: it may grow, and its cells stay square. The month is about as wide as tall, the
     * week a strip, the year (53 weeks of 7 days) a wide band.
     */
    fun streakCalendar(v: DashStreakView, f: Float): DashShape = when (v) {
        DashStreakView.MONTH -> DashShape.Picture(
            DashboardLayout.picture(true, 1.0f, 0.75f, 1.4f, 130f * f, 130f * f, 420f * f, 420f * f), minCols = 4, maxCols = 6
        )
        DashStreakView.WEEK -> DashShape.Picture(
            DashboardLayout.picture(true, 3.2f, 2.2f, 4.5f, 170f * f, 60f * f, 640f * f, 200f * f), minCols = 4, maxCols = 8
        )
        // The year is 53 weeks of 7 days: a full-width band, its squares as big as the width allows.
        else -> DashShape.Picture(
            DashboardLayout.picture(true, 5.4f, 4f, 7.5f, 260f * f, 60f * f, 4000f, 280f * f), minCols = 12, maxCols = 12, solo = true
        )
    }

    fun calories(f: Float): DashShape =
        DashShape.Picture(DashboardLayout.picture(true, 1.2f, 0.9f, 2.2f, 140f * f, 130f * f, 520f * f, 360f * f), minCols = 4, maxCols = 6)

    fun graph(f: Float): DashShape =
        DashShape.Picture(DashboardLayout.picture(true, 2f, 1.25f, 3.8f, 170f * f, 120f * f, 2000f, 480f * f), minCols = 6, maxCols = 12)

    fun model(f: Float): DashShape =
        DashShape.Picture(DashboardLayout.picture(true, 0.85f, 0.55f, 1.7f, 110f * f, 150f * f, 460f * f, 580f * f), minCols = 4, maxCols = 6)
}
