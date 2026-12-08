package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * The photo tools of the card settings and of the Look page's Colours tool:
 *   Filters   a row of the photo drawn in each look, and how much of the picked look is applied;
 *   Adjust    a row of chips (one per number: light, colour, effects) and one slider for the picked one;
 *   On photo  the cards laid on a photo card, with a way to add one there.
 * The first two work on a [FlexPhotoAdjust] and hand over transforms of it, so the photo card (FlexBlock.photoAdjust) and the poster's
 * background photo (FlexStyle.backgroundAdjust) share them.
 */

/** How a panel hands over a change of the adjustments: [continuous] changes that follow each other closely (a drag) are one undo step. */
internal typealias FlexAdjustChange = (continuous: Boolean, (FlexPhotoAdjust) -> FlexPhotoAdjust) -> Unit

// ---------------------------------------------------------------------------------------------
// Filters
// ---------------------------------------------------------------------------------------------

/** The size of a look's thumbnail on screen, and the size it is drawn at (a little over twice, for a sharp picture). */
private val LOOK_THUMB = 72.dp
private const val LOOK_THUMB_PX = 160

/** The thumbnails drawn so far, by picture and look, so a panel that opens again shows them at once. */
private object FlexLookThumbs {
    private data class Key(val src: Bitmap, val look: String)

    private val cache = object : LruCache<Key, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.byteCount
    }

    fun peek(src: Bitmap, look: FlexPhotoLook): Bitmap? = cache.get(Key(src, look.key))

    /** The photo [src] in [look] (the whole look), drawn off the main thread. */
    suspend fun load(src: Bitmap, look: FlexPhotoLook): Bitmap = peek(src, look) ?: withContext(Dispatchers.Default) {
        FlexPhotoFx.preview(src, FlexPhotoLooks.apply(look), LOOK_THUMB_PX, LOOK_THUMB_PX).also { cache.put(Key(src, look.key), it) }
    }
}

/**
 * The looks: the photo [bitmap] drawn in each, the current one outlined; a tap sets all the numbers to that look. With a look picked,
 * "Intensity" says how much of it is applied (0 is as shot, 100 the whole look); moving it puts the look's numbers back at that
 * strength, so it replaces what was adjusted by hand after picking.
 */
@Composable
internal fun FlexPhotoFilters(adjust: FlexPhotoAdjust, bitmap: Bitmap?, onChange: FlexAdjustChange) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            items(FlexPhotoLooks.all, key = { it.key }) { look ->
                LookThumb(look, bitmap, selected = adjust.filter == look.key) {
                    onChange(false) { FlexPhotoLooks.apply(look) }
                }
            }
        }
        val current = FlexPhotoLooks.byKey(adjust.filter)
        if (current != null && current.key.isNotEmpty()) {
            LabeledSlider(
                label = "Intensity",
                valueText = "${(adjust.filterAmount * 100).roundToInt()}%",
                value = adjust.filterAmount,
                range = 0f..1f,
                default = 1f,
                toField = ::flexPercentToField,
                fromField = ::flexPercentFromField
            ) { v -> onChange(true) { FlexPhotoLooks.apply(current, v) } }
        }
    }
}

