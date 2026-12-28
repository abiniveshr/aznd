package com.ashrdev.aznd.ui.common.sliders

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.graphs.ringCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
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

/** Where the ring lies at one moment between the whole ring ([zoom] 0) and the enlarged part (1). [rim] is the width of the band with the names. */
private class DialLayout(size: Size, val n: Int, val at: Float, val zoom: Float, val rim: Float) {
    private val ring = min(size.width, size.height) / 2f - rim
    val centre = Offset(size.width / 2f, mix(size.height / 2f, size.height * 1.12f, zoom))
    val inner = mix(ring * 0.24f, size.height * 0.36f, zoom)
    val outer = mix(ring, centre.y - rim, zoom)
    val step = mix(360f / n, ZOOM_STEP, zoom)
    private val turn = at * 360f / n * (1f - zoom)

    fun offset(i: Int) = ringDistance(i.toFloat(), at, n)

    /** Degrees of spoke [i], 0 is up. */
    fun angle(i: Int): Float = offset(i) * step + turn

    /** Degrees of a place between the spokes of the whole ring. */
    fun angleAt(place: Float): Float = (place - at) * step + turn

    fun direction(i: Int): Offset {
        val a = angle(i) * PI.toFloat() / 180f
        return Offset(sin(a), -cos(a))
    }

    fun radius(position: Float): Float = inner + (outer - inner) * position

    fun point(i: Int, position: Float): Offset = centre + direction(i) * radius(position)

    /** The spokes that are not near the middle fade out while the part is enlarged. */
    fun shown(i: Int): Float = 1f - zoom * ((abs(offset(i)) - 1.15f) / 0.5f).coerceIn(0f, 1f)

    /** Degrees of the place [at] seen from the middle. */
    fun heading(at: Offset): Float = atan2(at.x - centre.x, centre.y - at.y) * 180f / PI.toFloat()

    fun nearest(at: Offset): Int = heading(at).let { h -> (0 until n).minByOrNull { abs(shortTurn(angle(it) - h)) } ?: 0 }

