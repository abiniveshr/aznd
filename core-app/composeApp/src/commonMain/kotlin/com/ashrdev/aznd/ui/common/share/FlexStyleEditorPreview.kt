package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.platform.javaRound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The preview of the style editor (see FlexStyleEditor.kt): the sample poster, drawn with the unsaved poster style off the
 * main thread into a bitmap, and the gestures on it: tap a tile or a decoration to select it; drag, pinch, twist and the
 * corner and rotation handles to edit the selected decoration. Nothing here re-renders while a finger is down: the
 * selection outline follows the finger and the bitmap is made again when it lifts.
 */

/** The dark and light looks the preview can take. */
private val DARK_LOOK = FlexPalettes.Midnight
private val LIGHT_LOOK = FlexPalettes.Paper

/** How far above the box the rotation handle sits, and how big a handle's touch area is. */
private val ROT_GAP = 36.dp
private val HANDLE_REACH = 24.dp

/** The sample content and its pictures, loaded once for the editor. */
internal class StyleEdSample(val content: FlexContent, val assets: FlexAssets)

/** One rendered preview: the bitmap, the plan and the element boxes it was drawn from, and the spec (with the draft poster style) it shows. */
internal class StyleEdFrame(
    val image: ImageBitmap,
    val plan: FlexPlan,
    val boxes: List<FlexElementBox>,
    val spec: FlexSpec
)

/**
 * The sample content with every text naming what it is ("Title", "Kicker", "Label", "List item", "Detail", "Body text"), so a
 * style is judged on its own look rather than on a workout: [flexTitleSampleContent] (hero numbers are 123), and the labels of
 * the graphs and calendars named "Label" too. Pictures, graphs and calendars are [base]'s own; the watermark is the poster's.
 * Pure and cheap: safe to call on any thread.
 */
internal fun styleEdTitleSample(base: FlexContent): FlexContent {
    val c = flexTitleSampleContent(base)
    return c.copy(
        graphs = c.graphs.map { it.copy(label = "Label") },
        calendars = c.calendars.map { it.copy(label = "Label") }
    )
}

/** The sample for the editor: the placeholder content with the title-only texts. Blocking: call off the main thread. */
internal suspend fun styleEdLoadSample(): StyleEdSample = withContext(Dispatchers.Default) {
    val content = styleEdTitleSample(FlexSampleContent.load())
    val probe = FlexSpec(flexStyleOf(DARK_LOOK), styleEdBlocks(content, FlexBlockType.entries.toSet()))
    StyleEdSample(content, loadFlexAssets(probe, content))
}

/** The sample cards of the types in [types] that [content] has something for (ids are stable per type). */
internal fun styleEdBlocks(content: FlexContent, types: Set<FlexBlockType>): List<FlexBlock> =
    FlexBlockType.entries.filter { it in types && content.has(it) }.map { t ->
        FlexBlock(
            id = t.ordinal + 1,
            type = t,
            stat = FlexWorkoutStat.SESSION,
            // Off: the stats card shows just its Label / Value cells, without a "Title · Date" line over them.
            flag = t != FlexBlockType.WORKOUT_STATS,
            text = if (t == FlexBlockType.TEXT) "Body text" else "",
            graph = if (t == FlexBlockType.GRAPH) {
                FlexGraphConfig(listOf(FlexGraphLine("e1rm", "Exercise A")))
            } else {
                FlexGraphConfig()
            }
        )
    }

/** The card types the sample shows by default on a size (the ones that fit it). */
internal fun styleEdDefaultTypes(aspect: FlexAspect): Set<FlexBlockType> = when (aspect) {
    FlexAspect.SQUARE -> setOf(FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.DAY_NOTE)
    FlexAspect.PORTRAIT -> setOf(
        FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.STREAKS,
        FlexBlockType.EXERCISES, FlexBlockType.GRAPH, FlexBlockType.DAY_NOTE
    )
    FlexAspect.STORY -> setOf(
        FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.STREAKS, FlexBlockType.EXERCISES,
        FlexBlockType.WORKOUT_PLAN, FlexBlockType.GRAPH, FlexBlockType.CALENDAR, FlexBlockType.TEXT, FlexBlockType.DAY_NOTE
    )
    FlexAspect.WIDE -> setOf(FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.EXERCISES, FlexBlockType.GRAPH)
    FlexAspect.FREE -> setOf(
        FlexBlockType.HEADER, FlexBlockType.WORKOUT_STATS, FlexBlockType.STREAKS, FlexBlockType.EXERCISES, FlexBlockType.DAY_NOTE
    )
}

