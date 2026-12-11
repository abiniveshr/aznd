package com.ashrdev.aznd.ui.common

import com.ashrdev.aznd.ui.decor.decorated
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.ashrdev.aznd.domain.PointTint
import com.ashrdev.aznd.ui.components.OutlinedButton
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.domain.GraphMode
import com.ashrdev.aznd.domain.GraphPoint
import com.ashrdev.aznd.domain.GraphRange
import com.ashrdev.aznd.domain.GraphStyle
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.ui.components.Card
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.GraphHighlight
import com.ashrdev.aznd.ui.theme.GraphKind
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.graphOf

/**
 * The ONE time-window setting every graph in the app shares (Recent 5 ... Max). Create a single
 * instance in MainActivity and provide it with [LocalGraphRangeStore]; pages never touch it
 * directly, they just place a [StatsGraph] and, if they need it, read [rememberGraphRangeState].
 */
class GraphRangeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("graph_settings", Context.MODE_PRIVATE)

    var range: GraphRange by mutableStateOf(GraphRange.fromName(prefs.getString(KEY, null)))
        private set

    fun select(range: GraphRange) {
        this.range = range
        prefs.edit().putString(KEY, range.name).apply()
    }

    private companion object {
        const val KEY = "range"
    }
}

val LocalGraphRangeStore = compositionLocalOf<GraphRangeStore?> { null }

class GraphRangeState(val range: GraphRange, val select: (GraphRange) -> Unit)

/** The shared range (falls back to a screen-local one if no store was provided). */
@Composable
fun rememberGraphRangeState(): GraphRangeState {
    val store = LocalGraphRangeStore.current
    var fallback by remember { mutableStateOf(GraphRange.MONTHS_3) }
    return if (store != null) GraphRangeState(store.range) { store.select(it) }
    else GraphRangeState(fallback) { fallback = it }
}

/**
 * Reusable progress graph. The PAGE supplies [modes] (what can be graphed: volume, sets, ...) and
 * picks nothing else; the selected mode is local to the page, the time range is global.
 * Tap or drag on the chart to read a point.
 */