    /** Whether [at] is on the chosen spoke, or less than [wide] beside it. */
    fun onSpoke(i: Int, at: Offset, wide: Float): Boolean {
        val d = at - centre
        val dir = direction(i)
        return abs(d.x * dir.y - d.y * dir.x) < wide && d.x * dir.x + d.y * dir.y > inner
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** [degrees] as a turn between -180 and 180. */
private fun shortTurn(degrees: Float): Float = (degrees % 360f + 540f) % 360f - 180f

/**
 * Many values at once as a ring: every value is a spoke and a curve joins them, with the middle of all of them as a dashed line and the usual span as a band on
 * the spoke. The names stand on the rim.
 *
 * The whole ring is for looking at: a tap on a spoke enlarges the ring with that spoke in the middle, and drags are left to the page. Enlarged, three spokes
 * stand side by side like the chambers of a revolver. An upward or downward drag on the middle one changes the value, up to the edge of the usual span at first
 * (see [SliderAxis.held]); held for a moment before, it moves at a quarter of the speed. Any other drag turns the ring, which runs on after a fast one and
 * clicks into place, and a double tap goes back to the whole ring. With a keyboard the arrows turn and change, with a mouse the wheel changes the middle spoke.
 *
 * Many axes that come in groups show only the names of the groups while the ring is whole, each over its own sector in the colour [tint] gives it, so that a part
 * that falls behind is seen at a glance.
 *
 * [chosen] is the id of an axis to turn to when it changes.
 */
@Composable
fun AxisDial(axes: List<SliderAxis>, modifier: Modifier = Modifier, height: Dp = 300.dp, chosen: String? = null, tint: (String) -> Color = { Color.Unspecified }) {
    if (axes.size < DIAL_LEAST) return
    val n = axes.size
    val key = axes.joinToString("|") { it.id }
    var selected by rememberSaveable(key) { mutableStateOf(0) }
    var enlarged by rememberSaveable { mutableStateOf(false) }
    var stopped by remember { mutableStateOf(false) }
    /** Whether the drag that goes on now pushes against a limit. */
    var blocked by remember { mutableStateOf(false) }
    val turn = remember(key) { Animatable(selected.toFloat()) }
    val zoom by animateFloatAsState(if (enlarged) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(axes)
    var lastTap by remember { mutableStateOf(0L) }
    var lastTapAt by remember { mutableFloatStateOf(-1f) }
    val focus = remember { FocusRequester() }

    fun nearestSpoke() = turn.value.roundToInt().mod(n)

    /** Turns the ring so that [target] stands on top, the short way, and lets it click in. */
    fun turnTo(target: Int) {
        val from = turn.value
        val to = from + ringDistance(target.toFloat(), from.mod(n.toFloat()), n)
        selected = target
        scope.launch { turn.animateTo(to, spring(dampingRatio = 0.42f, stiffness = 900f)) }
    }

    /** Lets the ring run on at [speed] (spokes a second) until it is slow, and click into the nearest place. */
    fun spin(speed: Float) {
        if (abs(speed) < 1.5f) return turnTo(nearestSpoke())
        scope.launch {
            turn.animateDecay(speed.coerceIn(-MOST_SPIN, MOST_SPIN), exponentialDecay(frictionMultiplier = 0.55f, absVelocityThreshold = 1.2f))
            turnTo(nearestSpoke())
        }
    }

    LaunchedEffect(turn, n) {
        var last = turn.value.roundToInt()
        snapshotFlow { turn.value.roundToInt() }.collect {
            if (it != last) {
                selected = it.mod(n)
                if (enlarged) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            last = it
        }
    }
    LaunchedEffect(chosen, key) {
        val i = axes.indexOfFirst { it.id == chosen }
        if (i >= 0 && i != selected) turnTo(i)
    }

    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val nameStyle = MaterialTheme.typography.labelSmall
    val groups = remember(key) { groupsOf(axes) }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(height)) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .focusRequester(focus)
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val steps = if (e.isShiftPressed) 10 else 1
                        when (e.key) {
                            Key.DirectionLeft -> turnTo((selected - 1).mod(n))
                            Key.DirectionRight -> turnTo((selected + 1).mod(n))
                            Key.DirectionUp -> current[selected].onNudge(steps)
                            Key.DirectionDown -> current[selected].onNudge(-steps)
                            else -> return@onKeyEvent false
                        }
                        true
                    }
                    .focusable()
                    .pointerInput(key) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll || !enlarged) continue
                                val change = event.changes.first()
                                val by = change.scrollDelta.y
                                if (by != 0f) current[selected].onNudge(if (by < 0f) 1 else -1)
                                change.consume()
                            }
                        }
                    }
                    .pointerInput(key) {
                        val rim = RIM.toPx()
                        val reach = REACH.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val moving = turn.isRunning
                            val live = enlarged
                            if (live && moving) scope.launch { turn.stop() }
                            val place = Size(size.width.toFloat(), size.height.toFloat())
                            val layout = DialLayout(place, n, turn.value, zoom, rim)
                            val axis = selected
                            val start = current[axis].position
                            val slop = viewConfiguration.touchSlop
                            var mode = 0 // 1 changes the value, 2 turns the ring
                            var speed = 1f
                            var pushed: Float? = null
                            var from = Offset.Zero
                            var left = false
                            var turned = turn.value
                            var last = down.position
                            val track = ArrayDeque<Pair<Long, Float>>()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val d = change.position - down.position
                                if (mode == 0 && change.isConsumed) { left = true; break }
                                if (mode == 0 && d.getDistance() > slop) {
                                    if (!live) { left = true; break }
                                    mode = if (abs(d.y) > abs(d.x) && layout.onSpoke(axis, down.position, reach)) 1 else 2
                                    from = d
                                    last = change.position
                                    if (mode == 1) {
                                        if (moving) scope.launch { turn.animateTo(turn.value.roundToInt().toFloat()) }
                                        if (change.uptimeMillis - down.uptimeMillis > HOLD_MS) {
                                            speed = FINE
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    }
                                }
                                if (mode == 1) {
                                    val to = start - (d.y - from.y) / (layout.outer - layout.inner) * speed
                                    val hit = current[axis].stops(start, to)
                                    pushed = if (current[axis].blocks(to)) to else null
                                    if (hit && !stopped || pushed != null && !blocked) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    blocked = pushed != null
                                    stopped = hit && !blocked
                                    current[axis].onChange(current[axis].held(start, to))
                                    change.consume()
                                } else if (mode == 2) {
                                    if ((change.position - layout.centre).getDistance() > reach * 0.6f) turned -= shortTurn(layout.heading(change.position) - layout.heading(last)) / layout.step
                                    last = change.position
                                    val to = turned
                                    scope.launch { turn.snapTo(to) }
                                    track.addLast(change.uptimeMillis to turned)
                                    while (track.size > 2 && change.uptimeMillis - track.first().first > 90) track.removeAt(0)
                                    change.consume()
                                }
                                if (change.changedToUpIgnoreConsumed()) break
                            }
                            when {
                                left -> {}
                                mode == 1 -> {
                                    current[axis].onDone()
                                    pushed?.let { current[axis].onBlocked(it) }
                                }
                                mode == 2 -> {
                                    val time = if (track.size > 1) track.last().first - track.first().first else 0L
                                    spin(if (time > 0) (track.last().second - track.first().second) * 1000f / time else 0f)
                                }
                                else -> {
                                    val time = down.uptimeMillis
                                    focus.requestFocus()
                                    if (live && time - lastTap < DOUBLE_TAP_MS && abs(down.position.x - lastTapAt) < slop * 4) {
                                        enlarged = false
                                        lastTap = 0L
                                    } else {
                                        val spoke = layout.nearest(down.position)
                                        if (live) {
                                            lastTap = time
                                            lastTapAt = down.position.x
                                            turnTo(spoke)
                                        } else {
                                            selected = spoke
                                            scope.launch { turn.snapTo(spoke.toFloat()) }
                                            enlarged = true
                                        }
                                    }
                                }
                            }
                            stopped = false
                            blocked = false
                        }
                    }
            ) {
                val l = DialLayout(size, n, turn.value, zoom, RIM.toPx())
                clipRect {
                    // with many axes only those round the chosen one lie on the enlarged part, the others would go round it again
                    val near = axes.indices.filter { abs(l.offset(it)) * l.step <= 180.01f }
                    val points = axes.indices.map { l.point(it, axes[it].position) }
                    val curve = ringCurve(l.centre, near.map { l.angle(it) }, near.map { l.radius(axes[it].position) })
                    val line = scheme.onSurface
                    val rim = RIM.toPx()
                    drawCircle(scheme.surfaceVariant, l.outer + rim - 1.dp.toPx(), l.centre)
                    drawCircle(scheme.surface, l.outer, l.centre)
                    for (g in groups) {
                        val c = tint(g.name).takeIf { it != Color.Unspecified } ?: continue
                        val a = if (g.count == 1 && l.shown(g.first) <= 0f) 0f else 1f - zoom * 0.7f
                        sector(l, g, c, a)
                    }
                    drawCircle(line.copy(alpha = 0.18f), l.outer, l.centre, style = Stroke(1.dp.toPx()))
                    for (i in axes.indices) {
                        val a = l.shown(i)
                        if (a <= 0f) continue
                        val on = i == selected
                        drawLine(line.copy(alpha = (if (on) 0.4f else 0.16f) * a), l.point(i, 0f), l.point(i, 1f), 1.5.dp.toPx())
                        axes[i].usual?.let {
                            drawLine(scheme.primary.copy(alpha = 0.22f * a), l.point(i, it.start), l.point(i, it.endInclusive), (if (on) 9f + 9f * zoom else 9f).dp.toPx(), StrokeCap.Round)
                        }
                    }
                    for (i in axes.indices) {
                        val a = l.shown(i)
                        if (a <= 0f) continue
                        limit(l, i, axes[i].floor, 0f, scheme.error.copy(alpha = a), i == selected)
                        limit(l, i, axes[i].ceiling, 1f, scheme.error.copy(alpha = a), i == selected)
                    }
                    drawPath(curve, scheme.primary.copy(alpha = 0.16f))
                    drawPath(curve, scheme.primary, style = Stroke(2.5.dp.toPx()))
                    drawCircle(
                        line.copy(alpha = 0.45f), l.radius(0.5f), l.centre,
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                    )
                    drawHub(l, selected, scheme.primary, scheme.surfaceVariant, line)
                    for (i in axes.indices) {
                        val a = l.shown(i)
                        if (a <= 0f) continue
                        val on = i == selected
                        val r = (if (on) 8f + 5f * zoom else 5f).dp.toPx()
                        drawCircle(scheme.surface.copy(alpha = a), r + 2.dp.toPx(), points[i])
                        drawCircle((if (on || axes[i].changed) scheme.primary else line).copy(alpha = (if (on) 1f else 0.75f) * a), r, points[i])
                    }
                    for (i in axes.indices) {
                        val a = l.shown(i)
                        if (a <= 0f) continue
                        val on = i == selected
                        if (groups.isNotEmpty() && zoom < 0.5f) continue
                        rimText(measurer, axes[i], l, i, line.copy(alpha = (if (on) 1f else 0.75f) * a), if (on) nameStyle.copy(fontWeight = FontWeight.Bold) else nameStyle)
                    }
                    if (zoom < 0.5f) for (g in groups) {
                        val middle = g.first + (g.count - 1) / 2f
                        val mine = selected in g.first until g.first + g.count
                        arcText(
                            measurer, g.name, l.centre, l.angleAt(middle), l.outer + rim / 2f, (l.outer + rim / 2f) * g.count * l.step * PI.toFloat() / 180f - 4.dp.toPx(),
                            line.copy(alpha = if (mine) 1f else 0.75f), if (mine) nameStyle.copy(fontWeight = FontWeight.Bold) else nameStyle
                        )
                    }
                }
            }
            // the canvas says nothing to a screen reader: every handle has a slider of its own on it, which lets touches through
            BoxWithConstraints(Modifier.matchParentSize()) {
                val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                axes.forEachIndexed { i, a ->
                    Box(
                        Modifier
                            .offset {
                                val p = DialLayout(area, n, turn.value, zoom, RIM.toPx()).point(i, a.position)
                                val half = REACH.toPx() / 2f
                                IntOffset((p.x - half).roundToInt().coerceIn(0, area.width.toInt()), (p.y - half).roundToInt().coerceIn(0, area.height.toInt()))
                            }
                            .size(REACH)
                            .semantics {
                                contentDescription = a.label
                                stateDescription = a.text
                                progressBarRangeInfo = ProgressBarRangeInfo(a.position, 0f..1f)
                                setProgress { to -> a.onChange(to); a.onDone(); true }
                            }
                    )
                }
            }
        }
        val axis = axes[selected.coerceIn(0, n - 1)]
        AxisValueRow(axis, note = if (blocked) HELD_NOTE else if (stopped) EDGE_NOTE else null) {
            IconButton(onClick = { enlarged = !enlarged }) {
                Icon(if (enlarged) Icons.Default.ZoomOut else Icons.Default.ZoomIn, contentDescription = if (enlarged) "Show the whole ring" else "Enlarge")
            }
        }
    }
}

