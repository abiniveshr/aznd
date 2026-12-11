@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateUtils
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.ashrdev.aznd.ui.theme.Space

/** The chips above the Presets list: everything, the assigned presets, one screen's, the person's own. */
private enum class PresetFilter(val label: String, val screen: FlexPreset? = null) {
    ALL("All"),
    MENU("Assigned"),
    SESSION("Workout session", FlexPreset.SESSION),
    WORKOUT("Workout", FlexPreset.WORKOUT),
    EXERCISE("Exercise", FlexPreset.EXERCISE),
    STREAK_DAY("Streak day", FlexPreset.STREAK_DAY),
    MINE("Mine");

    fun matches(p: FlexCardPreset): Boolean = when (this) {
        ALL -> true
        MENU -> p.menus.isNotEmpty()
        MINE -> !p.isShipped
        else -> screen != null && screen in p.menus
    }
}

/**
 * The Presets page: the built-in presets first (the comparison presets, then one "<Screen> share" per screen), then the
 * person's own ([FlexCardPreset]), each with a small picture of the poster filled with generic placeholders (see
 * [FlexPlaceholderContent]), never the person's own data. A row of chips filters the list (All, Assigned, one screen, Mine); a preset
 * assigned to screens ([FlexCardPreset.menus]) shows an "Assigned" badge naming them. Tapping a row opens the preset editor on
 * sample data ([onEdit], nothing is asked); the row's menu has Use preset (opens the poster with empty cards to fill, [onUse]),
 * Edit (the same as tapping), Assign... (which screens list this preset when sharing from them), Duplicate, Delete (own presets
 * only) and Reset (a built-in preset goes back to what it ships with; an own preset goes back to before its last update).
 *
 * Not to be confused with [FlexPreset], which is the share source (home, session, workout ...).
 *
 * [onChanged] says the stored presets changed.
 */
