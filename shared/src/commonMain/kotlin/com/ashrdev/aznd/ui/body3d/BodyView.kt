package com.ashrdev.aznd.ui.body3d

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ashrdev.aznd.ui.body3d.gpu.GpuBodyView
import com.ashrdev.aznd.ui.body3d.gpu.rememberBodyEngine
import com.ashrdev.aznd.ui.settings.PerformanceStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot

/** Orbit camera of a [BodyView]: [yaw] and [pitch] in degrees, [zoom] 1 = whole body in view, [focus] the height it looks at (0 the feet, 1 the top of the head), [pan] how far beside the middle, in heights of the body. */
@Stable
class BodyCamera(yaw: Float = 0f, pitch: Float = 0f, zoom: Float = 1f, focus: Float = 0.5f) {
    var yaw by mutableStateOf(yaw)
    var pitch by mutableStateOf(pitch)
    var zoom by mutableStateOf(zoom)
    var focus by mutableStateOf(focus)
    var pan by mutableStateOf(0f)

    /**
     * The metres that fit into the view at zoom 1, for a view in which bodies are to be seen as large as they are: a short one leaves room above its head.
     * 0 fits every body to the view.
     */
    var room by mutableStateOf(0f)

    /** The share of the height of the body one pixel shows, as last drawn. */
    internal var perPixel = 0.001f

    fun reset() {
        pan = 0f
        yaw = 0f
        pitch = 0f
        zoom = 1f
        focus = 0.5f
    }

    /** Looks at the front (true) or the back (false) of the body, level. */
    fun face(front: Boolean) {
        yaw = if (front) 0f else 180f
        pitch = 0f
    }

