@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.ashrdev.aznd.ui.components.OutlinedButton
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// The quick-share screen: the Use screen reduced to the poster, its size, the templates and one Share button.
// ---------------------------------------------------------------------------------------------

/** The sizes the quick-share screen offers, in order. Free size is offered only when the preset uses it (see the editor). */
internal val FLEX_QUICK_SIZES = listOf(FlexAspect.STORY, FlexAspect.PORTRAIT, FlexAspect.SQUARE, FlexAspect.WIDE)

/** The short name of a size on its chip. */
internal fun flexQuickSizeLabel(aspect: FlexAspect): String = when (aspect) {
    FlexAspect.STORY -> "Story 9:16"
    FlexAspect.PORTRAIT -> "Post 4:5"
    FlexAspect.SQUARE -> "Square"
    FlexAspect.WIDE -> "Wide 16:9"
    FlexAspect.FREE -> "Free"
}

/** A template tile of the carousel: the preset's picture with room for its outline. */
private val TEMPLATE_TILE_WIDTH = 56.dp
private val TEMPLATE_TILE_HEIGHT = 72.dp

/**
 * The quick-share screen of the Use screen ([FlexPresetEditor] in quick mode): the poster large and centred (not editable: no
 * selection, no dragging; the + of an empty card and its delete still work), under it the templates to swap to ([templates], only
 * when there are two or more), the sizes ([sizes], the poster's own marked), a big Share button and "Edit & share" ([onEdit], the full editor).
 * [bottom] is the space the navigation bar takes.
 *
 * With two or more [templates] the poster area is a pager over them: the page of [currentPresetId] is the live poster, the others show
 * that template's start worked out ahead ([peek] finds it, [prepare] works it out; the neighbours are prepared as soon as this screen is
 * up) or, until it is ready, its placeholder picture. When the pager settles on another template [onTemplate] opens it. The thumbnails
 * under the poster follow the pager, and tapping one pages to it. While the live poster's pictures load, [holding] (the picture the
 * start was prepared with) is shown instead of it.
 */
@Composable
internal fun FlexQuickPage(
    spec: FlexSpec,
    content: FlexContent,
    assets: FlexAssets,
    plan: FlexPlan,
    bottom: Dp,
    veiled: Boolean,
    sizes: List<FlexAspect>,
    onSize: (FlexAspect) -> Unit,
    /** A poster size that fits the content better than the current one (see [FlexPainter.suggestedAspect]): its chip gets a small dot. */
    suggestedAspect: FlexAspect? = null,
    templates: List<FlexCardPreset>,
    currentPresetId: Long,
    onTemplate: (FlexCardPreset) -> Unit,
    onAllPresets: (() -> Unit)?,
    safeZones: Boolean,
    onPickEmpty: (Int) -> Unit,
    onRemoveEmpty: (Int) -> Unit,
    shareEnabled: Boolean,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    holding: Bitmap?,
    peek: ((FlexCardPreset, FlexAspect) -> FlexPrepared?)?,
    prepare: (suspend (FlexCardPreset, FlexAspect) -> FlexPrepared?)?
) {
    val index = templates.indexOfFirst { it.id == currentPresetId }
    val swipeable = templates.size >= 2 && index >= 0
    val livePage = if (swipeable) index else 0
    val pagerState = rememberPagerState(initialPage = livePage, pageCount = { if (swipeable) templates.size else 1 })
    val scope = rememberCoroutineScope()
    val zonePaint = remember { flexSafeZonePaint() }
    val aspect = spec.style.aspect
    /** Counts the starts that were prepared meanwhile, so the pages that show them draw again. */
    var preparedCount by remember { mutableIntStateOf(0) }
    val switchTo by rememberUpdatedState(onTemplate)
    // The pager settling on another template opens it.
    LaunchedEffect(pagerState, swipeable, index) {
        if (!swipeable) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != index) templates.getOrNull(page)?.let(switchTo)
        }
    }
    // The templates next to this one are prepared at once, then the ones after them (the next screen's effect carries on from the new one).
    if (swipeable && prepare != null && peek != null) {
        LaunchedEffect(index, aspect, templates.size) {
            for (step in intArrayOf(1, -1, 2, -2)) {
                val other = templates.getOrNull(index + step) ?: continue
                if (peek(other, aspect) == null && prepare(other, aspect) != null) preparedCount++
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        FlexWarning(spec, plan, Modifier.padding(horizontal = Space.lg).padding(top = Space.xs))
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            userScrollEnabled = swipeable,
            pageSpacing = Space.lg
        ) { page ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(horizontal = Space.lg, vertical = Space.md)) {
                if (page == livePage) {
                    if (holding != null && !assets.ready) {
                        val held = remember(holding) { holding.asImageBitmap() }
                        Image(bitmap = held, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else {
                        FlexPreview(
                            spec = spec,
                            content = content,
                            assets = assets,
                            plan = plan,
                            boxHeight = maxHeight,
                            modifier = Modifier.fillMaxWidth(),
                            veiled = veiled,
                            overlay = if (safeZones && aspect == FlexAspect.STORY) ({ _ -> drawStorySafeZones(zonePaint) }) else null,
                            foreground = { k -> if (!veiled) FlexEmptyCardButtons(spec, plan, k, onPickEmpty, onRemoveEmpty) }
                        )
                    }
                } else {
                    val other = templates[page]
                    val drawn = preparedCount.let { peek?.invoke(other, aspect) }
                    if (drawn != null) {
                        val still = remember(drawn) { drawn.bitmap.asImageBitmap() }
                        Image(bitmap = still, contentDescription = other.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else {
                        CardThumbnail(other, Modifier.fillMaxSize())
                    }
                }
            }
        }
        if (swipeable) {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = pagerState.currentPage)
            LaunchedEffect(pagerState.currentPage) { listState.animateScrollToItem(pagerState.currentPage) }
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().padding(bottom = Space.md),
                contentPadding = PaddingValues(horizontal = Space.lg),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(templates, key = { _, preset -> "t${preset.id}" }) { position, preset ->
                    val current = position == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .size(width = TEMPLATE_TILE_WIDTH, height = TEMPLATE_TILE_HEIGHT)
                            .clip(MaterialTheme.shapes.small)
                            .border(
                                2.dp,
                                if (current) MaterialTheme.colorScheme.primary else Color.Transparent,
                                MaterialTheme.shapes.small
                            )
                            .clickable(enabled = !current) { scope.launch { pagerState.animateScrollToPage(position) } }
                            .semantics {
                                contentDescription = preset.name
                                selected = current
                                role = Role.Button
                            }
                            .padding(Space.xs)
                    ) {
                        CardThumbnail(preset, Modifier.fillMaxSize())
                    }
                }
                if (onAllPresets != null) {
                    item(key = "all") {
                        Column(
                            modifier = Modifier
                                .size(width = TEMPLATE_TILE_WIDTH + Space.xl, height = TEMPLATE_TILE_HEIGHT)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(onClick = onAllPresets)
                                .padding(Space.xs),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Dashboard, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "All presets…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            sizes.forEach { option ->
                FlexChip(
                    selected = option == aspect,
                    onClick = { onSize(option) },
                    label = flexQuickSizeLabel(option),
                    trailingIcon = if (option == suggestedAspect && option != aspect) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape)
                                    .semantics { contentDescription = "Fits this poster better" }
                            )
                        }
                    } else null
                )
            }
        }
        Button(
            onClick = onShare,
            enabled = shareEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.lg, end = Space.lg, top = Space.lg)
        ) { Text("Share") }
        OutlinedButton(
            onClick = onEdit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.lg)
        ) { Text("Edit & share") }
        Spacer(modifier = Modifier.height(bottom))
    }
}