/**
 * The sample's style on the dark or the light look (the layout stays the one [fitted] has). With the style's own [theme] the
 * sample takes that instead (colour edits show at once, the layout refits a moment later).
 */
internal fun styleEdLook(fitted: FlexSpec, dark: Boolean, theme: FlexStyle?): FlexSpec =
    fitted.copy(
        style = if (theme != null) fitted.style.withThemeOf(theme) else fitted.style.withPalette(if (dark) DARK_LOOK else LIGHT_LOOK)
    )

/** The styles the colour rule rows show their swatches on (both are the style's [theme] when it has one). */
internal fun styleEdLookStyle(aspect: FlexAspect, dark: Boolean, theme: FlexStyle?): FlexStyle {
    val base = flexStyleOf(if (dark) DARK_LOOK else LIGHT_LOOK, aspect)
    return if (theme != null) base.withThemeOf(theme) else base
}

/** The width the preview bitmap is made at: smaller for the fit-to-screen view, the export size for the zoomable one. */
internal fun styleEdBitmapWidth(aspect: FlexAspect, exportSize: Boolean): Int =
    if (exportSize) aspect.width else (aspect.width * 2 / 3).coerceAtLeast(360)

/**
 * Draws [look] (the sample spec) with the unsaved [posterStyle] into a bitmap [widthPx] wide. Blocking, a few hundred
 * milliseconds on a slow phone: call off the main thread.
 */
internal fun styleEdRender(look: FlexSpec, posterStyle: FlexPosterStyle, sample: StyleEdSample, widthPx: Int): StyleEdFrame {
    val shown = FlexPosterStyles.preview(look, posterStyle)
    val plan = FlexPainter.plan(shown, sample.content, sample.assets)
    val boxes = FlexPainter.elementBoxes(look, sample.content, sample.assets, posterStyle, plan)
    val w = widthPx.coerceAtLeast(1)
    val h = (plan.height * (w / plan.width)).roundToInt().coerceAtLeast(1)
    val image = ImageBitmap(w, h)
    FlexPainter.draw(ComposeCanvas(image), w.toFloat(), shown, sample.content, sample.assets, plan)
    return StyleEdFrame(image, plan, boxes, shown)
}

/** [flexElementRect] writing into a [FlexRectF] (the editor's gesture code works with those). */
internal fun flexElementRect(e: FlexElement, ax: Float, ay: Float, aw: Float, ah: Float, out: FlexRectF) {
    val r = flexElementRect(e, ax, ay, aw, ah)
    out.set(r.left, r.top, r.right, r.bottom)
}

// ---------------------------------------------------------------------------------------------
// Geometry of an element on the poster
// ---------------------------------------------------------------------------------------------

/** Writes the anchor box of [e] (the poster, or the tile it is attached to) into [out]; false when that tile is not on the poster. */
internal fun styleEdAnchorRect(e: FlexElement, plan: FlexPlan, blocks: List<FlexBlock>, blockId: Int?, out: FlexRectF): Boolean {
    val a = e.anchor
    if (a !is FlexAnchor.Tile) {
        out.set(0f, 0f, plan.width, plan.height)
        return true
    }
    val named = if (blockId == null) null else plan.box(blockId)
    val ofType = if (named != null && blocks.firstOrNull { it.id == named.id }?.type == a.type) named else null
    val box = ofType ?: plan.boxes.firstOrNull { b -> blocks.firstOrNull { it.id == b.id }?.type == a.type } ?: return false
    out.set(box.left, box.top, box.left + box.width, box.top + box.height)
    return true
}

