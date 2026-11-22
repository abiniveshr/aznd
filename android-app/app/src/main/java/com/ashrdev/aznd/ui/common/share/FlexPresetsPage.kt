@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateUtils
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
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
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.ashrdev.aznd.ui.theme.Space

/** The chips above the Presets list: everything, the menu-flagged presets, one screen's, the person's own. */
private enum class PresetFilter(val label: String, val screen: FlexPreset? = null) {
    ALL("All"),
    MENU("Menu"),
    SESSION("Session", FlexPreset.SESSION),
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
 * person's own ([FlexCardPreset]), each with a small picture of the poster filled with the person's real data (the choices
 * Configure would start from, see [defaultBindings]). A row of chips filters the list (All, Menu, one screen, Mine); a preset
 * flagged for screens ([FlexCardPreset.menus]) shows a "Menu" badge naming them, with a star for the screens it is the default
 * of. Tapping a row starts Configure ([onConfigure]); the row's menu has Edit (the preset editor on sample data, [onEdit]),
 * Menu screens... (which screens share from this preset, and which one is each screen's default), Duplicate, Delete (own
 * presets only) and Reset (a built-in preset goes back to what it ships with; an own preset goes back to before its last update).
 *
 * Not to be confused with [FlexPreset], which is the share source (home, session, workout ...).
 *
 * [library] is null while the person's data is still loading (thumbnails wait for it); [share] is where Flex was
 * opened from, null for the home screen. [onChanged] says the stored presets changed.
 */
@Composable
internal fun FlexPresetsPage(
    bottom: Dp,
    library: FlexLibrary?,
    share: FlexShareContext?,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    presets: List<FlexCardPreset>,
    onConfigure: (FlexCardPreset) -> Unit,
    onEdit: (FlexCardPreset) -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presetStore = remember { FlexPresetStore(context) }
    var deleting by remember { mutableStateOf<FlexCardPreset?>(null) }
    var resetting by remember { mutableStateOf<FlexCardPreset?>(null) }
    var menuScreens by remember { mutableStateOf<FlexCardPreset?>(null) }
    // The chosen chip survives a swipe to another page and back (and a rotation).
    var filterAt by rememberSaveable { mutableIntStateOf(0) }
    val filter = PresetFilter.entries[filterAt.coerceIn(0, PresetFilter.entries.lastIndex)]
    val shown = remember(presets, filter) { presets.filter { filter.matches(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        item(key = "tip") {
            FlexTipBanner(
                key = "presets_tip",
                text = "Tap a preset to make a poster with your own data. The three dots open Edit, Menu screens and Duplicate. Tap + to make a new preset."
            )
        }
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
        items(shown, key = { "p${it.id}" }) { preset ->
            PresetRow(
                preset = preset,
                library = library,
                share = share,
                workoutViewModel = workoutViewModel,
                streakViewModel = streakViewModel,
                onOpen = { onConfigure(preset) },
                onEdit = { onEdit(preset) },
                onMenuScreens = { menuScreens = preset },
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
                                "No preset is set for ${filter.screen?.defaultsName().orEmpty()} menus. Open a preset's menu and choose Menu screens…"
                            else -> "No presets match this filter"
                        },
                        style = MaterialTheme.typography.bodyMedium,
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
        // A preset that is a screen's default hands it to the next flagged preset (the store does it): say so first.
        val handover = FLEX_MENU_SCREENS.filter { it in target.defaultFor }.map { screen ->
            val next = presets.firstOrNull { it.id != target.id && screen in it.menus }
            if (next != null) "It is the default for ${screen.defaultsName()}; ${next.name} becomes the default."
            else "No other preset is set for ${screen.defaultsName()}, so the built-in layout is used."
        }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    ("The preset is removed. Pictures you already saved from it stay on the Saved page." +
                        handover.joinToString("") { " $it" })
                )
            },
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
    menuScreens?.let { target ->
        MenuScreensDialog(
            preset = target,
            others = presets.filter { it.id != target.id },
            onCancel = { menuScreens = null },
            onDone = { menus, defaults ->
                menuScreens = null
                presetStore.setMenus(target.id, menus, defaults)
                onChanged()
                Toast.makeText(context, "Menu screens updated", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

/**
 * The "Menu screens" dialog of [preset]: one row per screen with a Share button ([FLEX_MENU_SCREENS]) with a checkbox "use on
 * this screen" and a star that makes the preset that screen's default. A screen the preset cannot be used on is disabled with
 * the reason under its name ([menuBlocker]). Nothing is written until Done ([onDone] gets the screens and the defaults).
 * [others] are the other presets (to name the one that becomes a screen's default when this one stops being it).
 */
@Composable
private fun MenuScreensDialog(
    preset: FlexCardPreset,
    others: List<FlexCardPreset>,
    onCancel: () -> Unit,
    onDone: (menus: Set<FlexPreset>, defaults: Set<FlexPreset>) -> Unit
) {
    var ticked by remember { mutableStateOf(preset.menus) }
    var defaults by remember { mutableStateOf(preset.defaultFor) }
    // A screen where no other preset is flagged has this one as its default as soon as it is ticked (the store's rule).
    fun isDefault(screen: FlexPreset): Boolean =
        screen in ticked && (screen in defaults || others.none { screen in it.menus })
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Menu screens") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Show this preset when sharing from these screens. The default opens first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(Space.sm))
                FLEX_MENU_SCREENS.forEach { screen ->
                    val on = screen in ticked
                    val blocker = preset.spec.menuBlocker(screen)
                    // A screen already ticked can always be unticked, whatever the poster holds now.
                    val enabled = blocker == null || on
                    val handover = if (!on && screen in preset.defaultFor) others.firstOrNull { screen in it.menus } else null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .alpha(if (enabled) 1f else 0.5f)
                            .toggleable(
                                value = on,
                                enabled = enabled,
                                role = Role.Checkbox,
                                onValueChange = { now ->
                                    ticked = if (now) ticked + screen else ticked - screen
                                    if (!now) defaults = defaults - screen
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = enabled)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Column(modifier = Modifier.weight(1f).padding(vertical = Space.xs)) {
                            Text(screen.defaultsName(), style = MaterialTheme.typography.bodyLarge)
                            val note = when {
                                blocker != null -> blocker
                                !on && handover != null -> "${handover.name} becomes the default."
                                !on -> "Tick the screen first to make this the default."
                                else -> null
                            }
                            if (note != null) {
                                Text(
                                    note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (blocker != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val star = isDefault(screen)
                        IconButton(
                            enabled = on && !star,
                            onClick = { defaults = defaults + screen }
                        ) {
                            Icon(
                                if (star) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = if (star) "Default for ${screen.defaultsName()}" else "Make default for ${screen.defaultsName()}"
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(ticked, FLEX_MENU_SCREENS.filter { isDefault(it) }.toSet()) }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

/** The "Menu · Session, Workout" pill of a flagged preset; a star marks the screens it is the default of. */
@Composable
private fun MenuBadge(preset: FlexCardPreset) {
    val screens = FLEX_MENU_SCREENS.filter { it in preset.menus }
    if (screens.isEmpty()) return
    val defaults = screens.filter { it in preset.defaultFor }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.heightIn(min = 24.dp).padding(horizontal = Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Menu · ", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            if (screens.size >= 3) {
                if (defaults.isNotEmpty()) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = "Default for " + defaults.joinToString(", ") { it.defaultsName() },
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text("${screens.size} screens", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            } else {
                screens.forEachIndexed { i, screen ->
                    if (screen in defaults) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "Default for ${screen.defaultsName()}",
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        screen.defaultsName() + if (i < screens.lastIndex) ", " else "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetRow(
    preset: FlexCardPreset,
    library: FlexLibrary?,
    share: FlexShareContext?,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onMenuScreens: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onReset: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val detail = when {
        preset.isShipped -> "Built in"
        else -> "Updated " + DateUtils.getRelativeTimeSpanString(
            preset.updatedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        )
    }
    Card(modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardThumbnail(
                preset, library, share, workoutViewModel, streakViewModel,
                modifier = Modifier.size(width = 84.dp, height = 96.dp)
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (preset.menus.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(Space.xs))
                    MenuBadge(preset)
                }
                Text(
                    detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More for ${preset.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = {
                        menu = false
                        onEdit()
                    })
                    DropdownMenuItem(text = { Text("Menu screens…") }, onClick = {
                        menu = false
                        onMenuScreens()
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

/** A small picture of the poster with the person's real data, rendered off the main thread. */
@Composable
private fun CardThumbnail(
    preset: FlexCardPreset,
    library: FlexLibrary?,
    share: FlexShareContext?,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    modifier: Modifier
) {
    val context = LocalContext.current
    var failed by remember(preset.spec, library, share) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, preset.spec, library, share) {
        val lib = library
        value = if (lib == null) null else withContext(Dispatchers.Default) {
            runCatching { thumbnailOf(context, preset, lib, share, workoutViewModel, streakViewModel) }.getOrNull()
        }
        failed = lib != null && value == null
    }
    Box(modifier = modifier.clip(MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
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

/** What a thumbnail shows: the preset's spec and the choices it was filled with (the library is one load of the person's data). */
private data class ThumbKey(val spec: FlexSpec, val bindings: FlexBindings, val library: FlexLibrary, val posterStyleStamp: Long)

/** Thumbnails by what they show; a few are enough for a screenful. */
private val thumbCache = LruCache<ThumbKey, Bitmap>(16)

/** One thumbnail is drawn at a time, so a long list does not run many renders at once on a slow phone. */
private val thumbLock = Mutex()

/** Blocking work and the content load: call from Dispatchers.Default. */
private suspend fun thumbnailOf(
    context: Context,
    preset: FlexCardPreset,
    library: FlexLibrary,
    share: FlexShareContext?,
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel
): Bitmap? {
    val spec = preset.spec
    val bindings = defaultBindings(spec, library, FlexBindingStore.load(context, preset.id), share)
    val key = ThumbKey(spec, bindings, library, FlexPosterStyles.stamp(spec.style.posterStyleId))
    thumbCache.get(key)?.let { return it }
    return thumbLock.withLock {
        thumbCache.get(key) ?: run {
            val content = loadBoundContent(context, spec, bindings, library, workoutViewModel, streakViewModel)
            val bound = spec.bound(bindings)
            val assets = loadFlexAssets(context, bound, content, backgroundMax = 480, imageMax = 360)
            FlexExport.render(fittedTo(bound, content, assets), content, assets, short = THUMB_SHORT)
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
            if (spec.layout == null) FlexPainter.autoAlign(spec, content, assets, rescale = false).spec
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
