package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.graphs.closedCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Fewer values than this have no circle to stand on. */
const val DIAL_LEAST = 3

/** Degrees between two spokes of the enlarged part. */
private const val ZOOM_STEP = 34f
private const val DOUBLE_TAP_MS = 300L

/** How far [i] lies from [at] on a ring of [n], the short way round. */
private fun ringDistance(i: Float, at: Float, n: Int): Float {
    val d = (i - at) % n
    return if (d > n / 2f) d - n else if (d < -n / 2f) d + n else d
}

/** Where the ring lies at one moment between the whole circle ([zoom] 0) and the enlarged part (1). */
private class DialLayout(size: Size, val n: Int, val at: Float, val zoom: Float, pad: Float) {
    private fun mix(a: Float, b: Float) = a + (b - a) * zoom
    private val whole = min(size.width, size.height) / 2f - pad
    val centre = Offset(size.width / 2f, mix(size.height / 2f, size.height * 1.16f))
    val outer = mix(whole, size.height * 0.98f)
    val inner = mix(whole * 0.2f, size.height * 0.40f)
    private val step = mix(360f / n, ZOOM_STEP)
    private val turn = at * 360f / n * (1f - zoom)

    fun offset(i: Int) = ringDistance(i.toFloat(), at, n)

    /** Degrees of spoke [i], 0 is up. */
    fun angle(i: Int): Float = offset(i) * step + turn

    fun direction(i: Int): Offset {
        val a = angle(i) * PI.toFloat() / 180f
        return Offset(sin(a), -cos(a))
    }

    fun point(i: Int, position: Float): Offset = centre + direction(i) * (inner + (outer - inner) * position)

    /** The spokes that are not near the middle fade out while the part is enlarged. */
    fun shown(i: Int): Float = 1f - zoom * ((abs(offset(i)) - 1.15f) / 0.5f).coerceIn(0f, 1f)
}

/**
 * Many values at once as a ring: every value is a spoke and a curve joins them, with the middle of all of them as a dashed circle and the usual span as a
 * band on the spoke. Drag along a spoke to change it. Enlarged, three spokes stand side by side like the chambers of a revolver: a sideways drag turns to the
 * next one, which clicks into place, and an upward or downward drag changes the one in the middle. A double tap changes between the two.
 */
@Composable
fun AxisDial(axes: List<SliderAxis>, modifier: Modifier = Modifier, height: Dp = 300.dp) {
    if (axes.size < DIAL_LEAST) return
    val n = axes.size
    val key = axes.joinToString("|") { it.id }
    var selected by rememberSaveable(key) { mutableStateOf(0) }
    var enlarged by rememberSaveable { mutableStateOf(false) }
    val turn = remember(key) { Animatable(selected.toFloat()) }
    val zoom by animateFloatAsState(if (enlarged) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(axes)
    var lastTap by remember { mutableStateOf(0L) }
    var lastTapAt by remember { mutableFloatStateOf(-1f) }

    /** Turns the ring so that [target] stands in the middle, the short way, and lets it click in. */
    fun turnTo(target: Int) {
        val from = turn.value
        val to = from + ringDistance(target.toFloat(), from.mod(n.toFloat()), n)
        selected = target
        scope.launch { turn.animateTo(to, spring(dampingRatio = 0.42f, stiffness = 900f)) }
    }

    LaunchedEffect(turn, n) {
        var last = turn.value.roundToInt()
        snapshotFlow { turn.value.roundToInt() }.collect {
            if (it != last && enlarged) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            last = it
        }
    }

    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val valueStyle = MaterialTheme.typography.labelMedium

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = "Dial of ${axes.joinToString { it.label }}" }
                .pointerInput(key) {
                    val pad = LABEL_ROOM.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val layout = DialLayout(Size(this.size.width.toFloat(), this.size.height.toFloat()), n, turn.value, zoom, pad)
                        val from = down.position - layout.centre
                        val heading = atan2(from.x, -from.y) * 180f / PI.toFloat()
                        fun off(i: Int): Float = abs(((layout.angle(i) - heading) % 360f + 540f) % 360f - 180f)
                        val near = (0 until n).minByOrNull { off(it) } ?: 0
                        val inPart = enlarged
                        val axis = if (inPart) ((turn.value.roundToInt() % n) + n) % n else near
                        val along = layout.direction(axis)
                        val start = current[axis].position
                        val startTurn = turn.value
                        val slop = viewConfiguration.touchSlop
                        var mode = 0 // 1 changes the value, 2 turns the ring
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val d = change.position - down.position
                            if (mode == 0 && change.isConsumed) break
                            if (mode == 0 && d.getDistance() > slop) {
                                mode = if (inPart && abs(d.x) > abs(d.y)) 2 else 1
                                if (mode == 1 && !inPart) turnTo(axis)
                            }
                            if (mode == 1) {
                                val moved = (d.x * along.x + d.y * along.y) / (layout.outer - layout.inner)
                                current[axis].onChange((start + moved).coerceIn(0f, 1f))
                                change.consume()
                            } else if (mode == 2) {
                                val perStep = ZOOM_STEP * PI.toFloat() / 180f * (layout.inner + layout.outer) * 0.5f
                                val to = startTurn - d.x / perStep
                                selected = ((to.roundToInt() % n) + n) % n
                                scope.launch { turn.snapTo(to) }
                                change.consume()
                            }
                            if (change.changedToUpIgnoreConsumed()) break
                        }
                        when (mode) {
                            1 -> current[axis].onDone()
                            2 -> turnTo(((turn.value.roundToInt() % n) + n) % n)
                            else -> {
                                val time = down.uptimeMillis
                                if (time - lastTap < DOUBLE_TAP_MS && abs(down.position.x - lastTapAt) < slop * 4) {
                                    enlarged = !enlarged
                                    lastTap = 0L
                                } else {
                                    lastTap = time
                                    lastTapAt = down.position.x
                                    turnTo(near)
                                }
                            }
                        }
                    }
                }
        ) {
            val l = DialLayout(this.size, n, turn.value, zoom, LABEL_ROOM.toPx())
            clipRect {
                val points = axes.indices.map { l.point(it, axes[it].position) }
                val curve = closedCurve(points, 0.5f)
                val line = scheme.onSurface
                drawCircle(line.copy(alpha = 0.10f), l.outer, l.centre, style = Stroke(1.dp.toPx()))
                drawCircle(
                    line.copy(alpha = 0.35f), (l.inner + l.outer) / 2f, l.centre,
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                )
                for (i in axes.indices) {
                    val a = l.shown(i)
                    if (a <= 0f) continue
                    val on = i == selected
                    drawLine(line.copy(alpha = (if (on) 0.4f else 0.16f) * a), l.point(i, 0f), l.point(i, 1f), 1.5.dp.toPx())
                    axes[i].usual?.let {
                        drawLine(scheme.primary.copy(alpha = 0.22f * a), l.point(i, it.start), l.point(i, it.endInclusive), (8f + 8f * zoom).dp.toPx(), StrokeCap.Round)
                    }
                }
                drawPath(curve, scheme.primary.copy(alpha = 0.16f))
                drawPath(curve, scheme.primary, style = Stroke(2.5.dp.toPx()))
                drawHub(l, selected, scheme.primary, scheme.surfaceVariant, line)
                for (i in axes.indices) {
                    val a = l.shown(i)
                    if (a <= 0f) continue
                    val on = i == selected
                    val r = (if (on) 8f + 4f * zoom else 5f + 3f * zoom).dp.toPx()
                    drawCircle(scheme.surface.copy(alpha = a), r + 2.dp.toPx(), points[i])
                    drawCircle((if (on || axes[i].changed) scheme.primary else line).copy(alpha = (if (on) 1f else 0.75f) * a), r, points[i])
                }
                for (i in axes.indices) {
                    val a = l.shown(i)
                    if (a <= 0f) continue
                    val on = i == selected
                    label(measurer, axes[i], l, i, if (on) scheme.primary.copy(alpha = a) else line.copy(alpha = 0.72f * a), labelStyle, valueStyle)
                }
            }
        }
        val axis = axes[selected.coerceIn(0, n - 1)]
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { enlarged = !enlarged }) {
                Icon(if (enlarged) Icons.Default.ZoomOut else Icons.Default.ZoomIn, contentDescription = if (enlarged) "Show the whole ring" else "Enlarge")
            }
            IconButton(onClick = { axis.onNudge(-1) }) { Icon(Icons.Default.Remove, contentDescription = "Less") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(axis.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(axis.text, style = MaterialTheme.typography.titleMedium, color = scheme.primary)
            }
            IconButton(onClick = { axis.onNudge(1) }) { Icon(Icons.Default.Add, contentDescription = "More") }
            IconButton(onClick = axis.onReset, enabled = axis.changed) { Icon(Icons.Default.Refresh, contentDescription = "Reset ${axis.label}") }
        }
        if (axis.less.isNotEmpty() || axis.more.isNotEmpty()) {
            Text(
                "In: ${axis.less.replaceFirstChar { it.lowercase() }}  ·  out: ${axis.more.replaceFirstChar { it.lowercase() }}",
                style = labelStyle, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center
            )
        }
    }
}