/**
 * [e] with its box moved so that the box has the centre ([cx], [cy]) and the size [w] by [h] (card pixels), written back
 * in the element's own units, inside the anchor box ([ax], [ay], [aw], [ah]). At least a fifth of the box stays inside the anchor.
 */
internal fun styleEdPlace(e: FlexElement, cx: Float, cy: Float, w: Float, h: Float, ax: Float, ay: Float, aw: Float, ah: Float): FlexElement {
    if (aw <= 0f || ah <= 0f) return e
    val bw = max(w, 2f)
    val bh = max(h, 2f)
    val loX = ax - 0.8f * bw
    val loY = ay - 0.8f * bh
    val left = (cx - bw / 2f).coerceIn(loX, max(loX, ax + aw - 0.2f * bw))
    val top = (cy - bh / 2f).coerceIn(loY, max(loY, ay + ah - 0.2f * bh))
    val nx = if (e.xUnit == FlexUnit.PIXELS) left - ax else (left - ax) / aw
    val nw = if (e.xUnit == FlexUnit.PIXELS) bw else bw / aw
    val fromTop = top - ay
    val offY = if (e.pinBottom) ah - fromTop - bh else fromTop
    val ny = if (e.yUnit == FlexUnit.PIXELS) offY else offY / ah
    val nh = if (e.yUnit == FlexUnit.PIXELS) bh else bh / ah
    return e.withBase(x = nx, y = ny, w = nw, h = nh)
}

/**
 * [start] moved by ([dx], [dy]) card pixels, scaled by [scale] around its centre and turned to [rotation] degrees. A text
 * scales its size and height (its width is where it may run); a shape scaled from a corner may change shape ([scaleY]).
 */
internal fun styleEdTransform(
    start: FlexElement, anchor: FlexRectF, dx: Float, dy: Float, scale: Float, scaleY: Float, rotation: Float
): FlexElement {
    val box = FlexRectF()
    flexElementRect(start, anchor.left, anchor.top, anchor.width(), anchor.height(), box)
    val sx = scale.coerceIn(0.05f, 20f)
    val sy = scaleY.coerceIn(0.05f, 20f)
    val w = if (start is FlexElement.Text) box.width() else box.width() * sx
    val h = box.height() * sy
    val placed = styleEdPlace(
        start, box.centerX() + dx, box.centerY() + dy, w, h,
        anchor.left, anchor.top, anchor.width(), anchor.height()
    ).withBase(rotation = styleEdNormalise(rotation))
    return if (placed is FlexElement.Text && start is FlexElement.Text) placed.copy(sizePx = (start.sizePx * sy).coerceIn(4f, 600f)) else placed
}

/** [deg] brought into -180..180. */
internal fun styleEdNormalise(deg: Float): Float {
    var d = deg % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}

/** [e] moved by ([dx], [dy]) card pixels, or centred in its anchor box when [centre]. Null when its anchor is not on the poster. */
internal fun styleEdNudge(e: FlexElement, frame: StyleEdFrame, blockId: Int?, dx: Float, dy: Float, centre: Boolean): FlexElement? {
    val anchor = FlexRectF()
    if (!styleEdAnchorRect(e, frame.plan, frame.spec.blocks, blockId, anchor)) return null
    val box = FlexRectF()
    flexElementRect(e, anchor.left, anchor.top, anchor.width(), anchor.height(), box)
    val cx = if (centre) anchor.centerX() else box.centerX() + dx
    val cy = if (centre) anchor.centerY() else box.centerY() + dy
    return styleEdPlace(e, cx, cy, box.width(), box.height(), anchor.left, anchor.top, anchor.width(), anchor.height())
}

// ---------------------------------------------------------------------------------------------
// The preview itself
// ---------------------------------------------------------------------------------------------

/**
 * The rendered [frame] at [width] by [height], with the selection drawn over it and the gestures that select and edit.
 * [selElement] is the selected decoration as the draft has it now (so its outline follows the finger before the bitmap
 * catches up); [selTile] the selected card type. [twoFinger] allows pinch and twist on the selected decoration (off
 * while the view itself is being zoomed). [onEdit] gets the selected decoration changed by a gesture, once per frame of it.
 */