    /** Moves to the given view over [millis], taking the short way round for yaw. */
    suspend fun animateTo(yaw: Float = this.yaw, pitch: Float = this.pitch, zoom: Float = this.zoom, focus: Float = this.focus, pan: Float = 0f, millis: Int = 350) {
        val startYaw = this.yaw
        val startPitch = this.pitch
        val startZoom = this.zoom
        val startFocus = this.focus
        val startPan = this.pan
        var dYaw = (yaw - startYaw) % 360f
        if (dYaw > 180f) dYaw -= 360f
        if (dYaw < -180f) dYaw += 360f
        animate(0f, 1f, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { t, _ ->
            this.yaw = startYaw + dYaw * t
            this.pitch = startPitch + (pitch - startPitch) * t
            this.zoom = startZoom + (zoom - startZoom) * t
            this.focus = startFocus + (focus - startFocus) * t
            this.pan = startPan + (pan - startPan) * t
        }
        this.yaw = ((startYaw + dYaw) % 360f + 360f) % 360f
    }

    internal fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /** Moves the body with a drag of [dx], [dy] pixels. */
    internal fun shift(dx: Float, dy: Float) {
        pan = (pan - dx * perPixel).coerceIn(-MAX_PAN, MAX_PAN)
        // seen from above the height of the body looks shorter
        focus = (focus + dy * perPixel / cos(pitch * PI.toFloat() / 180f).coerceAtLeast(0.4f)).coerceIn(0f, 1f)
    }

    internal fun orbit(dYaw: Float, dPitch: Float, allowPitch: Boolean) {
        yaw = (yaw + dYaw) % 360f
        if (allowPitch) pitch = (pitch + dPitch).coerceIn(-MAX_PITCH, MAX_PITCH)
    }

    companion object {
        const val MIN_ZOOM = 0.7f
        const val MAX_ZOOM = 4f
        const val MAX_PITCH = 75f
        const val MAX_PAN = 0.5f
    }
}

@Composable
fun rememberBodyCamera(): BodyCamera = remember { BodyCamera() }

/** Frame-build time above which a High body drops to Medium while it is dragged. */
private const val SLOW_BUILD_MS = 12f

/** How long after the last touch the full detail comes back. */
private const val INTERACTION_HOLD_MS = 250L

/** The renderer, deformer and normal-map shading of one level of detail; created on first use. */
private class BodyParts3d {
    var renderer: BodyRenderer? = null
    var deformer: BodyDeformer? = null
    var shading: NormalMapShading? = null
    var slow = false
}

private class BodySlot(val renderer: BodyRenderer, val body: DeformedBody, val shading: NormalMapShading?)

/**
 * Loads one level of detail and shapes it. Keeps the previous slot while a new one is being made, so the
 * figure never disappears while the shape or the quality changes.
 */
@Composable
private fun rememberBodySlot(quality: BodyQuality, shape: BodyShape, maps: Boolean, fibres: Boolean, parts: BodyParts3d): BodySlot? {
    val wanted by rememberUpdatedState(shape)
    val slot by produceState<BodySlot?>(null, quality, maps, fibres) {
        try {
            val asset = BodyAssets.load(quality)
            var renderer = parts.renderer
            var deformer = parts.deformer
            if (renderer == null || deformer == null) {
                renderer = BodyRenderer(asset)
                deformer = BodyDeformer(asset)
                parts.renderer = renderer
                parts.deformer = deformer
            }
            var shading: NormalMapShading? = null
            val mapLod = quality.mapLod
            if (maps && asset.uv != null && mapLod != null) {
                shading = parts.shading
                if (shading == null) {
                    val map = BodyAssets.loadNormalMap(mapLod)
                    if (map != null) shading = NormalMapShading(map).also { parts.shading = it }
                }
            }
            snapshotFlow { wanted }.conflate().collect { next ->
                val body = withContext(Dispatchers.Default) {
                    if (fibres) asset.fibres
                    deformer.deform(next)
                }
                value = BodySlot(renderer, body, shading)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("body3d: could not load body model lod ${quality.lod}: ${e.message}")
        }
    }
    return slot
}

/**
 * The 3D muscle body. Draws nothing until the model is loaded (and keeps the previous figure on screen
 * while a new [shape] is worked out). Drag turns it (and tilts it when [allowPitch]), two fingers or the right mouse button
 * move it, pinch or the mouse wheel zooms, a double tap resets the view and a tap reports the part under the finger through [onPick]
 * (null for empty space); where parts lie behind each other it asks which one, or takes the front one with [frontOnly]. With [interactive] false the view only shows.
 *
 * [quality] null follows the 3D Model setting; pass [BodyQuality.LOW] for thumbnails. A [style] without a mode
 * is drawn in the draw type of that setting. The normal-map option of the setting applies unless the quality is Low.
 *
 * [fat] lays the fat of the body over the muscles.
 *
 * The body is drawn by Filament on the GPU (one shared engine, depth-tested, 4x multisampled when the anti-aliasing setting is on).
 * Where Filament cannot start the software renderer takes over; while it is dragged, Ultra (and High, when its frames are slow)
 * draw the next lower level and the full one returns shortly after.
 */
@Composable
fun BodyView(
    style: BodyStyle,
    modifier: Modifier = Modifier,
    shape: BodyShape = BodyShape.Default,
    quality: BodyQuality? = null,
    camera: BodyCamera = rememberBodyCamera(),
    interactive: Boolean = true,
    allowPitch: Boolean = true,
    frontOnly: Boolean = false,
    fat: BodyFatLayer? = null,
    onPick: ((BodyPartInfo?) -> Unit)? = null
) {
    val engine = rememberBodyEngine()
    var gpuFailed by remember { mutableStateOf(false) }
    if (engine != null && !gpuFailed) {
        GpuBodyView(engine, style, modifier, shape, quality, camera, interactive, allowPitch, frontOnly, fat, onPick) { gpuFailed = true }
    } else {
        CpuBodyView(style, modifier, shape, quality, camera, interactive, allowPitch, frontOnly, onPick)
    }
}

/** The software renderer's view, used when Filament cannot start: the painter's-algorithm pipeline with its own level-of-detail switching while dragged. */
@Composable
internal fun CpuBodyView(
    style: BodyStyle,
    modifier: Modifier = Modifier,
    shape: BodyShape = BodyShape.Default,
    quality: BodyQuality? = null,
    camera: BodyCamera = rememberBodyCamera(),
    interactive: Boolean = true,
    allowPitch: Boolean = true,
    frontOnly: Boolean = false,
    onPick: ((BodyPartInfo?) -> Unit)? = null
) {
    val base = quality ?: PerformanceStore.bodyQuality
    val maps = PerformanceStore.bodyNormalMaps && base.mapLod != null && normalMapShadingSupported()
    val lowerQuality = if (base == BodyQuality.ULTRA || base == BodyQuality.HIGH) base.lower else null

    val mainParts = remember(base) { BodyParts3d() }
    val lowParts = remember(lowerQuality) { BodyParts3d() }
    val drawType = PerformanceStore.bodyDrawType
    val effective = remember(style, drawType) { if (style.mode == null) style.copy(mode = drawType) else style }
    val fibres = effective.mode == BodyRenderMode.FIBRE_LINES
    val main = rememberBodySlot(base, shape, maps, fibres, mainParts)
    val low = if (lowerQuality != null) rememberBodySlot(lowerQuality, shape, maps, fibres, lowParts) else null

    var interacting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hold = remember { arrayOfNulls<Job>(1) }
    val touch = remember {
        {
            hold[0]?.cancel()
            hold[0] = null
            interacting = true
        }
    }
    val release = remember {
        {
            hold[0]?.cancel()
            hold[0] = scope.launch {
                delay(INTERACTION_HOLD_MS)
                interacting = false
            }
            Unit
        }
    }

    val useLow = interacting && low != null && (base == BodyQuality.ULTRA || mainParts.slow)
    val shown = if (useLow) low else main
    val renderer = shown?.renderer
    val resolved = remember(renderer, effective) { renderer?.resolve(effective) }
    val pickCallback by rememberUpdatedState(onPick)
    val shownNow by rememberUpdatedState(shown)
    val antiAlias = PerformanceStore.bodyAntiAlias
    val ss = antiAlias == BodyAntiAlias.FULL && !interacting && shown != null
    val supersample = rememberUpdatedState(if (ss) SUPERSAMPLE else 1f)
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var chooser by remember { mutableStateOf<Pair<Offset, List<BodyPartInfo>>?>(null) }

    val input = Modifier.bodyGestures(camera, allowPitch, interactive, touch, release) { position ->
        val k = supersample.value
        val hits = shownNow?.renderer?.pickAll(position.x * k, position.y * k).orEmpty()
        if (hits.size > 1 && !frontOnly) {
            chooser = position to hits
        } else {
            pickCallback?.invoke(hits.firstOrNull())
        }
    }

    Box(modifier.then(input).onSizeChanged { boxSize = it }) {
        val canvasModifier = if (ss) {
            Modifier
                .layout { measurable, constraints ->
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val placeable = measurable.measure(Constraints.fixed((w * SUPERSAMPLE).toInt(), (h * SUPERSAMPLE).toInt()))
                    layout(w, h) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = 1f / SUPERSAMPLE
                    scaleY = 1f / SUPERSAMPLE
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .fillMaxSize()
        } else {
            Modifier.fillMaxSize()
        }
        Canvas(modifier = canvasModifier) {
            val slot = shown ?: return@Canvas
            val s = resolved ?: return@Canvas
            with(slot.renderer) {
                render(
                    slot.body, s, camera.yaw, camera.pitch, camera.zoom, slot.shading,
                    pixelScale = if (ss) SUPERSAMPLE else 1f,
                    focus = camera.focus,
                    pan = camera.pan
                )
            }
            if (slot === main) {
                val ms = slot.renderer.lastBuildMs
                mainParts.slow = if (mainParts.slow) ms > SLOW_BUILD_MS * 0.7f else ms > SLOW_BUILD_MS
            }
        }
        BodyChooser(chooser, boxSize, { chooser = null }) { info ->
            chooser = null
            pickCallback?.invoke(info)
        }
    }
}

/** The camera gestures of a body view: drag orbits, two fingers move and zoom, a drag with the right or middle button moves, the wheel zooms, a double tap resets, a tap calls [onTap]. */
@Composable
internal fun Modifier.bodyGestures(
    camera: BodyCamera,
    allowPitch: Boolean,
    interactive: Boolean,
    onTouch: () -> Unit,
    onRelease: () -> Unit,
    onTap: (Offset) -> Unit
): Modifier {
    if (!interactive) return this
    val scope = rememberCoroutineScope()
    val slop = LocalViewConfiguration.current.touchSlop
    val touch by rememberUpdatedState(onTouch)
    val release by rememberUpdatedState(onRelease)
    val tap by rememberUpdatedState(onTap)
    return this.pointerInput(camera, allowPitch, slop) {
        awaitPointerEventScope {
            var lastTapTime = 0L
            var lastTapPos = Offset.Zero
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Scroll) {
                    val change = event.changes.first()
                    val dy = change.scrollDelta.y
                    if (dy != 0f) {
                        camera.zoomBy(exp(-dy * 0.1f))
                        change.consume()
                        touch()
                        release()
                    }
                    continue
                }
                if (event.type != PointerEventType.Press) continue
                val down = event.changes.first()
                if (down.isConsumed) continue
                val moving = event.buttons.isSecondaryPressed || event.buttons.isTertiaryPressed
                val result = trackGesture(camera, allowPitch, moving, slop, down.position) { touch() }
                release()
                if (result == GestureEnd.TAP) {
                    val now = down.uptimeMillis
                    if (now - lastTapTime < DOUBLE_TAP_MS && (down.position - lastTapPos).getDistance() < slop * 4) {
                        lastTapTime = 0L
                        scope.launch { camera.animateTo(0f, 0f, 1f, 0.5f) }
                    } else {
                        lastTapTime = now
                        lastTapPos = down.position
                        tap(down.position)
                    }
                }
            }
        }
    }
}

/** The dropdown that lets the user choose between the parts under a tap; [chooser] is the tap position and its parts. */
@Composable
internal fun BodyChooser(
    chooser: Pair<Offset, List<BodyPartInfo>>?,
    boxSize: IntSize,
    onDismiss: () -> Unit,
    onChoose: (BodyPartInfo) -> Unit
) {
    val menu = chooser ?: return
    val density = LocalDensity.current
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        offset = with(density) { DpOffset(menu.first.x.toDp(), (menu.first.y - boxSize.height).toDp()) }
    ) {
        for (info in menu.second) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text(info.label)
                        val group = info.tint?.label
                        if (group != null) Text(group, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                onClick = { onChoose(info) }
            )
        }
    }
}

