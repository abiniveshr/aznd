package com.ashrdev.aznd.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.data.streaks.parseMilestones
import com.ashrdev.aznd.domain.streaks.addDaysKey
import com.ashrdev.aznd.domain.streaks.computeStreakStats
import com.ashrdev.aznd.domain.streaks.parseKey
import com.ashrdev.aznd.ui.calendar.CalendarColors
import com.ashrdev.aznd.ui.calendar.DayBadge
import com.ashrdev.aznd.ui.calendar.DayDecoration
import com.ashrdev.aznd.ui.calendar.DayFill
import com.ashrdev.aznd.ui.calendar.currentMonth
import com.ashrdev.aznd.ui.calendar.rememberCalendarColors
import com.ashrdev.aznd.ui.calendar.todayDayKey
import com.ashrdev.aznd.ui.streaks.rememberStreakDecorator
import com.ashrdev.aznd.ui.theme.CalendarKind
import kotlin.math.max
import kotlin.math.min

private val M = DashMetrics
private val WEEKDAY_LETTERS = listOf("S", "M", "T", "W", "T", "F", "S")

/** Sunday = 0 .. Saturday = 6, as the app's calendars lay their weeks out. */
private fun weekday(key: String): Int = parseKey(key).dayOfWeek.ordinal.let { (it + 1) % 7 }

/**
 * The streak widget as a calendar: the month grid, a strip of the last seven days, or a year heatmap of the last 12
 * months. The days are marked as the streak's own calendar marks them (outlined run days, red dot on a break, star on a
 * milestone), and the cells stay square.
 */
@Composable
internal fun StreakCalendarTile(w: DashWidget, data: DashboardData, cell: DashCell, page: Float) {
    val k = pictureScale(page, min(cell.w / 200f, cell.h / 150f))
    val pad = (M.PAD * k).dp
    val streak = data.streakFor(w)
    val track = streak?.let { data.tracks[it.streak.id] }
    if (streak == null || track == null) {
        val c = DashboardText.streak(w, data)
        Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.Center) {
            Line(c.name, M.NAME, k, weight = FontWeight.SemiBold)
            Line("Add a streak to see its calendar", M.LABEL, k, color = muted())
        }
        return
    }
    val start = streak.streak.startDate
    val breaks = track.tracked.breaks
    val stats = remember(start, breaks, streak.streak.milestones, track.tracked.asOf) {
        computeStreakStats(start, breaks, parseMilestones(streak.streak.milestones), track.tracked.asOf)
    }
    val decorate = rememberStreakDecorator(start, breaks, emptySet(), stats.reachedMilestones, stats.upcomingMilestones)
    val colors = rememberCalendarColors(CalendarKind.STREAK)
    val measurer = rememberTextMeasurer()
    val family = LocalDashText.current.family
    val view = w.streakView
    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size((16f * k).dp))
            Spacer(Modifier.width((6f * k).dp))
            Line(streak.streak.name, M.LABEL, k, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width((8f * k).dp))
            val days = "${streak.currentStreak} ${if (streak.currentStreak == 1) "day" else "days"}"
            Line(if (view == DashStreakView.MONTH) "${currentMonth().name()} \u00b7 $days" else days, M.LABEL, k, color = muted())
        }
        Spacer(Modifier.height((6f * k).dp))
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                DashStreakView.MONTH -> drawMonth(decorate, colors, measurer, family, k)
                DashStreakView.WEEK -> drawWeek(decorate, colors, measurer, family, k)
                else -> drawYear(decorate, colors, measurer, family, k)
            }
        }
    }
}

private class Cell(val left: Float, val top: Float, val side: Float)

private fun textStyle(px: Float, color: Color, family: androidx.compose.ui.text.font.FontFamily?, bold: Boolean = false, density: Float) =
    TextStyle(fontSize = (px / density).sp, color = color, fontFamily = family, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)

private fun DrawScope.centred(measurer: TextMeasurer, text: String, style: TextStyle, cx: Float, cy: Float) {
    val r = measurer.measure(text, style, softWrap = false, maxLines = 1)
    drawText(r, topLeft = Offset(cx - r.size.width / 2f, cy - r.size.height / 2f))
}

/** One day as the app's calendar draws it: a faint cell, a ring on a run day, a fill on a saved one, a dot on a break, the number on top. */
private fun DrawScope.drawDay(
    d: DayDecoration, colors: CalendarColors, c: Cell, number: Int?, today: Boolean,
    measurer: TextMeasurer, family: androidx.compose.ui.text.font.FontFamily?
) {
    val gap = c.side * 0.07f
    val inner = c.side - gap * 2f
    val corner = CornerRadius(inner * 0.28f)
    val tl = Offset(c.left + gap, c.top + gap)
    drawRoundRect(colors.onSurface.copy(alpha = 0.08f), tl, Size(inner, inner), corner)
    if (d.fill != DayFill.None) drawRoundRect(colors.fillColor(d.fill), tl, Size(inner, inner), corner)
    val ring = max(1.2f * density, inner * 0.08f)
    if (d.outline) {
        drawRoundRect(d.outlineColor ?: colors.outlineColor, Offset(tl.x + ring / 2f, tl.y + ring / 2f), Size(inner - ring, inner - ring), corner, style = Stroke(ring))
    } else if (today) {
        drawRoundRect(colors.todayColor, Offset(tl.x + ring / 4f, tl.y + ring / 4f), Size(inner - ring / 2f, inner - ring / 2f), corner, style = Stroke(ring / 2f))
    }
    if (number != null && c.side >= 14f * density) {
        val tc = if (d.fill == DayFill.None) colors.dayText else colors.fillTextColor(d.fill)
        centred(measurer, number.toString(), textStyle(c.side * 0.4f, tc, family, density = density), c.left + c.side / 2f, c.top + c.side * 0.46f)
    }
    for (b in d.badges) {
        when (b) {
            is DayBadge.Dot -> drawCircle(b.color, (c.side * 0.07f).coerceIn(1.6f * density, 3f * density), Offset(c.left + c.side / 2f, c.top + c.side * 0.82f))
            // A milestone's star: small cells are already marked by their outline colour.
            is DayBadge.Symbol -> if (c.side >= 22f * density) {
                centred(measurer, if (b.tint.alpha > 0.6f) "\u2605" else "\u2606", textStyle(c.side * 0.26f, b.tint, family, density = density), c.left + c.side * 0.8f, c.top + c.side * 0.22f)
            }
        }
    }
}