private val LABEL_ROOM = 40.dp

/** The cylinder in the middle: one chamber for every spoke, the chosen one loaded. */
private fun DrawScope.drawHub(l: DialLayout, selected: Int, accent: Color, body: Color, line: Color) {
    val r = l.inner * 0.86f
    drawCircle(body, r, l.centre)
    drawCircle(line.copy(alpha = 0.3f), r, l.centre, style = Stroke(1.dp.toPx()))
    val ring = r * (0.62f + 0.16f * l.zoom)
    val chamber = min(r * 0.2f, PI.toFloat() * ring / l.n * 0.62f)
    for (i in 0 until l.n) {
        val a = l.shown(i)
        if (a <= 0f) continue
        val c = l.centre + l.direction(i) * ring
        drawCircle(if (i == selected) accent.copy(alpha = a) else line.copy(alpha = 0.14f * a), chamber, c)
        drawCircle(line.copy(alpha = 0.35f * a), chamber, c, style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    axis: SliderAxis,
    l: DialLayout,
    i: Int,
    color: Color,
    labelStyle: TextStyle,
    valueStyle: TextStyle
) {
    val wide = (if (l.zoom > 0.5f) 104.dp else 78.dp).toPx().toInt()
    val limits = Constraints(maxWidth = wide)
    val name = measurer.measure(axis.short, labelStyle.copy(textAlign = TextAlign.Center), overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = limits)
    val value = measurer.measure(axis.text, valueStyle, maxLines = 1, constraints = limits)
    val w = maxOf(name.size.width, value.size.width).toFloat()
    val h = (name.size.height + value.size.height).toFloat()
    val dir = l.direction(i)
    val gap = 8.dp.toPx()
    val end = l.centre + dir * (l.outer + gap)
    // the box touches the end of the spoke with the side that faces it
    val x = (end.x + dir.x * w / 2f - w / 2f).coerceIn(2f, (size.width - w - 2f).coerceAtLeast(2f))
    val y = (end.y + dir.y * h / 2f - h / 2f).coerceIn(0f, (size.height - h).coerceAtLeast(0f))
    drawText(name, color, Offset(floor(x + (w - name.size.width) / 2f), y))
    drawText(value, color, Offset(floor(x + (w - value.size.width) / 2f), y + name.size.height))
}