/**
 * The buttons laid over the empty photo cards of a poster ([plan]'s boxes, drawn at the scale [k] from card pixels to canvas pixels):
 * a "+" in the middle of each ([onPick] opens its choice) and, in its corner, a delete button ([onRemove], null for none) that
 * takes the card off the poster. Shared by the editor's poster ([FlexViewPage]) and the quick-share screen.
 */
@Composable
internal fun BoxScope.FlexEmptyCardButtons(
    spec: FlexSpec,
    plan: FlexPlan,
    k: Float,
    onPick: (Int) -> Unit,
    onRemove: ((Int) -> Unit)?
) {
    val half = 24.dp
    val corner = 40.dp
    for (box in plan.boxes) {
        val own = spec.blocks.firstOrNull { it.id == box.id }
        if (own == null || !own.isEmptyPhoto()) continue
        key(box.id) {
            FilledTonalIconButton(
                onClick = { onPick(box.id) },
                modifier = Modifier
                    .offset {
                        IntOffset(
                            ((box.left + box.width / 2f) * k - half.toPx()).roundToInt(),
                            ((box.top + box.height / 2f) * k - half.toPx()).roundToInt()
                        )
                    }
                    .size(half * 2)
            ) {
                Icon(Icons.Default.Add, contentDescription = if (onRemove != null) "Choose what this card shows" else "Add a picture")
            }
            if (onRemove != null) {
                IconButton(
                    onClick = { onRemove(box.id) },
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                ((box.left + box.width) * k - corner.toPx()).roundToInt(),
                                (box.top * k).roundToInt()
                            )
                        }
                        .size(corner)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove this card")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Story safe zones: guides on the preview only, never in the exported picture.
// ---------------------------------------------------------------------------------------------

/** How much of a Story's height the app's own bars cover at the top and at the bottom: 250 of 1920 px. */
private const val STORY_SAFE_SHARE = 250f / 1920f

/** The paint of the "Story UI" label of the safe zones. */
internal fun flexSafeZonePaint(): android.graphics.Paint =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(3f, 0f, 0f, android.graphics.Color.BLACK)
    }

/**
 * Draws the Story safe zones over a poster preview of the whole canvas: a dashed line 250 / 1920 of the height from the top and
 * from the bottom (where a story's own bars sit), with a tiny "Story UI" label inside each band. A guide for the person only:
 * it is drawn on the screen, not by the exporter.
 */
internal fun DrawScope.drawStorySafeZones(label: android.graphics.Paint) {
    val band = size.height * STORY_SAFE_SHARE
    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
    for (y in floatArrayOf(band, size.height - band)) {
        drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx(), pathEffect = dash)
        drawLine(Color.White.copy(alpha = 0.9f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
    }
    label.textSize = 10.sp.toPx()
    val x = 8.dp.toPx()
    val centre = -(label.ascent() + label.descent()) / 2f
    val canvas = drawContext.canvas.nativeCanvas
    canvas.drawText("Story UI", x, band / 2f + centre, label)
    canvas.drawText("Story UI", x, size.height - band / 2f + centre, label)
}