@Composable
private fun LookThumb(look: FlexPhotoLook, bitmap: Bitmap?, selected: Boolean, onClick: () -> Unit) {
    val thumb by produceState<Bitmap?>(initialValue = bitmap?.let { FlexLookThumbs.peek(it, look) }, bitmap, look.key) {
        value = bitmap?.let { FlexLookThumbs.load(it, look) }
    }
    val shape = MaterialTheme.shapes.small
    Column(
        modifier = Modifier
            .width(LOOK_THUMB)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Filter ${look.label}" + if (selected) ", on" else "" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        Box(
            modifier = Modifier
                .size(LOOK_THUMB)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        ) {
            thumb?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(LOOK_THUMB)) }
        }
        Text(
            look.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Adjust
// ---------------------------------------------------------------------------------------------

/** One slider of the Adjust panel: what it is called, its range, where it is neutral, and how it reads and writes [FlexPhotoAdjust]. */
private class AdjustSlot(
    val tab: String,
    val label: String,
    val range: ClosedFloatingPointRange<Float>,
    val default: Float,
    val get: (FlexPhotoAdjust) -> Float,
    val set: (FlexPhotoAdjust, Float) -> FlexPhotoAdjust
)

/** A chip of the Adjust panel; [group] is the caption it sits under in the row; the sliders it opens are its [slots] (more than one: a sub-row picks). */
private enum class AdjustParam(val label: String, val group: String, val slots: List<AdjustSlot>) {
    BRIGHTNESS("Brightness", "Light", listOf(AdjustSlot("", "Brightness", -1f..1f, 0f, { it.brightness }, { a, v -> a.copy(brightness = v) }))),
    CONTRAST("Contrast", "Light", listOf(AdjustSlot("", "Contrast", -1f..1f, 0f, { it.contrast }, { a, v -> a.copy(contrast = v) }))),
    HIGHLIGHTS("Highlights", "Light", listOf(AdjustSlot("", "Highlights", -1f..1f, 0f, { it.highlights }, { a, v -> a.copy(highlights = v) }))),
    SHADOWS("Shadows", "Light", listOf(AdjustSlot("", "Shadows", -1f..1f, 0f, { it.shadows }, { a, v -> a.copy(shadows = v) }))),
    SATURATION("Saturation", "Colour", listOf(AdjustSlot("", "Saturation", -1f..1f, 0f, { it.saturation }, { a, v -> a.copy(saturation = v) }))),
    WARMTH("Warmth", "Colour", listOf(AdjustSlot("", "Warmth", -1f..1f, 0f, { it.warmth }, { a, v -> a.copy(warmth = v) }))),
    TINT("Tint", "Colour", listOf(AdjustSlot("", "Tint", -1f..1f, 0f, { it.tint }, { a, v -> a.copy(tint = v) }))),
    FADE("Fade", "Effects", listOf(AdjustSlot("", "Fade", 0f..1f, 0f, { it.fade }, { a, v -> a.copy(fade = v) }))),
    GRAIN(
        "Grain", "Effects", listOf(
            AdjustSlot("Amount", "Grain amount", 0f..1f, 0f, { it.grain }, { a, v -> a.copy(grain = v) }),
            AdjustSlot("Size", "Grain size", 0f..1f, FlexPhotoAdjust().grainSize, { it.grainSize }, { a, v -> a.copy(grainSize = v) }),
            AdjustSlot("Roughness", "Grain roughness", 0f..1f, FlexPhotoAdjust().grainRough, { it.grainRough }, { a, v -> a.copy(grainRough = v) })
        )
    ),
    VIGNETTE(
        "Vignette", "Effects", listOf(
            AdjustSlot("Amount", "Vignette (dark to light)", -1f..1f, 0f, { it.vignette }, { a, v -> a.copy(vignette = v) }),
            AdjustSlot("Size", "Vignette size", 0f..1f, FlexPhotoAdjust().vignetteSize, { it.vignetteSize }, { a, v -> a.copy(vignetteSize = v) }),
            AdjustSlot("Round", "Vignette roundness", -1f..1f, 0f, { it.vignetteRound }, { a, v -> a.copy(vignetteRound = v) }),
            AdjustSlot("Feather", "Vignette feather", 0f..1f, FlexPhotoAdjust().vignetteFeather, { it.vignetteFeather }, { a, v -> a.copy(vignetteFeather = v) }),
            AdjustSlot("Protect", "Highlight protection", 0f..1f, 0f, { it.vignetteProtect }, { a, v -> a.copy(vignetteProtect = v) })
        )
    );

    /** True when the number this chip is about (the first of its sliders: the amount) is not neutral. */
    fun changed(a: FlexPhotoAdjust): Boolean = slots.first().let { it.get(a) != it.default }
}

/**
 * The adjustments: a row of chips (Light: Brightness, Contrast, Highlights, Shadows. Colour: Saturation, Warmth, Tint. Effects: Fade, Grain,
 * Vignette) with a dot on those that are changed, and one slider for the picked chip; Grain and Vignette have a small row to pick which
 * of their numbers the slider sets. "Reset all" puts every number back to neutral. A drag is one undo step.
 */
@Composable
internal fun FlexPhotoAdjustPanel(adjust: FlexPhotoAdjust, onChange: FlexAdjustChange) {
    var picked by rememberSaveable { mutableStateOf(AdjustParam.BRIGHTNESS.name) }
    var part by rememberSaveable { mutableStateOf(0) }
    val param = AdjustParam.entries.firstOrNull { it.name == picked } ?: AdjustParam.BRIGHTNESS
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var group = ""
            AdjustParam.entries.forEach { p ->
                if (p.group != group) {
                    group = p.group
                    Text(group, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Space.xs))
                }
                FlexChip(
                    selected = p == param,
                    onClick = {
                        picked = p.name
                        part = 0
                    },
                    label = p.label,
                    leadingIcon = if (p.changed(adjust)) ({
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    }) else null,
                    modifier = Modifier.semantics { if (p.changed(adjust)) contentDescription = "${p.label}, changed" }
                )
            }
        }
        if (param.slots.size > 1) {
            // The parts of a parameter (Grain: Amount / Size / Roughness) are chips of the same style as the parameters above.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                val chosen = part.coerceIn(param.slots.indices)
                param.slots.forEachIndexed { i, slot -> FlexChip(selected = i == chosen, onClick = { part = i }, label = slot.tab) }
            }
        }
        val slot = param.slots[part.coerceIn(param.slots.indices)]
        val signed = slot.range.start < 0f
        val now = slot.get(adjust)
        LabeledSlider(
            label = slot.label,
            valueText = ((now * 100).roundToInt().let { if (signed && it > 0) "+$it" else "$it" }),
            value = now,
            range = slot.range,
            default = slot.default,
            toField = ::flexPercentToField,
            fromField = ::flexPercentFromField
        ) { v -> onChange(true) { slot.set(it, v.coerceIn(slot.range)) } }
        TextButton(
            onClick = { onChange(false) { FlexPhotoAdjust() } },
            enabled = !adjust.isNeutral || adjust.filter.isNotEmpty()
        ) { Text("Reset all") }
    }
}

// ---------------------------------------------------------------------------------------------
// On photo
// ---------------------------------------------------------------------------------------------

/**
 * The cards laid on the photo card [photo]: tap one to open its settings, and "Add on this photo" opens the list of cards to add, the new
 * one going on this photo. A card is taken off the photo by dragging it out of it on the poster.
 */
@Composable
internal fun FlexOnPhotoCards(
    photo: FlexBlock,
    spec: FlexSpec,
    onOpen: (Int) -> Unit,
    onAdd: () -> Unit
) {
    val cards = spec.cardsOnPhoto(photo.id)
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (cards.isEmpty()) {
            Text("No cards on this photo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        cards.forEach { card ->
            val name = spec.cardName(card)
            val summary = flexCardSummary(card, card.type, spec).split(" · ").filter { it != "On the photo" }.joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onOpen(card.id) }
                        .padding(vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(flexTypeIcon(card.type), contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(Space.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (card.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val line = if (card.enabled) summary else if (summary.isBlank()) "Hidden" else "Hidden · $summary"
                        if (line.isNotBlank()) {
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(Space.sm))
            Text("Add on this photo")
        }
    }
}
