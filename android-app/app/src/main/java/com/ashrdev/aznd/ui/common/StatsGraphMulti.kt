package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphRange
import com.ashrdev.aznd.domain.GraphSeries
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.GraphKind
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.graphOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val HIDDEN_SEP = "\u0001"

/** The colours a series without its own colour picks from, by index (theme colours first). */
@Composable
internal fun graphSeriesColors(series: List<GraphSeries>, kind: GraphKind = GraphKind.LAYERED): List<Color> {
    val palette = LocalAzndStyle.current.graphOf(kind).series
    return series.mapIndexed { i, s -> s.color ?: palette[i % palette.size] }
}

/**
 * Body of a [StatsGraph] whose selected mode is LAYERED or STACKED: readout, chart, legend chips.
 * The x positions are the distinct times of all series, windowed by [range] once, so every
 * series is cut the same way. Chip visibility is remembered per mode id.
 */
@Composable
internal fun ColumnScope.MultiSeriesBody(
    mode: GraphMode,
    range: GraphRange,
    nowMs: Long,
    fillHeight: Boolean,
    windowOverride: LongRange? = null,
    showCoverageNote: Boolean = true
) {
    val series = mode.series
    val stacked = mode.style == GraphStyle.STACKED
    val colors = graphSeriesColors(series, if (mode.style == GraphStyle.STACKED) GraphKind.STACKED else GraphKind.LAYERED)
    var hiddenRaw by rememberSaveable(mode.id) { mutableStateOf("") }
    val hidden = remember(hiddenRaw) { if (hiddenRaw.isEmpty()) emptySet() else hiddenRaw.split(HIDDEN_SEP).toSet() }
    val visible = remember(series, hidden) {
        val v = series.indices.filter { series[it].id !in hidden }
        if (v.isEmpty()) series.indices.toList() else v
    }

    val allTimes = remember(series) { series.flatMap { s -> s.points.map { it.timeMs } }.distinct().sorted() }
    val xs = remember(allTimes, range, windowOverride) {
        if (windowOverride != null) allTimes.filter { it in windowOverride } else GraphWindow.select(allTimes, range, nowMs) { it }
    }
    val coversAll = remember(allTimes, range) { GraphWindow.coversAll(allTimes, range, nowMs) { it } }
    val byTime = remember(series) { series.map { s -> s.points.associateBy { it.timeMs } } }
    val vals = remember(byTime, xs) { byTime.map { m -> xs.map { t -> m[t]?.value } } }

    if (xs.isEmpty() || series.isEmpty()) {
        // Same frame as a graph with data, so the page keeps its chart; the chips stay usable.
        EmptyGraph(
            message = if (allTimes.isEmpty()) "No data yet" else "Nothing logged in this range",
            modifier = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.weight(1f) else Modifier.height(200.dp))
        )
        if (series.isNotEmpty()) SeriesLegend(series, visible, colors, hidden) { hiddenRaw = it.joinToString(HIDDEN_SEP) }
        return
    }

    var selected by remember(xs, mode.id) { mutableIntStateOf(xs.lastIndex) }
    val sel = selected.coerceIn(0, xs.lastIndex)
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val unitSuffix = if (mode.unit.isBlank()) "" else " ${mode.unit}"

    Column {
        val total = if (stacked) visible.sumOf { (vals[it][sel] ?: 0.0).coerceAtLeast(0.0) } else null
        Text(
            dateFmt.format(Date(xs[sel])) + (if (total != null) "  •  Total ${GraphWindow.formatValue(total)}$unitSuffix" else ""),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            mode.points.firstOrNull { it.timeMs == xs[sel] }?.detail ?: " ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        visible.forEach { i ->
            val p = byTime[i][xs[sel]]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Box(Modifier.size(8.dp).background(colors[i], CircleShape))
                Text(
                    series[i].label + ": " + when {
                        p == null -> "no data"
                        p.valueText != null -> p.valueText
                        else -> GraphWindow.formatValue(p.value) + unitSuffix
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    MultiGraphCanvas(
        xs = xs,
        vals = vals,
        colors = colors,
        visible = visible,
        stacked = stacked,
        referenceLine = mode.referenceLine,
        referenceLabel = mode.referenceLabel,
        selected = sel,
        onSelect = { selected = it },
        modifier = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.weight(1f) else Modifier.height(200.dp))
    )

    SeriesLegend(series, visible, colors, hidden) { hiddenRaw = it.joinToString(HIDDEN_SEP) }
    if (showCoverageNote && range.months != null && coversAll) {
        Text(
            "Showing all available data.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Legend chips: tap toggles a series; at least one stays on. [onHidden] gets the new hidden ids. */
@Composable
private fun SeriesLegend(
    series: List<GraphSeries>,
    visible: List<Int>,
    colors: List<Color>,
    hidden: Set<String>,
    onHidden: (Set<String>) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        itemsIndexed(series, key = { _, s -> s.id }) { i, s ->
            val on = i in visible
            FilterChip(
                selected = on,
                onClick = {
                    onHidden(
                        when {
                            !on -> hidden - s.id
                            visible.size <= 1 -> hidden
                            else -> hidden + s.id
                        }
                    )
                },
                label = { Text(s.label) },
                leadingIcon = {
                    Box(Modifier.size(10.dp).background(if (on) colors[i] else colors[i].copy(alpha = 0.35f), CircleShape))
                }
            )
        }
    }
}

@Composable
private fun MultiGraphCanvas(
    xs: List<Long>,
    vals: List<List<Double?>>,
    colors: List<Color>,
    visible: List<Int>,
    stacked: Boolean,
    referenceLine: Double?,
    referenceLabel: String?,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // Callers pass at least one x and one visible series; an empty list must not reach xs.last() / maxOf.
    if (xs.isEmpty() || visible.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val look = LocalAzndStyle.current.graphOf(if (stacked) GraphKind.STACKED else GraphKind.LAYERED)
    val grid = look.grid
    val refColor = look.axis
    val labelStyle = TextStyle(fontSize = 10.sp, color = look.axis)
    val density = LocalDensity.current
    val n = xs.size

    fun v(i: Int, x: Int): Double = (vals[i][x] ?: 0.0).coerceAtLeast(0.0)

    // vertical scale: from the visible series only (STACKED: from the visible stack totals)
    var maxV = 0.0
    for (x in 0 until n) {
        val top = if (stacked) visible.sumOf { v(it, x) } else visible.maxOf { v(it, x) }
        if (top > maxV) maxV = top
    }
    if (referenceLine != null && referenceLine > maxV) maxV = referenceLine
    val yMin = 0.0
    val yMax = if (maxV <= 0.0) 1.0 else maxV * 1.08
    val ticks = listOf(yMin, (yMin + yMax) / 2, yMax)
    val tickLayouts = remember(ticks, labelStyle) { ticks.map { measurer.measure(GraphWindow.formatValue(it), labelStyle) } }
    val refText = referenceLine?.let { referenceLabel ?: GraphWindow.formatValue(it) }
    val refLayout = remember(refText, labelStyle) { refText?.let { measurer.measure(it, labelStyle.copy(color = refColor)) } }

    val spanDays = (xs.last() - xs.first()) / 86_400_000.0
    val axisFmt = remember(spanDays > 300) { SimpleDateFormat(if (spanDays > 300) "MMM yy" else "d MMM", Locale.getDefault()) }
    val firstLabel = remember(xs, labelStyle) { measurer.measure(axisFmt.format(Date(xs.first())), labelStyle) }
    val lastLabel = remember(xs, labelStyle) { measurer.measure(axisFmt.format(Date(xs.last())), labelStyle) }

    val leftPad = (tickLayouts.maxOf { it.size.width }) + with(density) { 8.dp.toPx() }
    val rightPad = with(density) { 10.dp.toPx() }
    val topPad = with(density) { 8.dp.toPx() }
    val bottomPad = with(density) { 22.dp.toPx() }
    val maxBarHalf = with(density) { 9.dp.toPx() }

    fun barHalf(width: Float): Float {
        val chartW = width - leftPad - rightPad
        return minOf(maxBarHalf, chartW / n * 0.35f).coerceAtLeast(1f)
    }

    fun xAt(i: Int, width: Float): Float {
        val chartW = width - leftPad - rightPad
        if (n == 1) return leftPad + chartW / 2
        val edge = barHalf(width) + 2f
        val t0 = xs.first()
        val t1 = xs.last()
        val frac = if (t1 == t0) i / (n - 1).toFloat() else (xs[i] - t0).toFloat() / (t1 - t0).toFloat()
        return leftPad + edge + frac * (chartW - 2 * edge)
    }

    fun nearest(x: Float, width: Float): Int =
        (0 until n).minByOrNull { kotlin.math.abs(xAt(it, width) - x) } ?: 0

    Canvas(
        modifier = modifier
            .pointerInput(xs) { detectTapGestures { o -> onSelect(nearest(o.x, size.width.toFloat())) } }
            .pointerInput(xs) {
                detectHorizontalDragGestures { change, _ -> onSelect(nearest(change.position.x, size.width.toFloat())) }
            }
    ) {
        val w = size.width
        val bottom = size.height - bottomPad
        val chartH = bottom - topPad
        fun yAt(value: Double): Float = bottom - ((value - yMin) / (yMax - yMin)).toFloat() * chartH

        ticks.forEachIndexed { k, tv ->
            val y = yAt(tv)
            drawLine(grid, Offset(leftPad, y), Offset(w - rightPad, y), strokeWidth = 1.dp.toPx())
            val layout = tickLayouts[k]
            drawText(layout, topLeft = Offset(leftPad - 6.dp.toPx() - layout.size.width, y - layout.size.height / 2f))
        }

        val half = barHalf(w)
        for (x in 0 until n) {
            val cx = xAt(x, w)
            val isSel = x == selected
            if (stacked) {
                var acc = 0.0
                for (i in visible) {
                    val value = v(i, x)
                    if (value <= 0.0) continue
                    val yBottom = yAt(acc)
                    acc += value
                    val yTop = yAt(acc)
                    drawRect(
                        color = colors[i].copy(alpha = if (isSel) 1f else look.barOpacity),
                        topLeft = Offset(cx - half, yTop),
                        size = Size(half * 2, (yBottom - yTop).coerceAtLeast(1f))
                    )
                }
            } else {
                // tallest first = furthest back; later (smaller) bars sit in front, a bit narrower
                val order = visible.filter { v(it, x) > 0.0 }.sortedByDescending { v(it, x) }
                order.forEachIndexed { k, i ->
                    val h = half * (1f - 0.15f * k).coerceAtLeast(0.5f)
                    val top = yAt(v(i, x))
                    drawRoundRect(
                        color = colors[i].copy(alpha = if (isSel) 1f else (look.barOpacity + 0.05f).coerceAtMost(1f)),
                        topLeft = Offset(cx - h, top),
                        size = Size(h * 2, (bottom - top).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }
        }

        if (referenceLine != null) {
            val y = yAt(referenceLine)
            drawLine(
                refColor, Offset(leftPad, y), Offset(w - rightPad, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))
            )
            if (refLayout != null) {
                drawText(refLayout, topLeft = Offset(w - rightPad - refLayout.size.width, y - refLayout.size.height - 1.dp.toPx()))
            }
        }

        val labelY = bottom + 4.dp.toPx()
        drawText(firstLabel, topLeft = Offset(leftPad, labelY))
        if (n > 1) drawText(lastLabel, topLeft = Offset(w - rightPad - lastLabel.size.width, labelY))
    }
}