private const val SUPERSAMPLE = 2f

private const val DOUBLE_TAP_MS = 300L

internal enum class GestureEnd { TAP, DRAG, IGNORED }

/**
 * Follows one press until every pointer is up. One pointer orbits the camera once it moved past [slop];
 * two pointers move it with their middle and zoom with their distance, as does one with [moving]. Without pitch a mostly vertical drag is left alone for a scrolling parent.
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.trackGesture(
    camera: BodyCamera,
    allowPitch: Boolean,
    moving: Boolean,
    slop: Float,
    start: Offset,
    onActive: () -> Unit
): GestureEnd {
    var total = Offset.Zero
    var moved = false
    var ignored = false
    var pinched = false
    var lastSpread = 0f
    var lastMiddle = Offset.Zero
    while (true) {
        val event: PointerEvent = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) {
            return when {
                ignored -> GestureEnd.IGNORED
                moved || pinched -> GestureEnd.DRAG
                else -> GestureEnd.TAP
            }
        }
        if (ignored) continue
        if (pressed.size >= 2) {
            val a = pressed[0].position
            val b = pressed[1].position
            val spread = hypot(a.x - b.x, a.y - b.y)
            if (pinched && lastSpread > 0f && spread > 0f) camera.zoomBy(spread / lastSpread)
            val middle = (a + b) / 2f
            if (pinched && lastSpread > 0f) camera.shift(middle.x - lastMiddle.x, middle.y - lastMiddle.y)
            lastSpread = spread
            lastMiddle = middle
            if (!pinched) onActive()
            pinched = true
            pressed.forEach { it.consume() }
            continue
        }
        val change = pressed[0]
        val delta = change.position - change.previousPosition
        lastSpread = 0f
        if (moving) {
            if (!moved) onActive()
            moved = true
            camera.shift(delta.x, delta.y)
            change.consume()
            continue
        }
        total += delta
        if (!moved && !pinched) {
            if (total.getDistance() < slop) continue
            if (!allowPitch && abs(total.y) > abs(total.x)) {
                ignored = true
                continue
            }
            moved = true
            onActive()
            camera.orbit(total.x * YAW_PER_PX, total.y * PITCH_PER_PX, allowPitch)
        } else if (moved) {
            camera.orbit(delta.x * YAW_PER_PX, delta.y * PITCH_PER_PX, allowPitch)
        }
        if (moved) change.consume()
    }
}

private const val YAW_PER_PX = 0.4f
private const val PITCH_PER_PX = 0.3f