/** What a slider says while it is pushed against a limit that other values set. */
internal const val HELD_NOTE = "Other values hold it here. Pull again to change them"

/** Marks where other values stop a spoke, when that is not its end [end]: a bar across it, and what cannot be reached struck out. */
private fun DrawScope.limit(l: DialLayout, i: Int, at: Float, end: Float, color: Color, on: Boolean) {
    if (abs(at - end) < 0.01f) return
    val p = l.point(i, at)
    val d = l.direction(i)
    val half = (if (on) 5f + 6f * l.zoom else 5f).dp.toPx()
    drawLine(color.copy(alpha = color.alpha * 0.35f), l.point(i, end), p, 3.dp.toPx())
    drawLine(color, Offset(p.x - d.y * half, p.y + d.x * half), Offset(p.x + d.y * half, p.y - d.x * half), 2.5.dp.toPx(), StrokeCap.Round)
}

/** How far beside the chosen spoke a drag still takes hold of it. */
private val REACH = 48.dp
private const val HOLD_MS = 300L

/** How much slower a value moves whose spoke was held first. */
private const val FINE = 0.25f

/** The fastest the ring spins, in spokes a second. */
private const val MOST_SPIN = 45f

/** The band round the ring with the names. */
private val RIM = 20.dp

/** The cylinder in the middle: one chamber for every spoke, the chosen one loaded. */
private fun DrawScope.drawHub(l: DialLayout, selected: Int, accent: Color, body: Color, line: Color) {
    val r = l.inner * 0.8f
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

/** Writes the name of an axis on the rim over its spoke, letter by letter and the right way up in the lower half too, and its number inside the rim beside the spoke. */
private fun DrawScope.rimText(measurer: TextMeasurer, axis: SliderAxis, l: DialLayout, i: Int, color: Color, style: TextStyle) {
    val radius = l.outer + l.rim / 2f
    val room = (radius * min(l.step, 150f) * PI.toFloat() / 180f).coerceAtMost(radius * 2.4f)
    val number = measurer.measure(axis.typed, style)
    val dir = l.direction(i)
    val beside = Offset(-dir.y, dir.x) * (number.size.width * (0.5f + 0.15f * abs(dir.y)) + 5.dp.toPx()).coerceAtLeast(number.size.height * 0.8f)
    val at = l.centre + dir * (l.outer - 11.dp.toPx()) + beside
    drawText(number, color, Offset(at.x - number.size.width / 2f, at.y - number.size.height / 2f))
    arcText(measurer, axis.label, l.centre, l.angle(i), radius, room, color, style)
}

/** Writes [name] round the middle of the dial with its middle at [angle], shortened to [room]. */
private fun DrawScope.arcText(measurer: TextMeasurer, name: String, centre: Offset, angle: Float, radius: Float, room: Float, color: Color, style: TextStyle) {
    fun width(text: String): Float = text.sumOf { measurer.measure(it.toString(), style).size.width.toDouble() }.toFloat()
    var text = name
    while (text.length > 3 && width(text) > room) text = text.dropLast(2).trimEnd() + "…"
    val middle = shortTurn(angle)
    val under = abs(middle) > 100f
    var along = -width(text) / 2f
    for (c in text) {
        val glyph = measurer.measure(c.toString(), style)
        val w = glyph.size.width
        val turn = (along + w / 2f) / radius * 180f / PI.toFloat()
        val here = if (under) middle - turn else middle + turn
        rotate(if (under) here + 180f else here, centre) {
            val y = if (under) centre.y + radius else centre.y - radius
            drawText(glyph, color, Offset(centre.x - w / 2f, y - glyph.size.height / 2f))
        }
        along += w
    }
}

/** Neighbouring axes that belong together: [count] of them from [first] on. */
private class AxisGroup(val name: String, val first: Int, val count: Int)

/** Fewer axes than this have room for their own names. */
private const val GROUPS_FROM = 14

private fun groupsOf(axes: List<SliderAxis>): List<AxisGroup> {
    if (axes.size < GROUPS_FROM || axes.any { it.group.isEmpty() }) return emptyList()
    val out = ArrayList<AxisGroup>()
    var from = 0
    for (i in 1..axes.size) if (i == axes.size || axes[i].group != axes[from].group) {
        out.add(AxisGroup(axes[from].group, from, i - from))
        from = i
    }
    return out
}

/** The part of the dial that belongs to a group: a tinted wedge and a stronger band on the rim. */
private fun DrawScope.sector(l: DialLayout, g: AxisGroup, color: Color, alpha: Float) {
    for (i in g.first until g.first + g.count) {
        val shown = l.shown(i) * alpha
        if (shown <= 0f) continue
        val from = l.angle(i) - l.step / 2f - 90f
        val edge = if (i == g.first || i == g.first + g.count - 1) 0.6f else 0f
        val start = if (i == g.first) from + edge else from
        val sweep = l.step - (if (i == g.first) edge else 0f) - (if (i == g.first + g.count - 1) edge else 0f)
        drawArc(color.copy(alpha = 0.13f * shown), start, sweep, true, Offset(l.centre.x - l.outer, l.centre.y - l.outer), Size(l.outer * 2f, l.outer * 2f))
        val r = l.outer + l.rim / 2f
        drawArc(color.copy(alpha = 0.34f * shown), start, sweep, false, Offset(l.centre.x - r, l.centre.y - r), Size(r * 2f, r * 2f), style = Stroke(l.rim - 2.dp.toPx()))
    }
}
