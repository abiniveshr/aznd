package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.common.tiling.DropKind
import com.ashrdev.aznd.ui.common.tiling.DropSpot
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileSnap
import com.ashrdev.aznd.ui.common.tiling.TileSnapped
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.common.tiling.dropSpot
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Poster page: only the live poster (drag, resize and tap on it, the floating Undo / Redo / Best fit menu). While a
 * card is selected the poster moves into the top half and [panel] fills the bottom half with that card's settings.
 * Tapping empty poster space, the close button or Back deselects ([onSelect] with null).
 */
@Composable
internal fun FlexViewPage(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    bottom: Dp,
    onCard: (FlexSpec) -> Unit,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    /** The selected card's settings (FlexCardConfig in panel mode), drawn in the bottom half under the shrunk poster. */
    panel: @Composable (blockId: Int) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAutoAlign: () -> Unit,
    onResizeLayout: (TileNode?) -> Unit,
    onFreeBox: (id: Int, x: Float, y: Float, w: Float, h: Float, continuous: Boolean) -> Unit,
    onLayer: (id: Int, front: Boolean) -> Unit,
    onMode: (FlexLayoutMode) -> Unit,
    aligning: Boolean,
    veiled: Boolean = false,
    /** Opens the picture picker for the empty photo card [blockId] (a "+" over each such card); null shows no "+". */
    onPickPhoto: ((blockId: Int) -> Unit)? = null
) {
    val mode = spec.style.layoutMode
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var dragging by remember { mutableStateOf<Int?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var spot by remember { mutableStateOf<DropSpot?>(null) }
    var pointing by remember { mutableStateOf<DropSpot?>(null) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val lift = remember { Animatable(0f) }
    var heldBox by remember { mutableStateOf<FlexBlockBox?>(null) }
    var freeAt by remember { mutableStateOf<TileSnapped?>(null) }

    val planNow by rememberUpdatedState(plan)
    val specNow by rememberUpdatedState(spec)
    val contentNow by rememberUpdatedState(content)
    val assetsNow by rememberUpdatedState(assets)
    val cardNow by rememberUpdatedState(onCard)
    val resizeNow by rememberUpdatedState(onResizeLayout)
    val selectNow by rememberUpdatedState(onSelect)
    val modeNow by rememberUpdatedState(mode)
    val veiledNow by rememberUpdatedState(veiled)
    val freeBoxNow by rememberUpdatedState(onFreeBox)

    var ghost by remember { mutableStateOf<DropGhost?>(null) }
    LaunchedEffect(spot) {
        val aimed = spot
        val tree = aimed?.tree
        if (aimed == null || tree == null) {
            ghost = null
            return@LaunchedEffect
        }
        val sp = specNow
        val ct = contentNow
        val ad = assetsNow
        val made = withContext(Dispatchers.Default) {
            runCatching {
                val next = FlexPainter.withTree(sp, tree)
                val keep = FlexPainter.keeper(sp, ct, ad)
                val p = FlexPainter.plan(next, ct, ad)
                DropGhost(aimed, sp, next, p, keep.holds(next, p))
            }.getOrNull()
        }
        if (made != null && spot === aimed) ghost = made
    }

    // Every tile has its own glide, a spring on its place: a new target (the finger crossing into another zone) starts
    // from where the tile is on screen, at the speed it has, so nothing jumps or stops. Read only when drawing.
    val glides = remember { HashMap<Int, FlexGlide>() }
    var resizing by remember { mutableStateOf(false) }
    var letGo by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    var released by remember { mutableStateOf<Int?>(null) }
    fun glideTo(target: FlexPlan) {
        val live = HashSet<Int>()
        for (b in target.boxes) {
            val at = Offset(b.left, b.top)
            live.add(b.id)
            val fly = letGo?.takeIf { it.first == b.id }?.second
            val own = glides[b.id]
            val glide = when {
                resizing -> FlexGlide(at)
                fly != null -> FlexGlide(fly)
                own != null -> own
                else -> FlexGlide(at)
            }
            glides[b.id] = glide
            glide.flyTo(at, scope)
        }
        glides.keys.retainAll(live)
        letGo = null
    }

    val current = ghost?.takeIf { dragging != null && it.base == spec && spot != null }
    val showing = current?.takeIf { it.fits }
    val refusedHere = current?.takeIf { !it.fits && it.spot.sameAs(pointing) } != null
    val glidedTo = remember { arrayOfNulls<FlexPlan>(1) }
    val drawnNow = showing?.plan ?: plan
    SideEffect {
        if (glidedTo[0] !== drawnNow) {
            glidedTo[0] = drawnNow
            glideTo(drawnNow)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val picked = selectedId?.takeIf { id -> plan.boxes.any { it.id == id } }
    val pickedNow by rememberUpdatedState(picked)
    var barSides by remember { mutableStateOf(emptySet<FlexSide>()) }
    LaunchedEffect(spec, plan, picked, resizing) {
        if (resizing) return@LaunchedEffect
        val id = picked
        barSides = if (id == null || mode == FlexLayoutMode.FREE) emptySet()
        else withContext(Dispatchers.Default) {
            runCatching { FlexPainter.resizeBars(spec, content, assets, plan, id).map { it.side }.toSet() }.getOrDefault(emptySet())
        }
    }

    fun clearAim() {
        settling?.cancel()
        settling = null
        pointing = null
        spot = null
        ghost = null
    }

    fun startDrag(hit: FlexBlockBox, at: Offset) {
        if (veiledNow) return
        dragging = hit.id
        heldBox = hit
        selectNow(hit.id)
        finger = at
        grab = at - Offset(hit.left, hit.top)
        clearAim()
        letGo = null
        released = null
        freeAt = if (modeNow == FlexLayoutMode.FREE) TileSnapped(hit.cellLeft, hit.cellTop, hit.cellWidth, hit.cellHeight, emptyList(), emptyList()) else null
        scope.launch { lift.animateTo(if (modeNow == FlexLayoutMode.FREE) 0.3f else 1f, spring(stiffness = Spring.StiffnessMedium)) }
    }

    fun moveDrag(id: Int, at: Offset) {
        finger = at
        when (modeNow) {
            FlexLayoutMode.SPLIT -> {
                val next = dropSpot(planNow, id, at.x, at.y, FlexTileRules)
                val was = pointing
                if (if (next == null) was == null else next.sameAs(was)) return
                pointing = next
                settling?.cancel()
                val held = spot
                if (if (next == null) held == null else next.sameAs(held)) {
                    settling = null
                    return
                }
                settling = scope.launch {
                    delay(FLEX_DROP_HOVER_MS)
                    if (dragging == id) spot = next
                }
            }
            FlexLayoutMode.FREE -> {
                val box = heldBox ?: return
                freeAt = TileSnap.move(planNow, id, at.x - grab.x, at.y - grab.y, box.cellWidth, box.cellHeight, FlexTileRules)
            }
        }
    }

    fun endDrag(apply: Boolean) {
        val id = dragging ?: return
        val base = specNow
        val preview = ghost?.takeIf { it.base == base && spot != null }
        val under = if (modeNow == FlexLayoutMode.SPLIT && apply) dropSpot(planNow, id, finger.x, finger.y, FlexTileRules) else null
        val aimed = when {
            under == null -> null
            preview != null && preview.fits -> preview.spot
            else -> under
        }
        val tree = aimed?.tree
        val freed = freeAt
        letGo = id to (if (modeNow == FlexLayoutMode.FREE && freed != null) Offset(freed.x, freed.y) else finger - grab)
        released = id
        dragging = null
        heldBox = null
        freeAt = null
        clearAim()
        when {
            !apply -> glideTo(planNow)
            modeNow == FlexLayoutMode.FREE -> if (freed != null) freeBoxNow(id, freed.x, freed.y, freed.w, freed.h, false) else glideTo(planNow)
            aimed == null || tree == null -> glideTo(planNow)
            else -> {
                val worked = preview?.takeIf { it.spot.sameAs(aimed) }
                val card = worked?.card ?: FlexPainter.withTree(base, tree)
                val fits = worked?.fits ?: runCatching { FlexPainter.holdsAsMuch(base, card, contentNow, assetsNow) }.getOrDefault(false)
                if (fits) {
                    cardNow(card)
                } else {
                    glideTo(planNow)
                    if (worked == null) Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                }
            }
        }
        // The tile settles as it travels: it shrinks back to its size and loses its shadow on the way to its cell.
        scope.launch { lift.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) }
    }

    val gestures = Modifier
        .pointerInput(Unit) {
            detectTapGestures { p ->
                val k = planNow.width / size.width.toFloat()
                selectNow(planNow.hit(p.x * k, p.y * k)?.id)
            }
        }
        .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    val k = planNow.width / size.width.toFloat()
                    val at = Offset(p.x * k, p.y * k)
                    planNow.hit(at.x, at.y)?.let { startDrag(it, at) }
                },
                onDrag = { change, _ ->
                    val id = dragging
                    if (id != null) {
                        change.consume()
                        val k = planNow.width / size.width.toFloat()
                        moveDrag(id, Offset(change.position.x * k, change.position.y * k))
                    }
                },
                onDragEnd = { endDrag(true) },
                onDragCancel = { endDrag(false) }
            )
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val id = pickedNow ?: return@awaitEachGesture
                if (veiledNow) return@awaitEachGesture
                val k = size.width / planNow.width
                val reach = BAR_REACH.toPx() / k
                val edge = planNow.edgesOf(id).filter { it.side in barSides }.minByOrNull { it.distance(down.position.x / k, down.position.y / k) }
                    ?.takeIf { it.distance(down.position.x / k, down.position.y / k) <= reach }
                if (edge != null && modeNow != FlexLayoutMode.FREE) {
                    down.consume()
                    val border = edge.divider
                    val tree = planNow.tree
                    val start = specNow
                    val keep = FlexPainter.keeper(start, contentNow, assetsNow)
                    val probes = HashMap<Int, Boolean>()
                    fun fits(t: Int): Boolean = probes.getOrPut(t) {
                        runCatching { keep.holds(start.copy(layout = TileTree.resized(tree, border, t.toFloat(), FlexTileRules))) }.getOrDefault(false)
                    }
                    var travelled = 0f
                    var placedAt = 0
                    resizing = true
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            val step = change.position - change.previousPosition
                            travelled += (if (border.vertical) step.y else step.x) / k
                            var to = travelled.roundToInt()
                            if (!fits(to)) {
                                var good = placedAt
                                var bad = to
                                while (abs(bad - good) > 1) {
                                    val mid = (good + bad) / 2
                                    if (fits(mid)) good = mid else bad = mid
                                }
                                to = good
                            }
                            if (to != placedAt) {
                                placedAt = to
                                resizeNow(TileTree.resized(tree, border, to.toFloat(), FlexTileRules))
                            }
                        }
                    } finally {
                        resizing = false
                    }
                    return@awaitEachGesture
                }
                val box = planNow.box(id) ?: return@awaitEachGesture
                val inset = HANDLE_INSET.toPx()
                val corner = Offset((box.left + box.width) * k - inset, (box.top + box.height) * k - inset)
                val onCorner = (down.position - corner).getDistance() <= HANDLE_REACH.toPx()
                if (modeNow == FlexLayoutMode.FREE) {
                    if (onCorner) {
                        down.consume()
                        var w = box.cellWidth
                        var h = box.cellHeight
                        val limits = FlexPainter.boxLimits(specNow, contentNow, assetsNow, id)
                        resizing = true
                        try {
                            drag(down.id) { change ->
                                change.consume()
                                val step = (change.position - change.previousPosition) / k
                                w += step.x
                                h += step.y
                                val s2 = TileSnap.resize(planNow, id, box.cellLeft, box.cellTop, w, h, FlexPainter.FREE_MIN, FlexTileRules)
                                val (cw, ch) = limits?.clamp(s2.w, s2.h) ?: (s2.w to s2.h)
                                freeAt = TileSnapped(s2.x, s2.y, cw, ch, if (cw == s2.w) s2.guidesX else emptyList(), if (ch == s2.h) s2.guidesY else emptyList())
                                freeBoxNow(id, s2.x, s2.y, cw, ch, true)
                            }
                        } finally {
                            resizing = false
                            freeAt = null
                        }
                        return@awaitEachGesture
                    }
                    val at = Offset(down.position.x / k, down.position.y / k)
                    if (!box.cellContains(at.x, at.y)) return@awaitEachGesture
                    down.consume()
                    var started = false
                    var moved = Offset.Zero
                    drag(down.id) { change ->
                        change.consume()
                        moved += change.position - change.previousPosition
                        if (!started && moved.getDistance() > viewConfiguration.touchSlop) {
                            started = true
                            startDrag(box, at)
                        }
                        if (started) moveDrag(id, Offset(change.position.x / k, change.position.y / k))
                    }
                    if (started) endDrag(true)
                }
            }
        }

    // The selected card's settings take the bottom half; the poster shrinks into the top half and stays live.
    val panelId = selectedId?.takeIf { id -> spec.blocks.any { it.id == id } }
    BackHandler(enabled = panelId != null) { selectNow(null) }
    // The panel can open to the whole page (the poster gives way entirely); closing it puts it back to half for the next card.
    var full by remember(panelId != null) { mutableStateOf(false) }
    // Registered after the close handler above, so it runs first: back from the full panel goes to half, not out.
    BackHandler(enabled = panelId != null && full) { full = false }
    // The poster's share of the page is read in layout, so the animation moves no composition. The poster stays
    // composed until it has closed up completely.
    val targetShare = if (panelId == null) 1f else if (full) 0f else 0.5f
    val share = remember { Animatable(targetShare) }
    var posterOn by remember { mutableStateOf(targetShare > 0.01f) }
    // While the pull tab is held the poster's share follows the finger (0 = panel full, 0.5 = half, 1 = closed).
    var dragShare by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(targetShare) {
        if (targetShare > 0.01f) posterOn = true
        share.animateTo(targetShare, tween(PANEL_MS))
        if (targetShare <= 0.01f) posterOn = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Space.lg)
    ) {
        if (panelId == null) {
            FlexWarning(spec, plan, Modifier.padding(top = Space.xs))
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val areaPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val flingPx = with(LocalDensity.current) { 800.dp.toPx() }

            /**
             * The pull tab was let go at [dragShare] with [velocity] (px/s, down positive): a fling goes one step in its
             * direction, otherwise the nearest of full and half wins, and pulling well past half closes the settings.
             */
            fun settlePanel(velocity: Float) {
                val f = dragShare ?: return
                val fling = flingPx
                val target = when {
                    velocity > fling -> if (f < 0.5f) 0.5f else 1f
                    velocity < -fling -> if (f > 0.5f) 0.5f else 0f
                    f > 0.75f -> 1f
                    f < 0.25f -> 0f
                    else -> 0.5f
                }
                scope.launch {
                    share.snapTo(f)
                    dragShare = null
                    when (target) {
                        1f -> {
                            full = false
                            selectNow(null)
                        }
                        0f -> if (!full) full = true else {
                            share.animateTo(0f, tween(PANEL_MS))
                            posterOn = false
                        }
                        else -> if (full) full = false else share.animateTo(0.5f, tween(PANEL_MS))
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Not composed while the panel is full (no poster to draw or touch, and a box of no height to avoid).
                if (posterOn || targetShare > 0.01f || dragShare != null) BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val h = (constraints.maxHeight * (dragShare ?: share.value)).roundToInt().coerceIn(0, constraints.maxHeight)
                            val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        }
                        // A tap beside the poster (the poster itself takes its own taps) closes the card's settings.
                        .pointerInput(Unit) { detectTapGestures { selectNow(null) } }
                ) {
                    val cardHeight = maxHeight
                    FlexPinchBox(enabled = panelId == null, modifier = Modifier.fillMaxSize()) {
                        FlexPreview(
                            spec = showing?.card ?: spec,
                            content = content,
                            assets = assets,
                            plan = drawnNow,
                            boxHeight = cardHeight,
                            modifier = Modifier.fillMaxWidth(),
                            canvasModifier = gestures,
                            veiled = veiled,
                            instantShape = resizing,
                            foreground = { k ->
                                // A "+" in the middle of every empty photo card opens the picture picker at once.
                                if (onPickPhoto != null && dragging == null && !resizing && !veiled) {
                                    val half = 24.dp
                                    for (box in plan.boxes) {
                                        val own = spec.blocks.firstOrNull { it.id == box.id }
                                        if (own == null || !own.isEmptyPhoto()) continue
                                        key(box.id) {
                                            FilledTonalIconButton(
                                                onClick = { onPickPhoto(box.id) },
                                                modifier = Modifier
                                                    .offset {
                                                        IntOffset(
                                                            ((box.left + box.width / 2f) * k - half.toPx()).roundToInt(),
                                                            ((box.top + box.height / 2f) * k - half.toPx()).roundToInt()
                                                        )
                                                    }
                                                    .size(half * 2)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "Add a picture")
                                            }
                                        }
                                    }
                                }
                            },
                            poses = {
                                val free = freeAt
                                val rid = released
                                // A tile just let go is still held, over the others, until it has arrived and settled.
                                val id = dragging ?: rid?.takeIf { lift.value > 0.005f || glides[it]?.moving == true }
                                val dropping = dragging == null
                                var moved: HashMap<Int, FlexPose>? = null
                                for (b in drawnNow.boxes) {
                                    if (dropping && b.id == id) continue
                                    val g = glides[b.id] ?: continue
                                    val dx = g.x.value - b.left
                                    val dy = g.y.value - b.top
                                    if (abs(dx) > 0.01f || abs(dy) > 0.01f) {
                                        val into = moved ?: HashMap<Int, FlexPose>()
                                        into[b.id] = FlexPose(dx, dy)
                                        moved = into
                                    }
                                }
                                val offsets: Map<Int, FlexPose> = moved ?: emptyMap()
                                val flying = if (dropping && id != null) glides[id] else null
                                val hx = when {
                                    flying != null -> flying.x.value
                                    mode == FlexLayoutMode.FREE && free != null -> free.x
                                    else -> finger.x - grab.x
                                }
                                val hy = when {
                                    flying != null -> flying.y.value
                                    mode == FlexLayoutMode.FREE && free != null -> free.y
                                    else -> finger.y - grab.y
                                }
                                when {
                                    id != null -> FlexPoses(
                                        offsets, id, hx, hy, lift.value,
                                        heldBox = if (dropping) null else heldBox,
                                        landing = when {
                                            !dropping -> if (showing != null) FLEX_LANDING_ALPHA else 0f
                                            mode == FlexLayoutMode.SPLIT -> FLEX_LANDING_ALPHA * lift.value.coerceIn(0f, 1f)
                                            else -> 0f
                                        }
                                    )
                                    offsets.isNotEmpty() -> FlexPoses(offsets)
                                    else -> null
                                }
                            },
                            overlay = { k ->
                                val radius = CornerRadius(10.dp.toPx())
                                val held = dragging?.let { id -> plan.box(id) }
                                val landing = showing?.plan?.box(dragging ?: -1)
                                freeAt?.let { f ->
                                    val guide = Color(0xFFFF4FA3)
                                    for (gx in f.guidesX) drawLine(guide, Offset(gx * k, 0f), Offset(gx * k, size.height), strokeWidth = 1.5.dp.toPx())
                                    for (gy in f.guidesY) drawLine(guide, Offset(0f, gy * k), Offset(size.width, gy * k), strokeWidth = 1.5.dp.toPx())
                                }
                                if (held != null && mode == FlexLayoutMode.SPLIT) {
                                    val aimed = pointing
                                    when {
                                        landing != null -> outlineArea(
                                            floatArrayOf(landing.cellLeft, landing.cellTop, landing.cellWidth, landing.cellHeight), k, primary, 0.14f, radius
                                        )
                                        else -> {
                                            drawRoundRect(
                                                primary.copy(alpha = 0.7f),
                                                topLeft = Offset(held.left * k, held.top * k),
                                                size = Size(held.width * k, held.height * k),
                                                cornerRadius = radius,
                                                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                                            )
                                            if (aimed != null) dropIndicator(aimed, k, if (refusedHere) NO_ROOM_RED else primary, radius)
                                        }
                                    }
                                }
                                val sel = if (held == null) picked?.let { plan.box(it) } else null
                                if (sel != null) {
                                    drawRoundRect(
                                        primary,
                                        topLeft = Offset(sel.left * k, sel.top * k),
                                        size = Size(sel.width * k, sel.height * k),
                                        cornerRadius = radius,
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                    if (mode != FlexLayoutMode.FREE) {
                                        val thin = 4.dp.toPx()
                                        val grip = Size(8.dp.toPx(), 32.dp.toPx())
                                        val inset = 12.dp.toPx()
                                        for (e in plan.edgesOf(sel.id).filter { it.side in barSides }) {
                                            val across = e.side == FlexSide.TOP || e.side == FlexSide.BOTTOM
                                            val a = Offset(e.x0 * k, e.y0 * k)
                                            val b = Offset(e.x1 * k, e.y1 * k)
                                            val s0 = if (across) a.copy(x = min(a.x + inset, (a.x + b.x) / 2f)) else a.copy(y = min(a.y + inset, (a.y + b.y) / 2f))
                                            val s1 = if (across) b.copy(x = max(b.x - inset, (a.x + b.x) / 2f)) else b.copy(y = max(b.y - inset, (a.y + b.y) / 2f))
                                            drawLine(primary.copy(alpha = 0.55f), s0, s1, strokeWidth = thin, cap = StrokeCap.Round)
                                            val g = if (across) Size(grip.height, grip.width) else grip
                                            val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                                            val at = Offset(mid.x - g.width / 2f, mid.y - g.height / 2f)
                                            val corner = CornerRadius(min(g.width, g.height) / 2f)
                                            drawRoundRect(primary, topLeft = at, size = g, cornerRadius = corner)
                                            drawRoundRect(Color.White, topLeft = at, size = g, cornerRadius = corner, style = Stroke(width = 1.5.dp.toPx()))
                                        }
                                    } else {
                                        val corner = Offset((sel.left + sel.width) * k - HANDLE_INSET.toPx(), (sel.top + sel.height) * k - HANDLE_INSET.toPx())
                                        drawCircle(primary, radius = 11.dp.toPx(), center = corner)
                                        drawCircle(Color.White, radius = 4.dp.toPx(), center = corner)
                                    }
                                }
                            }
                        )
                    }
                    val history = listOf(
                        FlexMenuAction(Icons.AutoMirrored.Filled.Undo, "Undo", canUndo) { onUndo() },
                        FlexMenuAction(Icons.AutoMirrored.Filled.Redo, "Redo", canRedo) { onRedo() }
                    )
                    val tools = when (mode) {
                        FlexLayoutMode.SPLIT -> listOf(
                            FlexMenuAction(Icons.Default.AutoFixHigh, if (aligning) "Fitting…" else "Best fit", !aligning) { onAutoAlign() }
                        )
                        FlexLayoutMode.FREE -> listOf(
                            FlexMenuAction(Icons.AutoMirrored.Filled.ViewQuilt, "Tile it", true) { onMode(FlexLayoutMode.SPLIT) }
                        )
                    }
                    // While a card is selected the menu also has Deselect (the poster is small then; tapping beside it works too).
                    val deselect = if (picked != null) {
                        listOf(FlexMenuAction(Icons.Default.Close, "Deselect", true) { selectNow(null) })
                    } else emptyList()
                    FlexFloatingMenu(
                        actions = history + tools + deselect,
                        hidden = dragging != null,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(Space.xs)
                    )
                }

                val block = panelId?.let { id -> spec.blocks.firstOrNull { it.id == id } }
                if (block != null) {
                    key(block.id) {
                        val position = plan.boxes.indexOfFirst { it.id == block.id } + 1
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            // The pull tab: the panel follows the finger, then settles on full, half, or closed (pulled
                            // well down). Only the tab drags, so the header and settings keep plain taps and scrolling.
                            val pull = rememberDraggableState { dy ->
                                val from = dragShare ?: share.value
                                dragShare = (from + dy / areaPx).coerceIn(0f, 1f)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .draggable(
                                        state = pull,
                                        orientation = Orientation.Vertical,
                                        startDragImmediately = true,
                                        onDragStarted = {
                                            posterOn = true
                                            dragShare = share.value
                                        },
                                        onDragStopped = { velocity -> settlePanel(velocity) }
                                    )
                                    .semantics { contentDescription = "Pull to resize the settings; pull down to close them" },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (mode == FlexLayoutMode.FREE && position > 0) "${block.type.label} · layer $position of ${plan.boxes.size}"
                                    else block.type.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = Space.xs)
                                )
                                if (mode == FlexLayoutMode.FREE && position > 0) {
                                    IconButton(onClick = { onLayer(block.id, false) }, enabled = position > 1) {
                                        Icon(Icons.Default.FlipToBack, contentDescription = "Send to back")
                                    }
                                    IconButton(onClick = { onLayer(block.id, true) }, enabled = position < plan.boxes.size) {
                                        Icon(Icons.Default.FlipToFront, contentDescription = "Bring to front")
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                PlacementButtons(
                                    spec = spec,
                                    content = content,
                                    assets = assets,
                                    plan = plan,
                                    id = block.id,
                                    barSides = barSides,
                                    onFreeBox = onFreeBox,
                                    onResizeLayout = onResizeLayout
                                )
                                panel(block.id)
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(bottom))
    }
}

/**
 * The buttons that do what dragging on the poster does, for the selected card [id]: in a free poster Left / Up / Down /
 * Right and Smaller / Bigger (the card's box), in a tiled one Wider / Narrower / Taller / Shorter (the bars on the card's
 * edges). A resize that would not fit the content says so, as the drag does. Each press is one small step.
 */
@Composable
private fun PlacementButtons(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    id: Int,
    barSides: Set<FlexSide>,
    onFreeBox: (id: Int, x: Float, y: Float, w: Float, h: Float, continuous: Boolean) -> Unit,
    onResizeLayout: (TileNode?) -> Unit
) {
    val context = LocalContext.current
    val box = plan.box(id) ?: return
    val step = plan.width * 0.03f
    Column(modifier = Modifier.padding(bottom = Space.md)) {
        if (spec.style.layoutMode == FlexLayoutMode.FREE) {
            fun moveBy(dx: Float, dy: Float) {
                val x = (box.cellLeft + dx).coerceIn(0f, (plan.width - box.cellWidth).coerceAtLeast(0f))
                val y = (box.cellTop + dy).coerceIn(0f, (plan.height - box.cellHeight).coerceAtLeast(0f))
                onFreeBox(id, x, y, box.cellWidth, box.cellHeight, false)
            }
            fun scaleBy(f: Float) {
                val limits = FlexPainter.boxLimits(spec, content, assets, id)
                val want = (box.cellWidth * f) to (box.cellHeight * f)
                val (w, h) = limits?.clamp(want.first, want.second) ?: want
                val x = box.cellLeft.coerceAtMost((plan.width - w).coerceAtLeast(0f))
                val y = box.cellTop.coerceAtMost((plan.height - h).coerceAtLeast(0f))
                onFreeBox(id, x, y, w, h, false)
            }
            Text("Move and resize without dragging", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { moveBy(-step, 0f) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move left") }
                IconButton(onClick = { moveBy(0f, -step) }) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up") }
                IconButton(onClick = { moveBy(0f, step) }) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move down") }
                IconButton(onClick = { moveBy(step, 0f) }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move right") }
                Spacer(modifier = Modifier.width(Space.md))
                IconButton(onClick = { scaleBy(0.92f) }) { Icon(Icons.Default.Remove, contentDescription = "Smaller") }
                IconButton(onClick = { scaleBy(1.08f) }) { Icon(Icons.Default.Add, contentDescription = "Bigger") }
            }
        } else {
            val edges = plan.edgesOf(id).filter { it.side in barSides }
            fun resizeBy(wide: Boolean, grow: Boolean) {
                val edge = (if (wide) edges.firstOrNull { it.side == FlexSide.RIGHT } ?: edges.firstOrNull { it.side == FlexSide.LEFT }
                else edges.firstOrNull { it.side == FlexSide.BOTTOM } ?: edges.firstOrNull { it.side == FlexSide.TOP }) ?: return
                // The right and bottom edges grow the card when they move out; the left and top ones when they move in.
                val outward = edge.side == FlexSide.RIGHT || edge.side == FlexSide.BOTTOM
                val t = if (grow == outward) step else -step
                val tree = TileTree.resized(plan.tree, edge.divider, t, FlexTileRules)
                val fits = runCatching { FlexPainter.keeper(spec, content, assets).holds(spec.copy(layout = tree)) }.getOrDefault(false)
                if (fits) onResizeLayout(tree) else Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
            }
            val canWide = edges.any { it.side == FlexSide.RIGHT || it.side == FlexSide.LEFT }
            val canTall = edges.any { it.side == FlexSide.BOTTOM || it.side == FlexSide.TOP }
            Text("Resize the card without dragging", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { resizeBy(wide = true, grow = true) }, enabled = canWide) { Text("Wider", maxLines = 1) }
                OutlinedButton(onClick = { resizeBy(wide = true, grow = false) }, enabled = canWide) { Text("Narrower", maxLines = 1) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { resizeBy(wide = false, grow = true) }, enabled = canTall) { Text("Taller", maxLines = 1) }
                OutlinedButton(onClick = { resizeBy(wide = false, grow = false) }, enabled = canTall) { Text("Shorter", maxLines = 1) }
            }
            if (!canWide && !canTall) {
                Text(
                    "This card has no edge to move: it fills the poster, or its neighbours are as small as they can go.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** How long the poster takes to move between the whole page and the top half. */
private const val PANEL_MS = 220

internal fun DrawScope.outlineArea(r: FloatArray, k: Float, color: Color, fill: Float, radius: CornerRadius, width: Dp = 2.5.dp) {
    val at = Offset(r[0] * k, r[1] * k)
    val extent = Size(r[2] * k, r[3] * k)
    if (fill > 0f) drawRoundRect(color.copy(alpha = fill), topLeft = at, size = extent, cornerRadius = radius)
    drawRoundRect(color, topLeft = at, size = extent, cornerRadius = radius, style = Stroke(width = width.toPx()))
}

internal fun DrawScope.dropIndicator(s: DropSpot, k: Float, color: Color, radius: CornerRadius) {
    when (s.kind) {
        DropKind.GAP, DropKind.EDGE -> {
            if (s.spans) outlineArea(s.region, k, color, 0.08f, radius, 1.5.dp)
            val r = s.bar
            val thick = DROP_BAR.toPx()
            val across = r[2] >= r[3]
            val cx = (r[0] + r[2] / 2f) * k
            val cy = (r[1] + r[3] / 2f) * k
            val extent = if (across) Size(r[2] * k, thick) else Size(thick, r[3] * k)
            drawRoundRect(color, topLeft = Offset(cx - extent.width / 2f, cy - extent.height / 2f), size = extent, cornerRadius = CornerRadius(thick / 2f))
        }
        DropKind.SIDE -> outlineArea(s.bar, k, color, 0.28f, radius)
        DropKind.SWAP -> outlineArea(s.bar, k, color, 0.18f, radius)
    }
}

/**
 * One tile's place while it glides: where it is on screen ([x], [y], in card pixels) and where it is going ([goal]).
 * The goal is kept here, not read from the animations, so it is right before the coroutines that move them have run.
 */
private class FlexGlide(from: Offset) {
    val x = Animatable(from.x)
    val y = Animatable(from.y)
    var goal = from
        private set

    val moving: Boolean get() = abs(x.value - goal.x) > 0.01f || abs(y.value - goal.y) > 0.01f

    fun flyTo(target: Offset, scope: CoroutineScope) {
        if (target == goal) return
        goal = target
        scope.launch { x.animateTo(target.x, flexGlide(FLEX_GLIDE_PIXEL)) }
        scope.launch { y.animateTo(target.y, flexGlide(FLEX_GLIDE_PIXEL)) }
    }
}

private class DropGhost(val spot: DropSpot, val base: FlexSpec, val card: FlexSpec, val plan: FlexPlan, val fits: Boolean)

/** A drop aimed where it can't go (no room): Flex and the dashboard's edit mode. */
internal val NO_ROOM_RED = Color(0xFFE5484D)

private val HANDLE_REACH = 32.dp
private val HANDLE_INSET = 16.dp

private val BAR_REACH = 20.dp

private val DROP_BAR = 6.dp

/** How opaque a held tile is drawn where it will land, while the layout shows the drop. */
internal const val FLEX_LANDING_ALPHA = 0.45f

/** How long a new drop zone has to be held before the layout previews it. */
internal const val FLEX_DROP_HOVER_MS = 150L