@Composable
fun StatsGraph(
    modes: List<GraphMode>,
    modifier: Modifier = Modifier,
    title: String? = "Progress",
    footnote: String? = null,
    nowMs: Long = System.currentTimeMillis(),
    // false: no card around it (the content sits directly on the screen).
    bordered: Boolean = true,
    // true: the chart takes all the height it is given instead of a fixed 200dp, so the page needs
    // no vertical scrolling. Give the graph a bounded height (e.g. Modifier.fillMaxSize()).
    fillHeight: Boolean = false,
    comparable: Boolean = false,
    // Set: the graph shows exactly the days from..to (inclusive epoch ms) instead of the shared
    // range (a page's own custom range). Null (default) = the shared range.
    windowOverride: LongRange? = null,
    // false: the graph's own range button (and its "all data" note) are hidden, e.g. when the page
    // offers the range elsewhere.
    showRangeControl: Boolean = true,
    // Drawn at the end of the title row (e.g. an info or settings button). Null = the plain title.
    headerAction: (@Composable () -> Unit)? = null
) {
    // No modes at all still draws an (empty) graph, so a page without data keeps its chart.
    val allModes = if (modes.isEmpty()) listOf(GraphMode(EMPTY_MODE_ID, title.orEmpty(), "", GraphStyle.LINE, emptyList())) else modes
    var modeId by rememberSaveable { mutableStateOf(allModes.first().id) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    // multi-series modes (LAYERED / STACKED) have no single value per day, so they can't be compared
    val compareModes = remember(allModes) { allModes.filterNot { it.isMultiSeries } }
    val canCompare = comparable && compareModes.size >= 2
    val mode = allModes.firstOrNull { it.id == modeId } ?: allModes.first()
    val rangeState = rememberGraphRangeState()
    val range = rangeState.range

    val shown = remember(mode.points, range, windowOverride) {
        if (windowOverride != null) mode.points.filter { it.timeMs in windowOverride }.sortedBy { it.timeMs }
        else GraphWindow.selectPoints(mode.points, range, nowMs)
    }
    val coversAll = remember(mode.points, range) {
        GraphWindow.coversAll(mode.points, range, nowMs) { it.timeMs }
    }

    val body: @Composable () -> Unit = {
        Column(
            (if (bordered) Modifier else modifier).then(if (fillHeight) Modifier.fillMaxSize() else Modifier).padding(Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (headerAction != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title.orEmpty(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    headerAction()
                }
            } else if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)

            if (allModes.size > 1 && !(canCompare && comparing)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    items(allModes, key = { it.id }) { m ->
                        FilterChip(selected = m.id == mode.id, onClick = { modeId = m.id }, label = { Text(m.label) })
                    }
                    if (canCompare) {
                        item(key = COMPARE_KEY) {
                            FilterChip(selected = false, onClick = { comparing = true }, label = { Text("Compare") })
                        }
                    }
                }
            }
            if (canCompare && comparing) {
                FilterChip(selected = true, onClick = { comparing = false }, label = { Text("Compare") })
                val first = if (mode.isMultiSeries) compareModes.first().id else mode.id
                CompareBody(compareModes, nowMs, fillHeight, initial = listOf(first) + compareModes.map { it.id }.filter { it != first }.take(1))
            } else {
                if (showRangeControl) GraphRangeButton(rangeState)

                if (mode.isMultiSeries) {
                    MultiSeriesBody(mode, range, nowMs, fillHeight, windowOverride, showCoverageNote = showRangeControl && windowOverride == null)
                } else if (shown.isEmpty()) {
                    EmptyGraph(
                        message = if (mode.points.isEmpty()) "No data yet" else "Nothing logged in this range",
                        modifier = Modifier.fillMaxWidth().then(
                            if (fillHeight) Modifier.weight(1f) else Modifier.height(200.dp)
                        )
                    )
                } else {
                    var selected by remember(shown, mode.id) { mutableIntStateOf(shown.lastIndex) }
                    val point = shown[selected.coerceIn(0, shown.lastIndex)]
                    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
                    Column {
                        Text(
                            "${dateFmt.format(Date(point.timeMs))}  •  " +
                                (point.valueText ?: "${GraphWindow.formatValue(point.value)} ${mode.unit}"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            point.detail ?: " ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GraphCanvas(
                        points = shown,
                        mode = mode,
                        selected = selected.coerceIn(0, shown.lastIndex),
                        onSelect = { selected = it },
                        modifier = Modifier.fillMaxWidth().then(
                            if (fillHeight) Modifier.weight(1f) else Modifier.height(200.dp)
                        )
                    )
                    if (showRangeControl && windowOverride == null && range.months != null && coversAll) {
                        Text(
                            "Showing all available data.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (footnote != null) {
                Text(footnote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (bordered) Card(modifier = modifier.fillMaxWidth().decorated(com.ashrdev.aznd.ui.decor.DecorTypes.GRAPH)) { body() } else body()
}

private const val COMPARE_KEY = "\u0000compare"
private const val EMPTY_MODE_ID = "\u0000empty"

/**
 * An empty chart: the frame (three grid lines, no numbers) with [message] centred inside. Used when a
 * mode has no points (or none in the range), so the page keeps its graph instead of dropping it.
 */
@Composable
internal fun EmptyGraph(message: String, modifier: Modifier = Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val density = LocalDensity.current
    val sidePad = with(density) { 10.dp.toPx() }
    val topPad = with(density) { 8.dp.toPx() }
    val bottomPad = with(density) { 22.dp.toPx() }
    Box(modifier = modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val bottom = size.height - bottomPad
            val chartH = (bottom - topPad).coerceAtLeast(0f)
            listOf(0f, 0.5f, 1f).forEach { f ->
                val y = bottom - f * chartH
                drawLine(grid, Offset(sidePad, y), Offset(size.width - sidePad, y), strokeWidth = 1.dp.toPx())
            }
        }
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun GraphRangeButton(rangeState: GraphRangeState) {
    var rangeMenu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { rangeMenu = true }) {
            Text(rangeState.range.label)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = rangeMenu, onDismissRequest = { rangeMenu = false }) {
            GraphRange.entries.forEach { r ->
                DropdownMenuItem(
                    text = { Text(r.label) },
                    onClick = {
                        rangeMenu = false
                        rangeState.select(r)
                    }
                )
            }
        }
    }
}

@Composable
private fun GraphCanvas(
    points: List<GraphPoint>,
    mode: GraphMode,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // Callers pass a non-empty list; an empty one must not reach points.maxOf / points.last().
    if (points.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val bars = mode.style == GraphStyle.BARS
    val look = LocalAzndStyle.current.graphOf(if (bars) GraphKind.BARS else GraphKind.LINE)
    val primary = look.line
    val grid = look.grid
    val labelStyle = TextStyle(fontSize = 10.sp, color = look.axis)
    val density = LocalDensity.current
    val n = points.size
    val darker = lerp(primary, Color.Black, 0.45f)
    val brighter = lerp(primary, Color.White, 0.55f)
    fun colorFor(point: GraphPoint): Color = when (point.tint) {
        PointTint.NORMAL -> primary
        PointTint.BELOW -> darker
        PointTint.ABOVE -> brighter
    }

    // vertical scale
    val maxV = maxOf(points.maxOf { it.value }, mode.bandMax ?: Double.NEGATIVE_INFINITY)
    val minV = minOf(points.minOf { it.value }, mode.bandMin ?: Double.POSITIVE_INFINITY)
    val yMin: Double
    val yMax: Double
    if (mode.startAtZero) {
        yMin = 0.0
        yMax = if (maxV <= 0.0) 1.0 else maxV * 1.08
    } else {
        val span = maxV - minV
        val pad = if (span <= 0.0) maxOf(1.0, kotlin.math.abs(maxV) * 0.05) else span * 0.15
        yMin = (minV - pad).coerceAtLeast(0.0)
        yMax = maxV + pad
    }
    val ticks = listOf(yMin, (yMin + yMax) / 2, yMax)
    val tickLayouts = remember(ticks, labelStyle) { ticks.map { measurer.measure(GraphWindow.formatValue(it), labelStyle) } }

    // x axis labels
    val spanDays = (points.last().timeMs - points.first().timeMs) / 86_400_000.0
    val axisFmt = remember(spanDays > 300) { SimpleDateFormat(if (spanDays > 300) "MMM yy" else "d MMM", Locale.getDefault()) }
    val firstLabel = remember(points, labelStyle) { measurer.measure(axisFmt.format(Date(points.first().timeMs)), labelStyle) }
    val lastLabel = remember(points, labelStyle) { measurer.measure(axisFmt.format(Date(points.last().timeMs)), labelStyle) }

    val leftPad = (tickLayouts.maxOf { it.size.width }) + with(density) { 8.dp.toPx() }
    val rightPad = with(density) { 10.dp.toPx() }
    val topPad = with(density) { 8.dp.toPx() }
    val bottomPad = with(density) { 22.dp.toPx() }
    val maxBarHalf = with(density) { 9.dp.toPx() }
    val inset = with(density) { 8.dp.toPx() }

    fun barHalf(width: Float): Float {
        val chartW = width - leftPad - rightPad
        return minOf(maxBarHalf, chartW / n * 0.35f).coerceAtLeast(1f)
    }

    fun xAt(i: Int, width: Float): Float {
        val chartW = width - leftPad - rightPad
        if (n == 1) return leftPad + chartW / 2
        val edge = if (bars) barHalf(width) + 2f else inset
        val t0 = points.first().timeMs
        val t1 = points.last().timeMs
        val frac = if (t1 == t0) i / (n - 1).toFloat() else (points[i].timeMs - t0).toFloat() / (t1 - t0).toFloat()
        return leftPad + edge + frac * (chartW - 2 * edge)
    }

    fun nearest(x: Float, width: Float): Int =
        (0 until n).minByOrNull { kotlin.math.abs(xAt(it, width) - x) } ?: 0

    Canvas(
        modifier = modifier
            .pointerInput(points) { detectTapGestures { o -> onSelect(nearest(o.x, size.width.toFloat())) } }
            .pointerInput(points) {
                detectHorizontalDragGestures { change, _ -> onSelect(nearest(change.position.x, size.width.toFloat())) }
            }
    ) {
        val w = size.width
        val bottom = size.height - bottomPad
        val chartH = bottom - topPad
        fun yAt(v: Double): Float = bottom - ((v - yMin) / (yMax - yMin)).toFloat() * chartH

        // grid + y labels
        ticks.forEachIndexed { k, tv ->
            val y = yAt(tv)
            drawLine(grid, Offset(leftPad, y), Offset(w - rightPad, y), strokeWidth = 1.dp.toPx())
            val layout = tickLayouts[k]
            drawText(
                layout,
                topLeft = Offset(leftPad - 6.dp.toPx() - layout.size.width, y - layout.size.height / 2f)
            )
        }

        val bandMin = mode.bandMin
        val bandMax = mode.bandMax
        if (bandMin != null && bandMax != null) {
            val bandTop = yAt(bandMax)
            val bandBottom = yAt(bandMin)
            drawRect(
                color = primary.copy(alpha = 0.12f),
                topLeft = Offset(leftPad, bandTop),
                size = Size(w - rightPad - leftPad, (bandBottom - bandTop).coerceAtLeast(2.dp.toPx()))
            )
        }

        if (bars) {
            val half = barHalf(w)
            for (i in 0 until n) {
                val x = xAt(i, w)
                val top = yAt(points[i].value)
                drawRoundRect(
                    color = if (i == selected) colorFor(points[i]) else colorFor(points[i]).copy(alpha = look.barOpacity * 0.8f),
                    topLeft = Offset(x - half, top),
                    size = Size(half * 2, (bottom - top).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
        } else {
            if (n > 1) {
                val path = Path()
                for (i in 0 until n) {
                    val x = xAt(i, w)
                    val y = yAt(points[i].value)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (look.fillOpacity > 0f) {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(xAt(n - 1, w), bottom)
                        lineTo(xAt(0, w), bottom)
                        close()
                    }
                    drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(primary.copy(alpha = look.fillOpacity), primary.copy(alpha = 0f)), topPad, bottom
                    ))
                }
                drawPath(path, primary, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (n <= 60) {
                for (i in 0 until n) drawCircle(colorFor(points[i]), 4.dp.toPx(), Offset(xAt(i, w), yAt(points[i].value)))
            }
            val sx = xAt(selected, w)
            val sy = yAt(points[selected].value)
            val sc = colorFor(points[selected])
            when (look.highlight) {
                GraphHighlight.DOT -> {
                    drawLine(primary.copy(alpha = 0.35f), Offset(sx, topPad), Offset(sx, bottom), strokeWidth = 1.dp.toPx())
                    drawCircle(sc, 6.dp.toPx(), Offset(sx, sy))
                }
                GraphHighlight.RING -> {
                    drawCircle(sc, 5.dp.toPx(), Offset(sx, sy))
                    drawCircle(sc.copy(alpha = 0.6f), 9.dp.toPx(), Offset(sx, sy), style = Stroke(width = 2.dp.toPx()))
                }
                GraphHighlight.GUIDE -> {
                    drawLine(primary, Offset(sx, topPad), Offset(sx, bottom), strokeWidth = 1.5.dp.toPx())
                    drawCircle(sc, 4.dp.toPx(), Offset(sx, sy))
                }
                GraphHighlight.GLOW -> {
                    drawCircle(
                        androidx.compose.ui.graphics.Brush.radialGradient(listOf(sc.copy(alpha = 0.55f), sc.copy(alpha = 0f)), Offset(sx, sy), 16.dp.toPx()),
                        16.dp.toPx(), Offset(sx, sy)
                    )
                    drawCircle(sc, 5.dp.toPx(), Offset(sx, sy))
                }
            }
        }

        // x labels: first and last date
        val labelY = bottom + 4.dp.toPx()
        drawText(firstLabel, topLeft = Offset(leftPad, labelY))
        if (n > 1) drawText(lastLabel, topLeft = Offset(w - rightPad - lastLabel.size.width, labelY))
    }
}
