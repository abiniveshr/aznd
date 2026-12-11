package com.ashrdev.aznd.ui.common.share

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.tiling.DropKind
import com.ashrdev.aznd.ui.common.tiling.DropSpot
import com.ashrdev.aznd.ui.common.tiling.TileNode
import com.ashrdev.aznd.ui.common.tiling.TileTree
import com.ashrdev.aznd.ui.common.tiling.dropSpot
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The editor's poster area: the live poster (drag, resize, tap and double tap on it, the floating Best fit / Tile it button, and
 * a Duplicate / Delete pill on the selected card) and, when [sheetOpen], the sheet with the open tool's panel ([sheet]).
 * Tapping a card selects it: it gets an outline that follows its rounding; a double tap on a Title or Text card also asks for
 * its text ([onEditText]). The poster takes the top of the area and the sheet the rest; the sheet's handle is pulled to
 * make it a peek, half or the whole area ([level]; pulled down past the peek it closes, [onSheetClose]). Tapping empty
 * poster space deselects ([onSelect] with null). The space under the area (the tool strip's) belongs to the caller. With [safeZones]
 * a Story poster shows the dashed guides of where a story's own bars sit.
 * Cards on photos (Tiles / Flow only; Free places every box by hand and ignores [FlexBlock.overlay]): a card dragged over a photo
 * ([canHoldCards]) is put on it (the photo outlined, the card shown where it will lie: the third of the photo it is in sets its pin
 * and alignment, the cards above it its place among the photo's cards); holding the finger within [HOLD_SLOP] of where it settled for
 * [HOLD_TOTAL_MS] (a ring from [HOLD_START_MS], a buzz, "Out of photo") makes the photo an ordinary tile until the drag ends, and a card on
 * a photo dragged out of it (or held in it) is taken off it and dropped like any other. Just outside its photo (see [EDGE_SNAP_MIN]) the card
 * stays on it, snapped to the edge the finger is past; further out it is taken off at once, and back within reach it snaps on again.
 * A floating card ([FlexBlock.placement]) is moved like a Free box, by a touch: it snaps to the poster's edges and centre lines, other cards' edges and centres, the
 * grid and equal spacings ([FlexSnap]; guide lines and gap markers shown, a light buzz on each new snap) while the other cards are tiled again round it live
 * ([FlexPainter.plan]). A card of the tiling the finger takes further than [LENIENT_REACH] from every tile for [LENIENT_MS] floats for that drop (it wears the
 * floating badge; back near a tile it is a tile again). Over a photo a floating card goes in like any card; held still over it [HOLD_TOTAL_MS] it stays a floating card and
 * the photo is tiled round it, and held still next to the photo for [HOLD_TOTAL_MS] it goes back in ("Out of photo" / "Into photo").
 * With [readOnly] (the editor's Look page) the poster only shows: pinch zooms and one finger pans it, no tap or drag reaches a card and there is no floating button;
 * [onBusy] says while a card, a resize or the sheet's handle is being dragged (the editor's pages do not swipe then).
 */
@Composable
internal fun FlexViewPage(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    onCard: (FlexSpec) -> Unit,
    selectedId: Int?,
    onSelect: (Int?) -> Unit,
    /** True while the sheet shows something (the open tool's panel); the poster then shares the area with it. */
    sheetOpen: Boolean,
    level: FlexSheetLevel,
    onLevel: (FlexSheetLevel) -> Unit,
    /** The sheet was pulled shut. */
    onSheetClose: () -> Unit,
    /**
     * What the sheet shows, under its handle (the tool's header and panel). It is given this page's placement section for a card (its layer in a free
     * poster, the move and resize pads), which is the card's Nudge tool.
     */
    sheet: @Composable (placement: @Composable (blockId: Int) -> Unit) -> Unit,
    /** Duplicate and Delete of the pill on the selected card. */
    onDuplicate: (id: Int) -> Unit,
    onDelete: (id: Int) -> Unit,
    /** Locks or unlocks card [id] (the lock button of the selection pill; see [FlexBlock.locked]). */
    onLock: (id: Int, locked: Boolean) -> Unit = { _, _ -> },
    /** A double tap on the Title or Text card [id]: the editor selects it and opens its text. */
    onEditText: (id: Int) -> Unit,
    /** Best fit, the floating button in Tiles mode ([aligning]: it is working). */
    onAutoAlign: () -> Unit,
    aligning: Boolean,
    /** Tile it, the floating button in Free mode. */
    onMode: (FlexLayoutMode) -> Unit,
    onResizeLayout: (TileNode?) -> Unit,
    onFreeBox: (id: Int, x: Float, y: Float, w: Float, h: Float, continuous: Boolean) -> Unit,
    onLayer: (id: Int, front: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    veiled: Boolean = false,
    /** Told when the poster is being peeked at (held on an empty area), so the caller hides its strip and panel too; see [PEEK_MS]. */
    onPeek: (Boolean) -> Unit = {},
    /** Opens the choice of the empty card [blockId] (a "+" over each empty photo card, drawn as such); null shows no "+". */
    onPickPhoto: ((blockId: Int) -> Unit)? = null,
    /** Takes the empty card [blockId] off the poster (a delete button in the corner of each "+" card); null shows no delete button. */
    onRemoveEmpty: ((blockId: Int) -> Unit)? = null,
    /**
     * The Look page's preview: the poster is only shown (no selecting, dragging, pill or floating button; a pinch still zooms it, and a
     * zoomed poster pans with one finger), with the open panel's sheet under it as usual.
     */
    readOnly: Boolean = false,
    /** Says whether the poster area is in the middle of a drag (a card, a resize, or the sheet's handle), so the editor's pager does not page then. */
    onBusy: (Boolean) -> Unit = {},
    /** Draws the Story safe zone guides over a Story poster (a guide on the screen only, never in the export). */
    safeZones: Boolean = false,
    /** Landscape: the open panel opens in a column to the right of the poster (beside the vertical tool strip) instead of under it. */
    sideSheet: Boolean = false
) {
    val mode = spec.style.layoutMode
    val zonePaint = remember { flexSafeZonePaint() }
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
    var freeAt by remember { mutableStateOf<FlexSnapped?>(null) }
    // A card of the poster dragged over a photo goes on it (see [FlexOnPhoto]): the drop target is the photo, not a gap. Holding the finger
    // still for HOLD_TOTAL_MS puts the drag in "out of photo movement" (the photo is an ordinary tile) until the drag ends. A card that is
    // on a photo when picked up is also dragged against the poster as it would be off the photo ([offBase], [offPlan]), for when it leaves.
    var photoAim by remember { mutableStateOf<PhotoAim?>(null) }
    var photoGhost by remember { mutableStateOf<PhotoGhost?>(null) }
    var offBase by remember { mutableStateOf<FlexSpec?>(null) }
    var offPlan by remember { mutableStateOf<FlexPlan?>(null) }
    var outMode by remember { mutableStateOf(false) }
    var holdAnchor by remember { mutableStateOf(Offset.Zero) }
    val holdProgress = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val holdSlop = with(LocalDensity.current) { HOLD_SLOP.toPx() }
    val cardPerPx = remember { floatArrayOf(1f) }
    /** The poster as it was when a drag or a corner pull began: the lines a box snaps to are read from it, so they stay where they were while the other cards are tiled again round it. */
    val snapBase = remember { arrayOfNulls<FlexPlan>(1) }
    val dpPx = with(LocalDensity.current) { 1.dp.toPx() }
    // The photo the held card was last on (or is on, picked up): its edge snaps the card while the finger is just outside it.
    var lastHost by remember { mutableStateOf<Int?>(null) }
    // A floating card ([FlexBlock.placement]), or a card of the tiling pulled out far enough ([promoted]) to float for this drop, is moved like a Free box:
    // snapped to lines ([freeAt]) while the other cards are tiled again round it ([floatGhost]).
    var floatDrag by remember { mutableStateOf(false) }
    var promoted by remember { mutableStateOf(false) }
    var floatGhost by remember { mutableStateOf<FloatGhost?>(null) }
    // Whether the finger is far from every tile (the lenient grid), the photo a card taken out by the hold is next to (the hold back in), and the label of the last switch.
    var far by remember { mutableStateOf(false) }
    var returnHost by remember { mutableStateOf<Int?>(null) }
    var modeLabel by remember { mutableStateOf<String?>(null) }

    val planNow by rememberUpdatedState(plan)
    val specNow by rememberUpdatedState(spec)
    val contentNow by rememberUpdatedState(content)
    val assetsNow by rememberUpdatedState(assets)
    val cardNow by rememberUpdatedState(onCard)
    val resizeNow by rememberUpdatedState(onResizeLayout)
    val selectNow by rememberUpdatedState(onSelect)
    val selectedNow by rememberUpdatedState(selectedId)
    val editTextNow by rememberUpdatedState(onEditText)
    val modeNow by rememberUpdatedState(mode)
    val veiledNow by rememberUpdatedState(veiled)
    // Holding an empty part of the poster hides everything laid over it (strip, panel, pill, guides) until the finger lifts.
    var peeking by remember { mutableStateOf(false) }
    val peekNow by rememberUpdatedState(peeking)
    val peekTold by rememberUpdatedState(onPeek)
    val lockedIds = remember(spec) { spec.blocks.filter { it.locked }.map { it.id }.toSet() }
    val lockedNow by rememberUpdatedState(lockedIds)
    val freeBoxNow by rememberUpdatedState(onFreeBox)

    var ghost by remember { mutableStateOf<DropGhost?>(null) }
    LaunchedEffect(spot) {
        val aimed = spot
        val tree = aimed?.tree
        if (aimed == null || tree == null) {
            ghost = null
            return@LaunchedEffect
        }
        val sp = offBase ?: specNow
        val ct = contentNow
        val ad = assetsNow
        val held = dragging ?: return@LaunchedEffect
        val made = withContext(Dispatchers.Default) {
            runCatching {
                val next = FlexPainter.moved(sp, tree, held, ct, ad)
                val keep = FlexPainter.keeper(specNow, ct, ad)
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

    // The photo drop's preview, made the same way (on a worker, for the place the finger is in).
    LaunchedEffect(photoAim) {
        val aim = photoAim
        if (aim == null) {
            photoGhost = null
            return@LaunchedEffect
        }
        val sp = specNow
        val pl = planNow
        val ct = contentNow
        val ad = assetsNow
        val held = dragging ?: return@LaunchedEffect
        val made = withContext(Dispatchers.Default) {
            runCatching {
                val next = sp.withCardPlacedOnPhoto(held, aim.host, aim.hAlign, aim.pin, aim.slot)
                val keep = FlexPainter.keeper(sp, ct, ad)
                val p = FlexPainter.plan(next, ct, ad)
                PhotoGhost(aim, sp, next, p, keep.holds(next, p))
            }.getOrNull()
        }
        if (made != null && photoAim == aim) photoGhost = made
    }

    // While a card that was on a photo is off it (the finger is outside the photo, or the hold switched), the poster is shown without it there.
    val outShown = dragging != null && offBase != null && photoAim == null
    val dragBase = if (outShown) offBase else spec
    val current = ghost?.takeIf { dragging != null && it.base == dragBase && spot != null }
    val showing = current?.takeIf { it.fits }
    val photoCurrent = photoGhost?.takeIf { dragging != null && photoAim != null && it.aim == photoAim && it.base == spec }
    val photoShowing = photoCurrent?.takeIf { it.fits }
    val refusedHere = current?.takeIf { !it.fits && it.spot.sameAs(pointing) } != null
    val glidedTo = remember { arrayOfNulls<FlexPlan>(1) }
    val floatCurrent = floatGhost?.takeIf { dragging != null && floatDrag && photoAim == null && it.base == spec }
    val floatShowing = floatCurrent?.takeIf { it.fits }
    val aimedCard = photoShowing?.card ?: floatShowing?.card ?: showing?.card ?: offBase?.takeIf { outShown }
    val aimedPlan = photoShowing?.plan ?: floatShowing?.plan ?: showing?.plan ?: offPlan?.takeIf { outShown }
    val drawnNow = aimedPlan ?: plan
    val drawnPlanNow by rememberUpdatedState(drawnNow)
    // The photo the held card is over (its outline in the drag), and how round its corner is.
    val hostCorner = remember(spec, content, assets, plan, photoAim?.host) {
        photoAim?.host?.let { id -> plan.box(id) }?.let { box -> selectionCorner(spec, content, assets, box) } ?: 0f
    }
    SideEffect {
        if (glidedTo[0] !== drawnNow) {
            glidedTo[0] = drawnNow
            glideTo(drawnNow)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    // A card inside a Before / after container: the container's tile is the one that is laid out (its edges, its corner), the
    // card itself gets its own outline inside it.
    val insideCard = selectedId?.let { id -> spec.blocks.firstOrNull { it.id == id && it.parent != 0 } }
    val pickedTile = insideCard?.parent ?: selectedId
    val picked = pickedTile?.takeIf { id -> plan.boxes.any { it.id == id } }
    val pickedNow by rememberUpdatedState(picked)
    // A Before / after container selected (or one of its cards): the editor tags its sides "Before" / "After" on the poster (not part of
    // the poster), and outlines the cards inside it, strongly for a moment when the container is picked, so a second tap on one is found.
    val containerSel = picked?.let { id -> spec.blocks.firstOrNull { it.id == id && it.type == FlexBlockType.COMPARE && it.enabled } }
    // The labels of the container's points, oldest first (two for Before / after).
    val sideNames = containerSel?.let { c -> (c.pair ?: FlexPair()).pointLabels(c.time, spec.holdsSessions(c.id)) } ?: listOf(FlexPair().beforeLabel, FlexPair().afterLabel)
    // A card picked on the poster gets its outline with a short grow (the stroke thickens and fades in) instead of popping.
    val outlineGrow = remember { Animatable(1f) }
    LaunchedEffect(picked) {
        if (picked != null) {
            outlineGrow.snapTo(0f)
            outlineGrow.animateTo(1f, tween(FlexChrome.OUTLINE_MS))
        }
    }
    val kidHint = remember { Animatable(0f) }
    LaunchedEffect(containerSel?.id, insideCard?.id) {
        if (containerSel != null && insideCard == null) {
            kidHint.snapTo(1f)
            delay(700)
            kidHint.animateTo(0f, tween(900))
        } else {
            kidHint.snapTo(0f)
        }
    }
    val tagPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }
    // The selected tile's rounding, so the outline follows the drawn tile (worked out when the poster changes, not on every frame).
    val pickedCorner = remember(spec, content, assets, plan, picked) {
        picked?.let { id -> plan.box(id) }?.let { box -> selectionCorner(spec, content, assets, box) } ?: 0f
    }
    val heldCorner = remember(spec, content, assets, plan, dragging) {
        dragging?.let { id -> plan.box(id) }?.let { box -> selectionCorner(spec, content, assets, box) } ?: 0f
    }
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
        if (veiledNow || peekNow) return
        dragging = hit.id
        heldBox = hit
        snapBase[0] = planNow
        selectNow(hit.id)
        finger = at
        grab = at - Offset(hit.left, hit.top)
        clearAim()
        letGo = null
        released = null
        outMode = false
        photoAim = null
        photoGhost = null
        offBase = null
        offPlan = null
        lastHost = null
        floatDrag = false
        promoted = false
        floatGhost = null
        far = false
        returnHost = null
        modeLabel = null
        // A card that is on a photo: where it would be off the photo is worked out now, for when it is dragged out.
        val own = specNow.blocks.firstOrNull { it.id == hit.id }
        if (modeNow == FlexLayoutMode.SPLIT && own != null && own.floats) {
            // A floating card is moved like a Free box. Picked up over a photo it stays out of it (no jump in): holding next to the photo goes in.
            floatDrag = true
            val over = planNow.boxes.firstOrNull { b -> b.id != hit.id && b.onPhoto < 0 && b.contains(at.x, at.y) && specNow.blocks.any { it.id == b.id && it.canHoldCards() } }
            if (over != null) {
                outMode = true
                lastHost = over.id
            }
        }
        if (modeNow == FlexLayoutMode.SPLIT && own != null && own.overlay && own.canLieOnPhoto()) {
            val off = specNow.withCardOnPhoto(hit.id, null)
            val offLaid = if (off == specNow) null else runCatching { FlexPainter.plan(off, contentNow, assetsNow) }.getOrNull()
            if (offLaid != null) {
                lastHost = specNow.photoBefore(hit.id)?.id
                offBase = off
                offPlan = offLaid
            }
        }
        val freeLike = modeNow == FlexLayoutMode.FREE || floatDrag
        freeAt = if (freeLike) FlexSnapped(hit.cellLeft, hit.cellTop, hit.cellWidth, hit.cellHeight) else null
        scope.launch { lift.animateTo(if (freeLike) 0.3f else 1f, spring(stiffness = Spring.StiffnessMedium)) }
    }

    /**
     * Where a card dropped at [at] would sit on a photo: the photo, the thirds of it and the place among its cards; null when there is none.
     * The finger over a photo is on it. Just outside the photo the card was on ([lastHost]) it stays on it, snapped to the edge the finger
     * is past (within [EDGE_SNAP_MIN] / [EDGE_SNAP_SHARE] of the tile, [EDGE_SNAP_HYSTERESIS] more while it is already snapped); further out it is off.
     */
    fun photoAimAt(id: Int, at: Offset): PhotoAim? {
        if (modeNow != FlexLayoutMode.SPLIT || outMode) return null
        specNow.blocks.firstOrNull { it.id == id }?.takeIf { it.canLieOnPhoto() } ?: return null
        fun holds(box: FlexBlockBox) = box.onPhoto < 0 && specNow.blocks.any { it.id == box.id && it.canHoldCards() }
        val inside = planNow.boxes.firstOrNull { box -> holds(box) && box.contains(at.x, at.y) }
        val near = lastHost?.let { h -> planNow.box(h)?.takeIf { holds(it) } }
        val host = inside ?: near?.takeIf { box ->
            val reach = max(EDGE_SNAP_MIN.value * dpPx * cardPerPx[0], EDGE_SNAP_SHARE * min(box.width, box.height)) +
                (if (photoAim != null) EDGE_SNAP_HYSTERESIS.value * dpPx * cardPerPx[0] else 0f)
            val dx = max(max(box.left - at.x, at.x - (box.left + box.width)), 0f)
            val dy = max(max(box.top - at.y, at.y - (box.top + box.height)), 0f)
            max(dx, dy) <= reach
        } ?: return null
        val rx = (at.x - host.left) / host.width
        val ry = (at.y - host.top) / host.height
        val fy = ry.coerceIn(0f, 1f)
        val slot = specNow.cardsOnPhoto(host.id).filter { it.id != id }.count { other ->
            planNow.box(other.id)?.let { it.top + it.height / 2f < host.top + fy * host.height } == true
        }
        return PhotoAim(
            host = host.id,
            // Past an edge the card sits on that edge; along the other axis the thirds of the finger's place on the photo decide.
            hAlign = if (rx < THIRD) FlexAlign.START else if (rx < 2f * THIRD) FlexAlign.CENTER else FlexAlign.END,
            pin = if (ry < THIRD) FlexPin.TOP else if (ry < 2f * THIRD) FlexPin.MIDDLE else FlexPin.BOTTOM,
            slot = slot
        )
    }

    /** The distance (card pixels) from [at] to the nearest tile of the poster as it would be without the held card (0 over a tile). */
    fun awayFromTiles(id: Int, at: Offset): Float {
        val cells = (if (offBase != null) offPlan ?: planNow else planNow).boxes.filter { it.id != id && it.onPhoto < 0 }
        if (cells.isEmpty()) return 0f
        return cells.minOf { b ->
            val dx = max(max(b.cellLeft - at.x, at.x - (b.cellLeft + b.cellWidth)), 0f)
            val dy = max(max(b.cellTop - at.y, at.y - (b.cellTop + b.cellHeight)), 0f)
            hypot(dx, dy)
        }
    }

    /** The host photo (in the layout as drawn now) that [at] is next to: outside its tile, within the edge reach (see [EDGE_SNAP_MIN]) of the photo the card was last on. */
    fun photoNear(at: Offset): Int? {
        val host = lastHost?.let { drawnPlanNow.box(it) }?.takeIf { b -> b.onPhoto < 0 && specNow.blocks.any { it.id == b.id && it.canHoldCards() } } ?: return null
        val reach = max(EDGE_SNAP_MIN.value * dpPx * cardPerPx[0], EDGE_SNAP_SHARE * min(host.width, host.height))
        val dx = max(max(host.left - at.x, at.x - (host.left + host.width)), 0f)
        val dy = max(max(host.top - at.y, at.y - (host.top + host.height)), 0f)
        return host.id.takeIf { !host.contains(at.x, at.y) && max(dx, dy) <= reach }
    }

    /** A floating card ([floatDrag]) dragged to [at]: its box follows the finger, snapped to the poster's lines (see [FlexSnap]). */
    fun moveFloat(id: Int, at: Offset) {
        val box = heldBox ?: return
        val w = freeAt?.w ?: box.cellWidth
        val h = freeAt?.h ?: box.cellHeight
        val x = (at.x - grab.x).coerceIn(0f, max(0f, planNow.width - w))
        val y = (at.y - grab.y).coerceIn(0f, max(0f, planNow.height - h))
        val next = FlexSnap.move(snapBase[0] ?: planNow, id, x, y, w, h, FlexPainter.gridColumns(specNow.style), FlexSnap.ENGAGE * dpPx * cardPerPx[0], FlexSnap.RELEASE * dpPx * cardPerPx[0], freeAt)
        if (next.newSnapSince(freeAt)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        freeAt = next
    }

    fun moveDrag(id: Int, at: Offset) {
        finger = at
        if (modeNow == FlexLayoutMode.SPLIT) {
            val onto = photoAimAt(id, at)
            // The hold timer starts afresh where the finger settles: it is moved on when the finger goes further than the slop from it.
            val moved = (at - holdAnchor).getDistance() > holdSlop * cardPerPx[0]
            val near = if (onto == null && outMode) photoNear(at) else null
            if (onto != null && (onto.host != photoAim?.host || moved)) holdAnchor = at
            if (near != null && (near != returnHost || moved)) holdAnchor = at
            if (near != returnHost) returnHost = near
            if (onto != null) {
                lastHost = onto.host
                if (photoAim == null) {
                    clearAim()
                    floatGhost = null
                }
                if (onto != photoAim) photoAim = onto
                if (far) far = false
                return
            }
            if (photoAim != null) {
                photoAim = null
                photoGhost = null
            }
            // The lenient grid: far from every tile, a card of the tiling floats for this drop; back near a tile it is a tile again.
            val away = awayFromTiles(id, at)
            if (!floatDrag || promoted) {
                val reach = LENIENT_REACH.value * dpPx * cardPerPx[0]
                val nowFar = if (far) away > reach - FlexSnap.ENGAGE * dpPx * cardPerPx[0] else away > reach
                if (nowFar != far) far = nowFar
                if (promoted && !nowFar) {
                    // Back on a normal drop zone: it stays in the layout.
                    floatDrag = false
                    promoted = false
                    floatGhost = null
                    freeAt = null
                    scope.launch { lift.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                }
            }
            if (floatDrag) {
                moveFloat(id, at)
                return
            }
        }
        when (modeNow) {
            FlexLayoutMode.SPLIT -> {
                val next = dropSpot(if (offBase != null) offPlan ?: planNow else planNow, id, at.x, at.y, FlexTileRules)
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
            FlexLayoutMode.FREE -> moveFloat(id, at)
        }
    }

    fun endDrag(apply: Boolean) {
        snapBase[0] = null
        val id = dragging ?: return
        val floated = floatDrag
        val onto = if (apply) photoAimAt(id, finger) else null
        val base = specNow
        // A card that was on a photo is dropped as the poster is without it there (unless it goes on a photo).
        val loose = offBase ?: specNow
        val preview = ghost?.takeIf { it.base == loose && spot != null }
        val laidOn = photoGhost?.takeIf { it.aim == onto && it.base == specNow }
        val under = if (modeNow == FlexLayoutMode.SPLIT && apply && onto == null) {
            dropSpot(if (offBase != null) offPlan ?: planNow else planNow, id, finger.x, finger.y, FlexTileRules)
        } else null
        val aimed = when {
            under == null -> null
            preview != null && preview.fits -> preview.spot
            else -> under
        }
        val tree = aimed?.tree
        val freed = freeAt
        letGo = id to (if ((modeNow == FlexLayoutMode.FREE || floated) && freed != null) Offset(freed.x, freed.y) else finger - grab)
        released = id
        dragging = null
        heldBox = null
        freeAt = null
        clearAim()
        photoAim = null
        photoGhost = null
        offBase = null
        offPlan = null
        outMode = false
        lastHost = null
        floatDrag = false
        promoted = false
        floatGhost = null
        far = false
        returnHost = null
        modeLabel = null
        when {
            !apply -> glideTo(planNow)
            onto != null -> {
                // Dropped on a photo: the card goes on it (one change), unless the poster has no room for that.
                val card = laidOn?.card ?: base.withCardPlacedOnPhoto(id, onto.host, onto.hAlign, onto.pin, onto.slot)
                val fits = laidOn?.fits ?: runCatching { FlexPainter.holdsAsMuch(base, card, contentNow, assetsNow) }.getOrDefault(false)
                if (fits) {
                    // Dropped where it already is: nothing changes.
                    if (card != base) cardNow(card) else glideTo(planNow)
                } else {
                    glideTo(planNow)
                    if (laidOn == null) Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                }
            }
            floated -> {
                // A floating card dropped where its box is: it floats there (one change), unless the other cards would not fit round it.
                if (freed == null) {
                    glideTo(planNow)
                } else {
                    val card = base.withFloating(id, true, null).withFloatBox(id, freed.x, freed.y, freed.w, freed.h)
                    val worked = floatGhost?.takeIf { it.base == base && it.key == listOf(freed.x, freed.y, freed.w, freed.h) }
                    val fits = worked?.fits ?: runCatching { FlexPainter.holdsAsMuch(base, card, contentNow, assetsNow) }.getOrDefault(false)
                    if (fits) {
                        if (card != base) cardNow(card) else glideTo(planNow)
                    } else {
                        glideTo(planNow)
                        if (worked == null) Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            modeNow == FlexLayoutMode.FREE -> if (freed != null) freeBoxNow(id, freed.x, freed.y, freed.w, freed.h, false) else glideTo(planNow)
            aimed == null || tree == null -> glideTo(planNow)
            else -> {
                val worked = preview?.takeIf { it.spot.sameAs(aimed) }
                val card = worked?.card ?: FlexPainter.moved(loose, tree, id, contentNow, assetsNow)
                val fits = worked?.fits ?: runCatching { FlexPainter.holdsAsMuch(base, card, contentNow, assetsNow) }.getOrDefault(false)
                if (fits) {
                    // A card that is smaller than its new cell keeps its height and sits where it was dropped (see cellYOf).
                    val landed = worked?.plan ?: runCatching { FlexPainter.plan(card, contentNow, assetsNow) }.getOrNull()
                    val y = landed?.box(id)?.let { cellYOf(it, finger.y - grab.y) } ?: -1f
                    cardNow(card.copy(blocks = card.blocks.map { if (it.id == id) it.copy(cellY = y) else it }))
                } else {
                    glideTo(planNow)
                    if (worked == null) Toast.makeText(context, FLEX_NO_ROOM, Toast.LENGTH_SHORT).show()
                }
            }
        }
        // The tile settles as it travels: it shrinks back to its size and loses its shadow on the way to its cell.
        scope.launch { lift.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) }
    }

    /** A card of the tiling that the finger has taken far from every tile floats for this drop (the lenient grid), and shows the floating badge. */
    fun promote(id: Int) {
        val box = heldBox ?: return
        floatDrag = true
        promoted = true
        clearAim()
        freeAt = FlexSnapped(box.cellLeft, box.cellTop, box.cellWidth, box.cellHeight)
        moveFloat(id, finger)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { lift.animateTo(0.3f, spring(stiffness = Spring.StiffnessMedium)) }
    }

    LaunchedEffect(far, dragging) {
        val id = dragging ?: return@LaunchedEffect
        if (!far || floatDrag) return@LaunchedEffect
        // The same ring as the photo hold, filling over LENIENT_MS from the moment the finger is out of the tiles: the card floats when it is full.
        try {
            holdProgress.snapTo(0f)
            holdProgress.animateTo(1f, tween(LENIENT_MS.toInt(), easing = LinearEasing))
            if (dragging == id && far && !floatDrag) promote(id)
        } finally {
            withContext(NonCancellable) { holdProgress.snapTo(0f) }
        }
    }

    // The hold: the finger still (within the slop of where it settled) for HOLD_TOTAL_MS switches the drag. Over a photo it goes out of it (the
    // photo is an ordinary tile, or for a floating card the photo is tiled round it); next to the photo it was taken out of, it goes back into it.
    // The ring shows it from HOLD_START_MS on; a move past the slop ([holdAnchor] changes) starts it over.
    val holdHost = photoAim?.host ?: returnHost
    LaunchedEffect(holdHost, holdAnchor, dragging, outMode) {
        holdProgress.snapTo(0f)
        val id = dragging
        if (holdHost == null || id == null) return@LaunchedEffect
        delay(HOLD_START_MS)
        holdProgress.animateTo(1f, tween((HOLD_TOTAL_MS - HOLD_START_MS).toInt(), easing = LinearEasing))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (outMode) {
            outMode = false
            returnHost = null
            modeLabel = "Into photo"
        } else {
            outMode = true
            photoAim = null
            photoGhost = null
            modeLabel = "Out of photo"
        }
        holdProgress.snapTo(0f)
        moveDrag(id, finger)
    }
    // "Into photo" is a moment's note, "Out of photo" stays until the drag ends.
    LaunchedEffect(modeLabel) {
        if (modeLabel == "Into photo") {
            delay(MODE_LABEL_MS)
            if (modeLabel == "Into photo") modeLabel = null
        }
    }

    // A floating card's box is laid out again round, at most every FLOAT_REPLAN_MS, on a worker: the other cards visibly make way as it moves.
    val floating = floatDrag && photoAim == null && dragging != null
    LaunchedEffect(floating) {
        if (!floating) {
            floatGhost = null
            return@LaunchedEffect
        }
        var done: List<Float>? = null
        while (true) {
            val at = freeAt
            val id = dragging
            if (at != null && id != null) {
                val key = listOf(at.x, at.y, at.w, at.h)
                if (key != done) {
                    done = key
                    val sp = specNow
                    val ct = contentNow
                    val ad = assetsNow
                    val made = withContext(Dispatchers.Default) {
                        runCatching {
                            val next = sp.withFloating(id, true, null).withFloatBox(id, at.x, at.y, at.w, at.h)
                            val keep = FlexPainter.keeper(sp, ct, ad)
                            val p = FlexPainter.plan(next, ct, ad)
                            FloatGhost(key, sp, next, p, keep.holds(next, p))
                        }.getOrNull()
                    }
                    if (made != null && dragging == id) floatGhost = made
                }
            }
            delay(FLOAT_REPLAN_MS)
        }
    }

    /** The press-and-hold that peeks at the poster: on empty space only (on a card the hold picks the card up), still for [PEEK_MS]. [onCanvas]: the touch is on the poster, not beside it. */
    fun peekGesture(onCanvas: Boolean) = Modifier.pointerInput(onCanvas) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (onCanvas) {
                val k = planNow.width / size.width.toFloat()
                val under = planNow.hit(down.position.x * k, down.position.y * k, lockedNow)
                if (under != null && under.id != planNow.backdrop?.id) return@awaitEachGesture
            }
            if (veiledNow || dragging != null) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            var moved = false
            withTimeoutOrNull(PEEK_MS) {
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || ev.changes.size > 1 || (c.position - down.position).getDistance() > slop) {
                        moved = true
                        break
                    }
                }
            }
            if (moved) return@awaitEachGesture
            peeking = true
            peekTold(true)
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
            } finally {
                peeking = false
                peekTold(false)
            }
        }
    }

    val gestures = Modifier
        .pointerInput(Unit) {
            detectTapGestures(
                // A double tap on a Title or Text card goes to its text.
                onDoubleTap = { p ->
                    val k = planNow.width / size.width.toFloat()
                    val id = planNow.hit(p.x * k, p.y * k, lockedNow)?.id
                    val type = specNow.blocks.firstOrNull { it.id == id }?.type
                    if (id != null && (type == FlexBlockType.HEADER || type == FlexBlockType.TEXT)) editTextNow(id)
                }
            ) { p ->
                val k = planNow.width / size.width.toFloat()
                val x = p.x * k
                val y = p.y * k
                selectNow(tapTarget(planNow, specNow, selectedNow, planNow.hit(x, y, lockedNow)?.id, x, y))
            }
        }
        .pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    val k = planNow.width / size.width.toFloat()
                    val at = Offset(p.x * k, p.y * k)
                    cardPerPx[0] = k
                    planNow.hit(at.x, at.y, lockedNow)?.let {
                        startDrag(it, at)
                        // Picked up on a photo, the card is over it from the start (holding still there takes it out).
                        if (offBase != null) moveDrag(it.id, at)
                    }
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
                if (veiledNow || id in lockedNow) return@awaitEachGesture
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
                    var checkedAt = 0L
                    // Where the border goes for the finger's travel so far: the budget check (a few plans) runs at most every RESIZE_CHECK_MS, not on every touch event.
                    fun follow() {
                        var to = travelled.roundToInt()
                        if (to == placedAt) return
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
                    resizing = true
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            val step = change.position - change.previousPosition
                            travelled += (if (border.vertical) step.y else step.x) / k
                            val now = System.currentTimeMillis()
                            if (now - checkedAt >= RESIZE_CHECK_MS) {
                                checkedAt = now
                                follow()
                            }
                        }
                        follow()
                    } finally {
                        resizing = false
                    }
                    return@awaitEachGesture
                }
                val box = planNow.box(id) ?: return@awaitEachGesture
                val inset = HANDLE_INSET.toPx()
                val corner = Offset((box.left + box.width) * k - inset, (box.top + box.height) * k - inset)
                val onCorner = (down.position - corner).getDistance() <= HANDLE_REACH.toPx()
                // A Free poster's cards, and a floating card of a tiled one, are moved by a touch and resized by their corner.
                val floater = modeNow == FlexLayoutMode.SPLIT && specNow.blocks.any { it.id == id && it.floats }
                if (modeNow == FlexLayoutMode.FREE || floater) {
                    cardPerPx[0] = 1f / k
                    if (onCorner) {
                        down.consume()
                        var w = box.cellWidth
                        var h = box.cellHeight
                        val limits = FlexPainter.boxLimits(specNow, contentNow, assetsNow, id)
                        resizing = true
                        snapBase[0] = planNow
                        try {
                            drag(down.id) { change ->
                                change.consume()
                                val step = (change.position - change.previousPosition) / k
                                w += step.x
                                h += step.y
                                val s2 = FlexSnap.resize(
                                    snapBase[0] ?: planNow, id, box.cellLeft, box.cellTop, w, h, FlexPainter.FREE_MIN, FlexPainter.gridColumns(specNow.style),
                                    FlexSnap.ENGAGE * dpPx * cardPerPx[0], FlexSnap.RELEASE * dpPx * cardPerPx[0], freeAt
                                )
                                val (cw, ch) = limits?.clamp(s2.w, s2.h) ?: (s2.w to s2.h)
                                if (s2.newSnapSince(freeAt)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                freeAt = FlexSnapped(s2.x, s2.y, cw, ch, if (cw == s2.w) s2.guidesX else emptyList(), if (ch == s2.h) s2.guidesY else emptyList(), s2.gaps, s2.lockX, s2.lockY)
                                freeBoxNow(id, s2.x, s2.y, cw, ch, true)
                            }
                        } finally {
                            resizing = false
                            freeAt = null
                            snapBase[0] = null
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

    // The poster's share of the area is read in layout, so the animation moves no composition. The poster stays
    // composed until it has closed up completely.
    val targetShare = if (!sheetOpen || sideSheet) FLEX_SHEET_CLOSED_SHARE else level.posterShare
    val share = remember { Animatable(targetShare) }
    var posterOn by remember { mutableStateOf(targetShare > 0.01f) }
    // While the sheet's handle is held the poster's share follows the finger (0 = sheet full, 1 = closed).
    var dragShare by remember { mutableStateOf<Float?>(null) }
    val busyNow by rememberUpdatedState(onBusy)
    val busy = dragging != null || resizing || dragShare != null
    LaunchedEffect(busy) { busyNow(busy) }
    // The panel stays drawn (fading out as the poster takes its room back) until its closing spring has finished.
    var sheetOn by remember { mutableStateOf(sheetOpen) }
    LaunchedEffect(targetShare, sheetOpen) {
        if (targetShare > 0.01f) posterOn = true
        if (sheetOpen) sheetOn = true
        share.animateTo(targetShare, FlexChrome.panelSpring())
        if (targetShare <= 0.01f) posterOn = false
        if (!sheetOpen) sheetOn = false
    }

    // The card's placement section (layer and the move and resize pads), for the end of its Layout tab.
    val placement: @Composable (Int) -> Unit = { blockId ->
        val position = plan.boxes.indexOfFirst { it.id == blockId } + 1
        if (mode == FlexLayoutMode.FREE && position > 0) {
            // Free poster: later cards sit on top, so the card's layer is part of where it goes.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Layer $position of ${plan.boxes.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onLayer(blockId, false) }, enabled = position > 1) {
                    Icon(Icons.Default.FlipToBack, contentDescription = "Send to back")
                }
                IconButton(onClick = { onLayer(blockId, true) }, enabled = position < plan.boxes.size) {
                    Icon(Icons.Default.FlipToFront, contentDescription = "Bring to front")
                }
            }
        }
        FlexPlacementPads(
            spec = spec,
            content = content,
            assets = assets,
            plan = plan,
            id = blockId,
            barSides = barSides,
            onCard = onCard,
            onFreeBox = onFreeBox,
            onResizeLayout = onResizeLayout
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val areaPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val flingPx = with(LocalDensity.current) { 800.dp.toPx() }

        /**
         * The handle was let go at [dragShare] with [velocity] (px/s, down positive): a fling goes one step in its
         * direction (closed, peek, half, full), otherwise the nearest step wins; the lowest step closes the sheet.
         */
        fun settleSheet(velocity: Float) {
            val f = dragShare ?: return
            val steps = floatArrayOf(FLEX_SHEET_CLOSED_SHARE) + FlexSheetLevel.entries.map { it.posterShare }.toFloatArray()
            val from = if (sheetOpen) level.ordinal + 1 else 0
            var near = 0
            for (i in steps.indices) if (abs(steps[i] - f) < abs(steps[near] - f)) near = i
            val to = when {
                velocity > flingPx -> (from - 1).coerceAtLeast(0)
                velocity < -flingPx -> (from + 1).coerceAtMost(steps.lastIndex)
                else -> near
            }
            scope.launch {
                share.snapTo(f)
                dragShare = null
                if (to == 0) onSheetClose() else onLevel(FlexSheetLevel.entries[to - 1])
                share.animateTo(steps[to], FlexChrome.panelSpring())
                if (steps[to] <= 0.01f) posterOn = false
            }
        }

        Row(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (!sheetOpen) {
                FlexWarning(spec, plan, Modifier.padding(horizontal = Space.lg).padding(top = Space.xs))
            }
            // Not composed while the sheet is full (no poster to draw or touch, and a box of no height to avoid).
            if (posterOn || targetShare > 0.01f || dragShare != null) BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.lg)
                    .layout { measurable, constraints ->
                        val h = (constraints.maxHeight * (dragShare ?: share.value)).roundToInt().coerceIn(0, constraints.maxHeight)
                        val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    // A tap beside the poster (the poster itself takes its own taps) deselects.
                    .pointerInput(Unit) { detectTapGestures { selectNow(null) } }
                    .then(peekGesture(onCanvas = false))
            ) {
                val cardHeight = maxHeight
                FlexPinchBox(enabled = !sheetOpen, oneFinger = readOnly, modifier = Modifier.fillMaxSize()) {
                    FlexPreview(
                        spec = aimedCard ?: spec,
                        content = content,
                        assets = assets,
                        plan = drawnNow,
                        boxHeight = cardHeight,
                        modifier = Modifier.fillMaxWidth(),
                        canvasModifier = if (readOnly) Modifier else gestures.then(peekGesture(onCanvas = true)),
                        veiled = veiled,
                        instantShape = resizing,
                        foreground = peekFg@{ k ->
                            if (peeking) return@peekFg
                            // The hold switched the drag ("Out of photo", until the drag ends; "Into photo" for a moment): said beside the finger.
                            modeLabel?.let { text -> if (dragging != null) ModeLabel(text, x = finger.x * k, y = finger.y * k, canvasWidth = plan.width * k) }
                            // A floating card wears a small badge at its corner: while it is selected, and while a card is being dragged out of the layout (the lenient grid).
                            val floatBox = when {
                                dragging != null && floatDrag -> freeAt?.let { floatArrayOf(it.x, it.y) }
                                dragging == null && picked != null && spec.blocks.any { it.id == picked && it.floats } -> plan.box(picked)?.let { floatArrayOf(it.cellLeft, it.cellTop) }
                                else -> null
                            }
                            if (floatBox != null) FloatBadge(left = floatBox[0] * k, top = floatBox[1] * k)
                            // The equal-spacing markers carry the gap's length.
                            freeAt?.gaps?.forEach { g ->
                                val mid = (g.from + g.to) / 2f
                                GapLabel(
                                    x = (if (g.horizontal) mid else g.cross) * k, y = (if (g.horizontal) g.cross else mid) * k,
                                    text = (g.to - g.from).roundToInt().toString()
                                )
                            }
                            // A "+" in the middle of every empty photo card opens its choice at once; the delete button in its corner removes it.
                            if (onPickPhoto != null && dragging == null && !resizing && !veiled) {
                                FlexEmptyCardButtons(spec, plan, k, onPickPhoto, onRemoveEmpty)
                            }
                            // Duplicate and Delete of the selected card, in a pill just outside its top right corner.
                            val pillId = selectedId
                            val pillSpot = if (pillId != null && dragging == null && !resizing && !veiled) {
                                val own = insideCard?.let { plan.childBox(it.id) }
                                val tile = picked?.let { plan.box(it) }
                                val rect = when {
                                    own != null -> floatArrayOf(own.left, own.top, own.right, own.bottom)
                                    tile != null -> floatArrayOf(tile.left, tile.top, tile.left + tile.width, tile.top + tile.height)
                                    else -> null
                                }
                                if (rect != null) {
                                    PillSpot(
                                        pillId, rect[2] * k, rect[1] * k, rect[3] * k, plan.width * k, plan.height * k,
                                        locked = spec.blocks.firstOrNull { it.id == pillId }?.locked == true
                                    )
                                } else null
                            } else null
                            // The pill is held when the card is deselected, so it shrinks back into the card's corner instead of vanishing.
                            val spot = rememberHeld(pillSpot)
                            // A locked card the Cards list has opened wears a small lock inside its top right corner.
                            if (pillSpot != null && pillSpot.locked) LockBadge(right = pillSpot.right, top = pillSpot.top)
                            if (spot != null) {
                                SelectionPill(
                                    visible = pillSpot != null,
                                    right = spot.right, top = spot.top, bottom = spot.bottom,
                                    canvasWidth = spot.canvasWidth, canvasHeight = spot.canvasHeight,
                                    locked = spot.locked,
                                    onLock = { onLock(spot.id, !spot.locked) },
                                    onDuplicate = { onDuplicate(spot.id) },
                                    onDelete = { onDelete(spot.id) }
                                )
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
                                    (mode == FlexLayoutMode.FREE || floatDrag) && free != null -> free.x
                                    else -> finger.x - grab.x
                                }
                                val hy = when {
                                    flying != null -> flying.y.value
                                    (mode == FlexLayoutMode.FREE || floatDrag) && free != null -> free.y
                                    else -> finger.y - grab.y
                                }
                                when {
                                    id != null -> FlexPoses(
                                        offsets, id, hx, hy, lift.value,
                                        heldBox = if (dropping) null else heldBox,
                                        landing = when {
                                            !dropping -> if (!floatDrag && (showing != null || photoShowing != null)) FLEX_LANDING_ALPHA else 0f
                                            mode == FlexLayoutMode.SPLIT -> FLEX_LANDING_ALPHA * lift.value.coerceIn(0f, 1f)
                                            else -> 0f
                                        }
                                    )
                                    offsets.isNotEmpty() -> FlexPoses(offsets)
                                    else -> null
                                }
                            },
                            overlay = peekOv@{ k ->
                                if (peekNow) return@peekOv
                                if (safeZones && spec.style.aspect == FlexAspect.STORY) drawStorySafeZones(zonePaint)
                                val radius = CornerRadius(10.dp.toPx())
                                val held = dragging?.let { id -> drawnNow.box(id) ?: plan.box(id) }
                                val landing = (photoShowing?.plan ?: showing?.plan)?.box(dragging ?: -1)
                                freeAt?.let { f ->
                                    // The alignment guides: thin lines across the poster where the box sits on an edge, a centre or a grid line.
                                    val thin = 1.dp.toPx()
                                    for (gx in f.guidesX) drawLine(primary, Offset(gx * k, 0f), Offset(gx * k, size.height), strokeWidth = thin)
                                    for (gy in f.guidesY) drawLine(primary, Offset(0f, gy * k), Offset(size.width, gy * k), strokeWidth = thin)
                                    // The spacing markers: a short bar across the gap with a tick at each end.
                                    val tick = 4.dp.toPx()
                                    for (g in f.gaps) {
                                        val a = Offset((if (g.horizontal) g.from else g.cross) * k, (if (g.horizontal) g.cross else g.from) * k)
                                        val b = Offset((if (g.horizontal) g.to else g.cross) * k, (if (g.horizontal) g.cross else g.to) * k)
                                        drawLine(primary, a, b, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                        val across = if (g.horizontal) Offset(0f, tick) else Offset(tick, 0f)
                                        drawLine(primary, a - across, a + across, strokeWidth = thin)
                                        drawLine(primary, b - across, b + across, strokeWidth = thin)
                                    }
                                    // A floating card the other cards have no room round: its box is outlined red.
                                    if (floatCurrent != null && !floatCurrent.fits) {
                                        drawRoundRect(
                                            NO_ROOM_RED, topLeft = Offset(f.x * k, f.y * k), size = Size(f.w * k, f.h * k),
                                            cornerRadius = radius, style = Stroke(width = 2.dp.toPx())
                                        )
                                    }
                                }
                                if (held != null && mode == FlexLayoutMode.SPLIT && !(floatDrag && photoAim == null)) {
                                    val aimed = pointing
                                    // Over a photo: the photo is the drop target (outlined), the card shown where it will lie on it.
                                    drawnNow.box(photoAim?.host ?: -1)?.let { host ->
                                        val edge = 3.dp.toPx()
                                        drawRoundRect(
                                            if (photoCurrent != null && !photoCurrent.fits) NO_ROOM_RED else primary,
                                            topLeft = Offset(host.left * k + edge / 2f, host.top * k + edge / 2f),
                                            size = Size(host.width * k - edge, host.height * k - edge),
                                            cornerRadius = CornerRadius(hostCorner * k),
                                            style = Stroke(width = edge)
                                        )
                                    }
                                    when {
                                        landing != null -> outlineArea(
                                            floatArrayOf(landing.cellLeft, landing.cellTop, landing.cellWidth, landing.cellHeight), k, primary, 0.14f, radius
                                        )
                                        else -> {
                                            drawRoundRect(
                                                primary.copy(alpha = 0.7f),
                                                topLeft = Offset(held.left * k, held.top * k),
                                                size = Size(held.width * k, held.height * k),
                                                cornerRadius = CornerRadius(heldCorner * k),
                                                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                                            )
                                            if (aimed != null) dropIndicator(aimed, k, if (refusedHere) NO_ROOM_RED else primary, radius)
                                        }
                                    }
                                }
                                if (dragging != null && mode == FlexLayoutMode.SPLIT) {
                                    val at = Offset(finger.x * k, finger.y * k)
                                    val progress = holdProgress.value
                                    if (progress > 0f) {
                                        // The hold: a thin ring around the finger that fills up until the drag switches.
                                        val r = HOLD_RING.toPx()
                                        val box = Size(2f * r, 2f * r)
                                        val corner = Offset(at.x - r, at.y - r)
                                        // A track (light over a dark rim, so it shows on any picture) and the progress arc in the theme's accent.
                                        drawCircle(Color.Black.copy(alpha = 0.25f), radius = r, center = at, style = Stroke(width = 6.dp.toPx()))
                                        drawCircle(Color.White.copy(alpha = 0.55f), radius = r, center = at, style = Stroke(width = 4.dp.toPx()))
                                        drawArc(primary, -90f, 360f * progress, false, corner, box, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
                                    }
                                }
                                if (held == null && containerSel != null) {
                                    val kids = plan.childrenOf(containerSel.id)
                                    // The cards inside: faint outlines, strong for a moment when the container has just been picked.
                                    if (insideCard == null) {
                                        val hint = 0.25f + 0.65f * kidHint.value
                                        for (kid in kids) for (r in plan.childBoxes(kid)) {
                                            drawRoundRect(
                                                primary.copy(alpha = hint),
                                                topLeft = Offset(r.left * k, r.top * k),
                                                size = Size((r.right - r.left) * k, (r.bottom - r.top) * k),
                                                cornerRadius = CornerRadius(6.dp.toPx()),
                                                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                                            )
                                        }
                                    }
                                    // The tags: where each side begins (side by side: the equal parts of the first card; stacked: its blocks).
                                    val box = plan.box(containerSel.id)
                                    val first = kids.firstOrNull()?.let { plan.childBoxes(it) }.orEmpty()
                                    val tags: List<Pair<String, Offset>> = when {
                                        box == null -> emptyList()
                                        plan.pairLink(containerSel.id) == FlexPairLink.STACKED && first.size >= sideNames.size ->
                                            sideNames.mapIndexed { i, name -> name to Offset(first[i].left, first[i].top) }
                                        first.isNotEmpty() -> {
                                            val r = first[0]
                                            sideNames.mapIndexed { i, name -> name to Offset(r.left + (r.right - r.left) * i / sideNames.size, r.top) }
                                        }
                                        else -> sideNames.mapIndexed { i, name -> name to Offset(box.left + box.width * i / sideNames.size, box.top) }
                                    }
                                    tagPaint.textSize = 11.sp.toPx()
                                    for ((name, at) in tags) {
                                        val text = name.take(12)
                                        val w = tagPaint.measureText(text) + 12.dp.toPx()
                                        val h = 18.dp.toPx()
                                        val x0 = at.x * k + 4.dp.toPx()
                                        val y0 = at.y * k + 4.dp.toPx()
                                        drawRoundRect(primary.copy(alpha = 0.9f), Offset(x0, y0), Size(w, h), CornerRadius(h / 2f))
                                        drawContext.canvas.nativeCanvas.drawText(text, x0 + 6.dp.toPx(), y0 + h / 2f - (tagPaint.ascent() + tagPaint.descent()) / 2f, tagPaint)
                                    }
                                }
                                val sel = if (held == null) picked?.let { plan.box(it) } else null
                                val innerRect = if (held == null && insideCard != null) plan.childBox(insideCard.id) else null
                                if (sel != null && innerRect != null) {
                                    // The container is the soft outline; the card being edited is the strong one inside it.
                                    drawRoundRect(
                                        primary.copy(alpha = 0.35f),
                                        topLeft = Offset(sel.left * k, sel.top * k),
                                        size = Size(sel.width * k, sel.height * k),
                                        cornerRadius = CornerRadius(pickedCorner * k),
                                        style = Stroke(width = 1.5.dp.toPx())
                                    )
                                    val edge = 2.dp.toPx()
                                    drawRoundRect(
                                        primary,
                                        topLeft = Offset(innerRect.left * k - edge / 2f, innerRect.top * k - edge / 2f),
                                        size = Size((innerRect.right - innerRect.left) * k + edge, (innerRect.bottom - innerRect.top) * k + edge),
                                        cornerRadius = CornerRadius(6.dp.toPx()),
                                        style = Stroke(width = edge)
                                    )
                                } else if (sel != null) {
                                    // The outline sits just outside the tile, so its inner edge meets the drawn edge and its curve is the tile's.
                                    val growIn = outlineGrow.value.coerceIn(0f, 1f)
                                    val edge = 2.dp.toPx() * (0.4f + 0.6f * growIn)
                                    val grow = edge / 2f
                                    drawRoundRect(
                                        primary.copy(alpha = 0.3f + 0.7f * growIn),
                                        topLeft = Offset(sel.left * k - grow, sel.top * k - grow),
                                        size = Size(sel.width * k + edge, sel.height * k + edge),
                                        cornerRadius = CornerRadius(pickedCorner * k + grow),
                                        style = Stroke(width = edge)
                                    )
                                    if (mode != FlexLayoutMode.FREE && spec.blocks.none { it.id == sel.id && it.floats }) {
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
                // Best fit in Tiles mode, Tile it in Free mode: one round button that can be dragged out of the way.
                if (!readOnly) when (mode) {
                    FlexLayoutMode.SPLIT -> FlexFloatingButton(
                        icon = Icons.Default.AutoFixHigh,
                        label = if (aligning) "Fitting…" else "Best fit",
                        onClick = { onAutoAlign() },
                        busy = aligning,
                        hidden = dragging != null || peeking,
                        modifier = Modifier.matchParentSize().padding(Space.xs)
                    )
                    FlexLayoutMode.FREE -> FlexFloatingButton(
                        icon = Icons.AutoMirrored.Filled.ViewQuilt,
                        label = "Tile it",
                        onClick = { onMode(FlexLayoutMode.SPLIT) },
                        hidden = dragging != null || peeking,
                        modifier = Modifier.matchParentSize().padding(Space.xs)
                    )
                }
            }

            if (!sideSheet && (sheetOpen || sheetOn)) {
                // The panel: the app's top-rounded tray shape on the Cards fill, fading in as it opens (the poster's share is read on the graphics
                // layer, so this costs no recomposition) with the app's pull handle at its top.
                val style = LocalAzndStyle.current
                val sheetShape = flexSheetShape()
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val open = 1f - (dragShare ?: share.value)
                            alpha = (open / (1f - FlexSheetLevel.PEEK.posterShare)).coerceIn(0f, 1f)
                        },
                    shape = sheetShape,
                    color = style.card,
                    contentColor = style.onCard
                ) {
                    Column(modifier = Modifier.fillMaxSize().flexSurfaceFill(sheetShape)) {
                        // The handle: the whole strip pulls the sheet (it follows the finger, then settles on a peek, half, full, or
                        // closed when pulled well down); what is under it keeps its own taps and scrolling.
                        val pull = rememberDraggableState { dy ->
                            val from = dragShare ?: share.value
                            dragShare = (from + dy / areaPx).coerceIn(0f, 1f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(FlexChrome.HandleArea)
                                .draggable(
                                    state = pull,
                                    orientation = Orientation.Vertical,
                                    onDragStarted = {
                                        posterOn = true
                                        dragShare = share.value
                                    },
                                    onDragStopped = { velocity -> settleSheet(velocity) }
                                )
                                .semantics { contentDescription = "Pull to resize the panel; pull down to close it" },
                            contentAlignment = Alignment.Center
                        ) {
                            FlexDragHandle()
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { sheet(placement) }
                    }
                }
            }
        }
        if (sideSheet) {
            // Landscape: the panel is a column to the poster's right, left of the tool strip.
            val style = LocalAzndStyle.current
            val sideShape = MaterialTheme.shapes.large.copy(topEnd = androidx.compose.foundation.shape.ZeroCornerSize, bottomEnd = androidx.compose.foundation.shape.ZeroCornerSize)
            androidx.compose.animation.AnimatedVisibility(
                visible = sheetOpen,
                enter = androidx.compose.animation.slideInHorizontally(FlexChrome.panelSpring()) { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutHorizontally { it } + androidx.compose.animation.fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxHeight().width(360.dp),
                    shape = sideShape,
                    color = style.card,
                    contentColor = style.onCard
                ) {
                    Box(modifier = Modifier.fillMaxSize().flexSurfaceFill(sideShape)) { sheet(placement) }
                }
            }
        }
        }
    }
}

/**
 * How far the sheet under the poster is open: [PEEK] a strip, [HALF] the lower half, [FULL] the whole area (the poster
 * gives way). [posterShare] is the poster's share of the area at that level (1 = the sheet is closed).
 */
internal enum class FlexSheetLevel(val posterShare: Float) { PEEK(0.7f), HALF(0.5f), FULL(0f) }

/** The poster's share of the area when the sheet is closed. */
internal const val FLEX_SHEET_CLOSED_SHARE = 1f

/** The label that says a drag switched mode ("Out of photo", "Into photo"), to the right of the finger at ([x], [y]) (poster pixels on screen). */
@Composable
private fun ModeLabel(text: String, x: Float, y: Float, canvasWidth: Float) {
    val width = 104.dp
    val height = 24.dp
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
        shadowElevation = Space.xs,
        modifier = Modifier
            .offset {
                val w = width.toPx()
                val ring = HOLD_RING.toPx() + Space.xs.toPx()
                val left = if (x + ring + w <= canvasWidth) x + ring else x - ring - w
                IntOffset(left.coerceAtLeast(0f).roundToInt(), (y - height.toPx() / 2f).coerceAtLeast(0f).roundToInt())
            }
            .flexPopIn()
            .size(width, height)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
        }
    }
}

/** The badge of a floating card (see [FlexBlock.placement]): a small round chip with the Free placement icon, at the card's top left corner ([left], [top] in canvas pixels). */
@Composable
private fun FloatBadge(left: Float, top: Float) {
    val size = Space.xl
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = Space.xs,
        modifier = Modifier
            .offset { IntOffset((left - size.toPx() / 2f).coerceAtLeast(0f).roundToInt(), (top - size.toPx() / 2f).coerceAtLeast(0f).roundToInt()) }
            .flexPopIn()
            .size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.OpenWith, contentDescription = "Free placement", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(Space.lg))
        }
    }
}

/** The length of a gap an equal-spacing marker spans, centred on ([x], [y]) in canvas pixels. */
@Composable
private fun GapLabel(x: Float, y: Float, text: String) {
    Surface(
        shape = RoundedCornerShape(Space.sm),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.offset { IntOffset((x - 14.dp.toPx()).roundToInt(), (y - 18.dp.toPx()).roundToInt()) }
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = Space.xs, vertical = 2.dp)
        )
    }
}

/** The small lock on the selected card when it is locked: [right] and [top] are the card's top right corner on the canvas, in pixels. */
@Composable
private fun LockBadge(right: Float, top: Float) {
    val size = 24.dp
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shadowElevation = 2.dp,
        modifier = Modifier
            .offset { IntOffset((right - size.toPx() - Space.xs.toPx()).roundToInt().coerceAtLeast(0), (top + Space.xs.toPx()).roundToInt()) }
            .size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Lock, contentDescription = "Locked", modifier = Modifier.size(16.dp))
        }
    }
}

/** Where the selection pill hangs ([right], [top], [bottom] of the card in canvas pixels) for the card [id]. */
private class PillSpot(val id: Int, val right: Float, val top: Float, val bottom: Float, val canvasWidth: Float, val canvasHeight: Float, val locked: Boolean)

/**
 * The Duplicate / Delete pill of the selected card: two small icon buttons in a rounded pill just outside the card's top right
 * corner ([right], [top], [bottom] in canvas pixels). With no room above it (the card is at the poster's top) it goes below the
 * card, and inside the card's top right when there is no room below either.
 */
@Composable
private fun SelectionPill(
    visible: Boolean,
    right: Float,
    top: Float,
    bottom: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    locked: Boolean,
    onLock: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val width = 120.dp
    val height = 40.dp
    val gap = Space.xs
    val shown = remember { Animatable(0f) }
    LaunchedEffect(visible) { shown.animateTo(if (visible) 1f else 0f, FlexChrome.pop()) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = Modifier
            .offset {
                val w = width.toPx()
                val h = height.toPx()
                val g = gap.toPx()
                val x = (right - w).coerceIn(0f, (canvasWidth - w).coerceAtLeast(0f))
                var y = top - h - g
                if (y < 0f) {
                    y = bottom + g
                    if (y + h > canvasHeight) y = (top + g).coerceAtLeast(0f)
                }
                IntOffset(x.roundToInt(), y.roundToInt())
            }
            // It grows out of the card's top right corner (the corner it hangs from) and shrinks back into it.
            .graphicsLayer {
                val v = shown.value
                alpha = v.coerceIn(0f, 1f)
                scaleX = 0.8f + 0.2f * v
                scaleY = 0.8f + 0.2f * v
                transformOrigin = TransformOrigin(1f, 1f)
            }
            .size(width, height)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLock, enabled = visible, modifier = Modifier.size(height)) {
                Icon(
                    if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = if (locked) "Unlock this card" else "Lock this card"
                )
            }
            IconButton(onClick = onDuplicate, enabled = visible, modifier = Modifier.size(height)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate this card")
            }
            IconButton(onClick = onDelete, enabled = visible, modifier = Modifier.size(height)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete this card", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * Where a card dropped with its top at [top] (card pixels) sits in its cell, as [FlexBlock.cellY] wants it: the fraction of the free room
 * above it, 0 at the cell's top to 1 at its bottom. A card that fills its cell has no room to place in: -1 (the engine decides).
 */
internal fun cellYOf(box: FlexBlockBox, top: Float): Float {
    val room = box.cellHeight - box.contentHeight
    if (room < 8f) return -1f
    return ((top - box.cellTop) / room).coerceIn(0f, 1f)
}

/** The least time between two budget checks while a border is pulled; the last position is always checked when the finger lifts. */
private const val RESIZE_CHECK_MS = 50L

/** How long a finger rests on an empty part of the poster before the poster is peeked at (see [FlexViewPage]'s onPeek). */
private const val PEEK_MS = 350L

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

/**
 * What a tap at ([x], [y]) on the poster selects: the tile under it, except that a tap inside a Before / after container that is
 * already selected (or has one of its cards selected) selects the card of the container under the finger.
 */
private fun tapTarget(plan: FlexPlan, spec: FlexSpec, selected: Int?, hit: Int?, x: Float, y: Float): Int? {
    if (hit == null) return null
    val tile = spec.blocks.firstOrNull { it.id == hit } ?: return hit
    if (tile.type != FlexBlockType.COMPARE) return hit
    val open = selected == hit || spec.blocks.any { it.id == selected && it.parent == hit }
    return if (open) plan.childAt(hit, x, y) ?: hit else hit
}

/**
 * The corner radius, in card pixels, the tile [box] is drawn with, so the selection outline can follow it. Asks the painter
 * (which draws the tile); a failure gives a square corner.
 */
private fun selectionCorner(spec: FlexSpec, content: FlexContent, assets: FlexAssets, box: FlexBlockBox): Float =
    runCatching { FlexPainter.boxCorner(spec, content, assets, box) }.getOrDefault(0f)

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

/**
 * A drag over a photo ([FlexBlock.canHoldCards]): the finger held still within [HOLD_SLOP] of where it settled shows a ring after
 * [HOLD_START_MS] that fills at [HOLD_TOTAL_MS], when the drag turns to out-of-photo movement (until it ends).
 */
private val HOLD_SLOP = 12.dp
private const val HOLD_START_MS = 400L
private const val HOLD_TOTAL_MS = 3000L
private val HOLD_RING = 26.dp

/**
 * A card on a photo (or put on one) whose finger is just outside the photo's tile stays on it, snapped to the edge it is past: within the
 * larger of [EDGE_SNAP_MIN] and [EDGE_SNAP_SHARE] of the tile's shorter side; further out it is taken off. While snapped, the reach is
 * [EDGE_SNAP_HYSTERESIS] longer, so the card does not flicker in and out at the boundary.
 */
private val EDGE_SNAP_MIN = 32.dp
private const val EDGE_SNAP_SHARE = 0.12f
private val EDGE_SNAP_HYSTERESIS = 8.dp

/** The photo a card is over in a drag ([host]), the third of the photo's width ([hAlign]) and height ([pin]) it is in, and how many of the photo's cards are above it ([slot]). */
private data class PhotoAim(val host: Int, val hAlign: FlexAlign, val pin: FlexPin, val slot: Int)

/** The poster with the dragged floating card in the box [key] (x, y, width, height): [card] as it would be, its [plan], and whether the other cards still fit round it. */
private class FloatGhost(val key: List<Float>, val base: FlexSpec, val card: FlexSpec, val plan: FlexPlan, val fits: Boolean)

/**
 * Floating cards: the finger further than [LENIENT_REACH] from every tile for [LENIENT_MS] makes a card of the tiling float for this drop (back
 * within [FlexSnap.ENGAGE] of that, it is a tile again); the cards are tiled again round a floating card at most every [FLOAT_REPLAN_MS];
 * the note "Into photo" shows for [MODE_LABEL_MS].
 */
private val LENIENT_REACH = 24.dp
private const val LENIENT_MS = 600L
private const val FLOAT_REPLAN_MS = 60L
private const val MODE_LABEL_MS = 1200L

/** The poster with the held card on the photo of [aim] ([card]), its plan, and whether the poster has room for that. */
private class PhotoGhost(val aim: PhotoAim, val base: FlexSpec, val card: FlexSpec, val plan: FlexPlan, val fits: Boolean)

/** The thirds of a photo a drop's place is read in. */
private const val THIRD = 1f / 3f