@Composable
internal fun StyleEdPreview(
    frame: StyleEdFrame,
    selTile: FlexBlockType?,
    selElement: FlexElement?,
    selBlockId: Int?,
    twoFinger: Boolean,
    width: Dp,
    height: Dp,
    onSelectTile: (FlexBlockType) -> Unit,
    onSelectElement: (id: String, blockId: Int?) -> Unit,
    onClear: () -> Unit,
    onEdit: (FlexElement) -> Unit,
    onDragging: (Boolean) -> Unit
) {
    val frameNow by rememberUpdatedState(frame)
    val tileNow by rememberUpdatedState(selTile)
    val elementNow by rememberUpdatedState(selElement)
    val blockNow by rememberUpdatedState(selBlockId)
    val twoNow by rememberUpdatedState(twoFinger)
    val selectTileNow by rememberUpdatedState(onSelectTile)
    val selectElementNow by rememberUpdatedState(onSelectElement)
    val clearNow by rememberUpdatedState(onClear)
    val editNow by rememberUpdatedState(onEdit)
    val draggingNow by rememberUpdatedState(onDragging)

    val image = frame.image
    val primary = MaterialTheme.colorScheme.primary
    val anchor = remember { FlexRectF() }
    val box = remember { FlexRectF() }

    Canvas(
        modifier = Modifier
            .size(width, height)
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val f = frameNow
                    if (size.width <= 0) return@detectTapGestures
                    val k = f.plan.width / size.width.toFloat()
                    val x = p.x * k
                    val y = p.y * k
                    val hit = f.boxes.lastOrNull { it.contains(x, y) }
                    if (hit != null) {
                        val same = hit.elementId == elementNow?.id && (hit.blockId == null || hit.blockId == blockNow)
                        if (same) clearNow() else selectElementNow(hit.elementId, hit.blockId)
                        return@detectTapGestures
                    }
                    val tile = f.plan.hit(x, y)
                    val type = if (tile == null) null else f.spec.blocks.firstOrNull { it.id == tile.id }?.type
                    if (type == null) clearNow() else if (type == tileNow) clearNow() else selectTileNow(type)
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = elementNow ?: return@awaitEachGesture
                    val f = frameNow
                    if (size.width <= 0) return@awaitEachGesture
                    val k = f.plan.width / size.width.toFloat()
                    val anc = FlexRectF()
                    if (!styleEdAnchorRect(start, f.plan, f.spec.blocks, blockNow, anc)) return@awaitEachGesture
                    val rect = FlexRectF()
                    flexElementRect(start, anc.left, anc.top, anc.width(), anc.height(), rect)
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val hw = rect.width() / 2f
                    val hh = rect.height() / 2f
                    val rad = toRadians(start.rotation.toDouble())
                    val cs = cos(rad).toFloat()
                    val sn = sin(rad).toFloat()
                    val px = down.position.x * k
                    val py = down.position.y * k
                    val reach = HANDLE_REACH.toPx() * k
                    val gap = ROT_GAP.toPx() * k
                    val rotX = cx + 0f * cs - (-(hh + gap)) * sn
                    val rotY = cy + 0f * sn + (-(hh + gap)) * cs
                    val cornerX = cx + hw * cs - hh * sn
                    val cornerY = cy + hw * sn + hh * cs
                    val dx0 = px - cx
                    val dy0 = py - cy
                    val lx0 = dx0 * cs + dy0 * sn
                    val ly0 = -dx0 * sn + dy0 * cs
                    val slop = 10.dp.toPx() * k
                    // 1 = rotation handle, 2 = corner handle, 0 = the body.
                    val mode = when {
                        hypot(px - rotX, py - rotY) <= reach -> 1
                        hypot(px - cornerX, py - cornerY) <= reach -> 2
                        abs(lx0) <= hw + slop && abs(ly0) <= hh + slop -> 0
                        else -> return@awaitEachGesture
                    }
                    val touchSlop = viewConfiguration.touchSlop
                    val grabDistance = max(hypot(dx0, dy0), 1f)
                    var pan = Offset.Zero
                    var zoom = 1f
                    var turn = 0f
                    var begun = mode != 0
                    if (begun) {
                        down.consume()
                        draggingNow(true)
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            if (!begun && event.changes.any { it.isConsumed }) break
                            if (pressed >= 2 && !twoNow) continue
                            val many = pressed >= 2
                            if (mode == 0) {
                                pan += event.calculatePan()
                                if (many) {
                                    zoom *= event.calculateZoom()
                                    turn += event.calculateRotation()
                                }
                                if (!begun && (many || pan.getDistance() > touchSlop)) {
                                    begun = true
                                    draggingNow(true)
                                }
                            }
                            if (!begun) continue
                            event.changes.forEach { it.consume() }
                            val own = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                            val next: FlexElement = when (mode) {
                                1 -> {
                                    val ax = own.position.x * k - cx
                                    val ay = own.position.y * k - cy
                                    var deg = toDegrees(atan2(ay, ax).toDouble()).toFloat() + 90f
                                    deg = styleEdNormalise(deg)
                                    val snapped = javaRound(deg / 90f) * 90f
                                    if (abs(deg - snapped) < 3f) deg = styleEdNormalise(snapped)
                                    styleEdTransform(start, anc, 0f, 0f, 1f, 1f, deg)
                                }
                                2 -> {
                                    val vx = own.position.x * k - cx
                                    val vy = own.position.y * k - cy
                                    val uniform = hypot(vx, vy) / grabDistance
                                    if (start is FlexElement.Shape) {
                                        val lx = abs(vx * cs + vy * sn)
                                        val ly = abs(-vx * sn + vy * cs)
                                        styleEdTransform(
                                            start, anc, 0f, 0f,
                                            lx / max(abs(lx0), 1f), ly / max(abs(ly0), 1f), start.rotation
                                        )
                                    } else {
                                        styleEdTransform(start, anc, 0f, 0f, uniform, uniform, start.rotation)
                                    }
                                }
                                else -> styleEdTransform(
                                    start, anc, pan.x * k, pan.y * k, zoom, zoom, styleEdNormalise(start.rotation + turn)
                                )
                            }
                            editNow(next)
                        }
                    } finally {
                        if (begun) draggingNow(false)
                    }
                }
            }
    ) {
        drawImage(
            image = image,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Medium
        )
        val k = size.width / frame.plan.width
        val radius = CornerRadius(8.dp.toPx())
        if (selTile != null) {
            for (b in frame.plan.boxes) {
                if (frame.spec.blocks.firstOrNull { it.id == b.id }?.type != selTile) continue
                outlineArea(floatArrayOf(b.left, b.top, b.width, b.height), k, primary, 0.10f, radius)
            }
        }
        val el = selElement
        if (el != null && styleEdAnchorRect(el, frame.plan, frame.spec.blocks, selBlockId, anchor)) {
            flexElementRect(el, anchor.left, anchor.top, anchor.width(), anchor.height(), box)
            val cx = box.centerX() * k
            val cy = box.centerY() * k
            val hw = box.width() * k / 2f
            val hh = box.height() * k / 2f
            val gap = ROT_GAP.toPx()
            rotate(el.rotation, pivot = Offset(cx, cy)) {
                drawRect(primary.copy(alpha = 0.12f), topLeft = Offset(cx - hw, cy - hh), size = Size(hw * 2f, hh * 2f))
                drawRect(primary, topLeft = Offset(cx - hw, cy - hh), size = Size(hw * 2f, hh * 2f), style = Stroke(width = 2.dp.toPx()))
                drawLine(primary, Offset(cx, cy - hh), Offset(cx, cy - hh - gap), strokeWidth = 2.dp.toPx())
                drawCircle(primary, radius = 11.dp.toPx(), center = Offset(cx, cy - hh - gap))
                drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy - hh - gap))
                drawCircle(primary, radius = 11.dp.toPx(), center = Offset(cx + hw, cy + hh))
                drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(cx + hw, cy + hh))
            }
        }
    }
}