@Composable
internal fun FlexPresetsPage(
    bottom: Dp,
    presets: List<FlexCardPreset>,
    onUse: (FlexCardPreset) -> Unit,
    onEdit: (FlexCardPreset) -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presetStore = remember { FlexPresetStore(context) }
    var deleting by remember { mutableStateOf<FlexCardPreset?>(null) }
    var resetting by remember { mutableStateOf<FlexCardPreset?>(null) }
    var assigning by remember { mutableStateOf<FlexCardPreset?>(null) }
    // The chosen chip survives a swipe to another page and back (and a rotation).
    var filterAt by rememberSaveable { mutableIntStateOf(0) }
    val filter = PresetFilter.entries[filterAt.coerceIn(0, PresetFilter.entries.lastIndex)]
    val shown = remember(presets, filter) { presets.filter { filter.matches(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        item(key = "filters") {
            LazyRow(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(PresetFilter.entries.toList(), key = { it.name }) { f ->
                    FilterChip(
                        selected = f == filter,
                        onClick = { filterAt = f.ordinal },
                        label = { Text(f.label) }
                    )
                }
            }
        }
        shown.inGroups().forEach { (group, list) ->
            item(key = "g:${group.name}") { FlexPresetGroupHeader(group) }
            items(list, key = { "p${it.id}" }) { preset ->
                PresetRow(
                    preset = preset,
                    onOpen = { onEdit(preset) },
                    onUse = { onUse(preset) },
                    onEdit = { onEdit(preset) },
                    onAssign = { assigning = preset },
                    onDuplicate = {
                        val copy = presetStore.duplicate(preset.id)
                        onChanged()
                        if (copy != null) Toast.makeText(context, "Copied as ${copy.name}", Toast.LENGTH_SHORT).show()
                    },
                    onDelete = { deleting = preset },
                    onReset = {
                        if (preset.isShipped) {
                            resetting = preset
                        } else {
                            presetStore.undo(preset.id)
                            onChanged()
                            Toast.makeText(context, "Went back to before the last update", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
        if (shown.isEmpty()) {
            item(key = "hint") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.xl, horizontal = Space.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Dashboard,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(Space.sm))
                    Text(
                        when {
                            presets.isEmpty() -> "Tap + to make your first preset"
                            filter == PresetFilter.MINE -> "You haven't made a preset yet. Tap + to make one."
                            filter.screen != null ->
                                "No preset is assigned to ${filter.screen?.defaultsName().orEmpty()}. Open a preset's menu and choose Assign…"
                            else -> "No presets match this filter"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (presets.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(Space.md))
                        OutlinedButton(onClick = { filterAt = 0 }) { Text("Show all") }
                    }
                }
            }
        }
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("The preset is removed. Pictures you already saved from it stay on the Saved page.") },
            confirmButton = {
                TextButton(onClick = {
                    presetStore.delete(target.id)
                    deleting = null
                    onChanged()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } }
        )
    }
    resetting?.let { target ->
        AlertDialog(
            onDismissRequest = { resetting = null },
            title = { Text("Reset \"${target.name}\"?") },
            text = { Text("The preset goes back to the design it came with. Your changes to it are lost.") },
            confirmButton = {
                TextButton(onClick = {
                    resetting = null
                    scope.launch {
                        val done = presetStore.resetShipped(target.id)
                        onChanged()
                        Toast.makeText(
                            context,
                            if (done != null) "Preset reset" else "Couldn't reset the preset",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { resetting = null }) { Text("Keep") } }
        )
    }
    assigning?.let { target ->
        AssignDialog(
            preset = target,
            onCancel = { assigning = null },
            onDone = { screens ->
                assigning = null
                presetStore.setMenus(target.id, screens)
                onChanged()
                Toast.makeText(context, "Assigned screens updated", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

/**
 * The "Assign" dialog of [preset]: one row per screen with a Share button ([FLEX_MENU_SCREENS]) with a checkbox "list this preset when
 * sharing from this screen". A screen that supplies none of the data the preset uses is disabled with the reason under its name
 * ([assignBlocker]). Nothing is written until Done ([onDone] gets the screens).
 */
@Composable
private fun AssignDialog(
    preset: FlexCardPreset,
    onCancel: () -> Unit,
    onDone: (screens: Set<FlexPreset>) -> Unit
) {
    var ticked by remember { mutableStateOf(preset.menus) }
    com.ashrdev.aznd.ui.common.AppDialog(
        title = "Assign",
        onDismiss = onCancel,
        info = "Sharing from a screen lists the presets assigned to it.",
        actions = {
            TextButton(onClick = onCancel) { Text("Cancel") }
            com.ashrdev.aznd.ui.components.Button(onClick = { onDone(ticked) }) { Text("Done") }
        }
    ) {
        com.ashrdev.aznd.ui.common.DialogSection(title = "Screens") {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                FLEX_MENU_SCREENS.forEach { screen ->
                    val on = screen in ticked
                    val blocker = preset.spec.assignBlocker(screen)
                    // A screen already ticked can always be unticked, whatever the poster holds now.
                    val enabled = blocker == null || on
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .alpha(if (enabled) 1f else 0.5f)
                            .toggleable(
                                value = on,
                                enabled = enabled,
                                role = Role.Checkbox,
                                onValueChange = { now -> ticked = if (now) ticked + screen else ticked - screen }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = enabled)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Column(modifier = Modifier.weight(1f).padding(vertical = Space.xs)) {
                            Text(screen.defaultsName(), style = MaterialTheme.typography.bodyLarge)
                            if (blocker != null) {
                                Text(blocker, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The "Assigned · Workout session, Workout" pill of a preset assigned to screens. */
@Composable
private fun MenuBadge(preset: FlexCardPreset) {
    val screens = FLEX_MENU_SCREENS.filter { it in preset.menus }
    if (screens.isEmpty()) return
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.heightIn(min = 24.dp).padding(horizontal = Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Assigned · " + if (screens.size >= 3) "${screens.size} screens" else screens.joinToString(", ") { it.defaultsName() },
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}

/** The small line under a preset's name: "Built in", or when the person last updated it. */
internal fun presetDetail(preset: FlexCardPreset): String =
    if (preset.isShipped) "Built in"
    else "Updated " + DateUtils.getRelativeTimeSpanString(
        preset.updatedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
    )

@Composable
private fun PresetRow(
    preset: FlexCardPreset,
    onOpen: () -> Unit,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onReset: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val detail = presetDetail(preset)
    val tight = com.ashrdev.aznd.ui.common.isTight()
    Card(modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (tight) Space.md else Space.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardThumbnail(
                preset,
                modifier = if (tight) Modifier.size(width = 60.dp, height = 68.dp) else Modifier.size(width = 84.dp, height = 96.dp)
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium, maxLines = if (tight) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (preset.menus.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(Space.xs))
                    MenuBadge(preset)
                }
                com.ashrdev.aznd.ui.common.SupportingText(detail, maxLines = 2)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More for ${preset.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Use preset") }, onClick = {
                        menu = false
                        onUse()
                    })
                    DropdownMenuItem(text = { Text("Edit") }, onClick = {
                        menu = false
                        onEdit()
                    })
                    DropdownMenuItem(text = { Text("Assign…") }, onClick = {
                        menu = false
                        onAssign()
                    })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                        menu = false
                        onDuplicate()
                    })
                    DropdownMenuItem(
                        text = { Text(if (preset.isShipped) "Reset to original" else "Undo last change") },
                        enabled = preset.isShipped || preset.history.isNotEmpty(),
                        onClick = {
                            menu = false
                            onReset()
                        }
                    )
                    if (!preset.isShipped) {
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** A small picture of the poster with generic placeholders (never the person's data), rendered off the main thread. */
@Composable
internal fun CardThumbnail(
    preset: FlexCardPreset,
    modifier: Modifier
) {
    val context = LocalContext.current
    var failed by remember(preset.spec) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, preset.spec) {
        value = withContext(Dispatchers.Default) {
            runCatching { thumbnailOf(context, preset) }.getOrNull()
        }
        failed = value == null
    }
    // While the poster is still being drawn (renders run one at a time, so the last rows wait) the slot shows a tinted
    // placeholder; an indeterminate spinner alone reads as a blank box.
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else if (failed) {
            Icon(
                Icons.Default.BrokenImage,
                contentDescription = "Couldn't draw the preview",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

private const val THUMB_SHORT = 360

/** What a thumbnail shows: the preset's spec (the content is always the same placeholder, so nothing of the person's data is in it). */
private data class ThumbKey(val spec: FlexSpec, val posterStyleStamp: Long)

/** Thumbnails by what they show; a few are enough for a screenful. */
private val thumbCache = LruCache<ThumbKey, Bitmap>(16)

/** One thumbnail is drawn at a time, so a long list does not run many renders at once on a slow phone. */
private val thumbLock = Mutex()

/** Blocking work: call from Dispatchers.Default. */
private suspend fun thumbnailOf(context: Context, preset: FlexCardPreset): Bitmap? {
    val spec = preset.spec
    val key = ThumbKey(spec, FlexPosterStyles.stamp(spec.style.posterStyleId))
    thumbCache.get(key)?.let { return it }
    return thumbLock.withLock {
        thumbCache.get(key) ?: run {
            val content = FlexPlaceholderContent.contentFor(spec)
            val shown = FlexPlaceholderContent.specFor(spec)
            // No pictures are loaded: a photo background falls back to the plain fill, so no photo of the person is drawn.
            FlexFonts.attach(context)
            val assets = FlexAssets(ready = true)
            FlexExport.render(fittedTo(shown, content, assets), content, assets, short = THUMB_SHORT)
                .also { thumbCache.put(key, it) }
        }
    }
}

/**
 * The card laid out for this content, the way the editor fits a card when it opens: a tiled card with no tiling yet
 * gets a quiet auto align, one with a tiling is rescued (the content can differ from the one it was made on, e.g. fewer
 * pictures), a free card has its boxes placed. Falls back to the card as it is. Blocking; call it off the main thread.
 */
internal fun fittedTo(spec: FlexSpec, content: FlexContent, assets: FlexAssets): FlexSpec = runCatching {
    when (spec.style.layoutMode) {
        FlexLayoutMode.SPLIT ->
            if (spec.layout == null) FlexPainter.autoAlign(spec, content, assets).spec
            else FlexPainter.rescue(spec, content, assets) ?: spec
        FlexLayoutMode.FREE -> FlexPainter.placeBoxes(spec, content, assets)
    }
}.getOrDefault(spec)

/**
 * [rememberFlexAssets] without composition: loads (blocking, call it off the main thread) the background and
 * the pictures [spec] needs, the way rememberFlexAssets does, so a card can be rendered from a coroutine.
 */
internal fun loadFlexAssets(
    context: android.content.Context,
    spec: FlexSpec,
    content: FlexContent,
    backgroundMax: Int = 1400,
    imageMax: Int = 720
): FlexAssets {
    FlexFonts.attach(context)
    val style = spec.style
    val bgUri = if (style.bgMode == FlexBgMode.PHOTO) style.photoUri ?: content.photoUri else null
    val raw = bgUri?.let { FlexBitmaps.load(context, it, backgroundMax) }
    val background = raw?.let { FlexBitmaps.blur(it, (style.photoBlur * 20f).toInt() / 20f) }

    val needed = flexNeededImages(spec, content)
    val images = needed.mapNotNull { uri -> FlexBitmaps.load(context, uri, imageMax)?.let { uri to it } }.toMap()
    return FlexAssets(background, images, ready = true)
}