private fun DrawScope.drawMonth(
    decorate: (String) -> DayDecoration, colors: CalendarColors, measurer: TextMeasurer,
    family: androidx.compose.ui.text.font.FontFamily?, k: Float
) {
    val month = currentMonth()
    val leading = month.firstWeekday() - 1
    val days = month.daysInMonth()
    val rows = (leading + days + 6) / 7
    val label = 12f * k * density
    val side = min(size.width / 7f, (size.height - label) / rows)
    if (side <= 4f) return
    val x0 = (size.width - side * 7f) / 2f
    val today = todayDayKey()
    for (i in 0 until 7) {
        centred(measurer, WEEKDAY_LETTERS[i], textStyle(label * 0.85f, colors.onSurfaceVariant, family, density = density), x0 + side * (i + 0.5f), label / 2f)
    }
    for (day in 1..days) {
        val slot = leading + day - 1
        val key = month.dayKey(day)
        drawDay(decorate(key), colors, Cell(x0 + (slot % 7) * side, label + (slot / 7) * side, side), day, key == today, measurer, family)
    }
}

private fun DrawScope.drawWeek(
    decorate: (String) -> DayDecoration, colors: CalendarColors, measurer: TextMeasurer,
    family: androidx.compose.ui.text.font.FontFamily?, k: Float
) {
    val today = todayDayKey()
    val label = 12f * k * density
    val side = min(size.width / 7f, size.height - label)
    if (side <= 4f) return
    val x0 = (size.width - side * 7f) / 2f
    val y0 = (size.height - side - label) / 2f
    for (i in 0 until 7) {
        val key = addDaysKey(today, i - 6)
        centred(measurer, WEEKDAY_LETTERS[weekday(key)], textStyle(label * 0.85f, colors.onSurfaceVariant, family, density = density), x0 + side * (i + 0.5f), y0 + label / 2f)
        drawDay(decorate(key), colors, Cell(x0 + i * side, y0 + label, side), key.substring(8, 10).toInt(), key == today, measurer, family)
    }
}

/** A heat colour for a day of the year view: the same marks as the month, as filled squares. */
private fun heat(d: DayDecoration, colors: CalendarColors): Color = when {
    d.badges.any { it is DayBadge.Dot } -> (d.badges.first { it is DayBadge.Dot } as DayBadge.Dot).color
    d.outline && d.outlineColor != null -> d.outlineColor
    d.outline -> colors.outlineColor.copy(alpha = 0.85f)
    d.fill != DayFill.None -> colors.fillColor(d.fill)
    else -> colors.onSurface.copy(alpha = 0.08f)
}

private fun DrawScope.drawYear(
    decorate: (String) -> DayDecoration, colors: CalendarColors, measurer: TextMeasurer,
    family: androidx.compose.ui.text.font.FontFamily?, k: Float
) {
    val today = todayDayKey()
    val first = addDaysKey(today, -364)
    // Weeks run in columns, Sunday on top; the first column starts on the week of [first].
    val gridStart = addDaysKey(first, -weekday(first))
    val cols = (364 + weekday(first)) / 7 + 1
    val showMonths = size.height > 60f * density && size.width / cols >= 5f * density
    val label = if (showMonths) 11f * k * density else 0f
    val side = min(size.width / cols, (size.height - label) / 7f)
    if (side <= 2f) return
    val x0 = (size.width - side * cols) / 2f
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    var lastLabelled = -1
    for (col in 0 until cols) {
        for (row in 0 until 7) {
            val key = addDaysKey(gridStart, col * 7 + row)
            if (key < first || key > today) continue
            val gap = side * 0.1f
            val inner = side - gap * 2f
            drawRoundRect(
                heat(decorate(key), colors), Offset(x0 + col * side + gap, label + row * side + gap), Size(inner, inner),
                CornerRadius(inner * 0.25f)
            )
        }
        if (showMonths) {
            val dayOne = (0 until 7).map { addDaysKey(gridStart, col * 7 + it) }.firstOrNull { it.endsWith("-01") && it >= first }
            val monthIndex = dayOne?.substring(5, 7)?.toInt()?.minus(1)
            // Leave room between labels: one every four columns at most.
            if (monthIndex != null && col - lastLabelled >= 3) {
                lastLabelled = col
                val r = measurer.measure(months[monthIndex], textStyle(label * 0.85f, colors.onSurfaceVariant, family, density = density), softWrap = false, maxLines = 1)
                drawText(r, topLeft = Offset(x0 + col * side, 0f))
            }
        }
    }
}
