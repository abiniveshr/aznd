package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.components.OutlinedTextField
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The sample content of every style picture and of the style editor: each text is the name of what it is (title "Title", kicker
 * "Kicker", list items "List item", stat labels "Label", values "Value", the note "Body text"), made from [base] (the
 * ordinary sample, so graphs, calendars and photos keep their pictures). Lists have 2 or 3 items, stats 3. Hero numbers are
 * the placeholder 123. Text the painter builds itself (a set line "20 kg x 10", "Longest run: ...", the date of a lift) stays
 * as it is; the workout plan card's detail texts are literally "Detail".
 */
internal fun flexTitleSampleContent(base: FlexContent): FlexContent = base.copy(
    kicker = "Kicker",
    title = "Title",
    subtitle = "Subtitle",
    dateText = "Date",
    streaks = listOf(
        FlexStreakItem(1L, "List item", 123, 0),
        FlexStreakItem(2L, "List item", 123, 0),
        FlexStreakItem(3L, "List item", 123, 0)
    ),
    lifts = listOf(
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis()),
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis()),
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis())
    ),
    exercises = listOf(
        FlexExerciseItem("List item", listOf(FlexSetLine(20.0, 10), FlexSetLine(20.0, 8)), bestIndex = 0),
        FlexExerciseItem("List item", listOf(FlexSetLine(20.0, 10), FlexSetLine(20.0, 8)), bestIndex = 0)
    ),
    workoutPlan = listOf(
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail"),
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail"),
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail")
    ),
    stats = listOf(
        FlexStat("Label", "Value"),
        FlexStat("Label", "Value"),
        FlexStat("Label", "Value")
    ),
    dayNote = "Body text",
    parts = emptyMap()
)

/**
 * The pictures of a style: a sample poster (a title, stats, list items and a note with the watermark, all in the title-only sample of
 * [flexTitleSampleContent], on the Midnight look, or on the look given) drawn in the style, or without one ([posterStyleId] null = Plain).
 * Shared by the Styles page and the Style row of the Look page.
 * Drawn one at a time on Dispatchers.Default; a small cache by (poster style, when it was saved, what the poster style's runtime says, size)
 * keeps the last few, so a screenful scrolls without drawing again.
 */
internal object FlexStyleThumbs {
    /** The size of a Styles page picture (its shorter side, pixels). */
    const val LIST_SHORT = 320

    /** The size of a Style chip picture. */
    const val CHIP_SHORT = 160

    private data class Key(val posterStyleId: String?, val updatedAt: Long, val stamp: Long, val short: Int, val look: FlexStyle?)

    private val cache = LruCache<Key, Bitmap>(24)
    private val gate = Mutex()

    /**
     * The picture, or null when it could not be drawn. [updatedAt] is the poster style's own, so a saved change draws again. A chip
     * reuses a bigger picture of the same poster style when there is one. Cancels while it waits for its turn.
     */
    suspend fun get(context: Context, posterStyleId: String?, updatedAt: Long, short: Int, look: FlexStyle? = null): Bitmap? =
        withContext(Dispatchers.Default) {
            gate.withLock {
                val stamp = FlexPosterStyles.stamp(posterStyleId)
                val shown = look?.let { lookOf(it) }
                val key = Key(posterStyleId, updatedAt, stamp, short, shown)
                cache.get(key)?.let { return@withLock it }
                if (short < LIST_SHORT) cache.get(Key(posterStyleId, updatedAt, stamp, LIST_SHORT, shown))?.let { return@withLock it }
                val bitmap = runCatching { render(context.applicationContext, posterStyleId, short, shown) }.getOrNull()
                if (bitmap != null) cache.put(key, bitmap)
                bitmap
            }
        }

    /**
     * The part of a poster's style a sample shows: its colours, background, panels and font scale, in the portrait shape, with a
     * photo background drawn as its gradient (a sample never loads the person's photo). The key of the cache, so a changed look draws again.
     */
    fun lookOf(st: FlexStyle): FlexStyle = st.copy(
        aspect = FlexAspect.PORTRAIT,
        bgMode = if (st.bgMode == FlexBgMode.PHOTO) FlexBgMode.GRADIENT else st.bgMode,
        photoUri = null,
        layoutMode = FlexLayoutMode.SPLIT,
        moduleScale = FLEX_MODULE_DEFAULT,
        moduleScaleSet = false,
        font = FlexFont.SANS,
        watermark = true,
        watermarkText = "aznd",
        posterStyleId = null
    )

    private suspend fun render(context: Context, posterStyleId: String?, short: Int, look: FlexStyle?): Bitmap {
        val content = flexTitleSampleContent(FlexSampleContent.forSubject(FlexSampleContent.load(context), FlexPreset.SESSION))
        val spec = sampleSpec(content, posterStyleId, look)
        val assets = loadFlexAssets(context, spec, content, backgroundMax = 240, imageMax = 200)
        return FlexExport.render(fittedTo(spec, content, assets), content, assets, short = short)
    }

    /** A poster that shows the text roles a style changes: title, stats, list items and details, body and the watermark. */
    private fun sampleSpec(content: FlexContent, posterStyleId: String?, look: FlexStyle?): FlexSpec {
        val wanted = listOf(
            FlexBlock(id = 0, type = FlexBlockType.HEADER),
            FlexBlock(id = 0, type = FlexBlockType.WORKOUT_STATS, stat = FlexWorkoutStat.SESSION, flag = false),
            FlexBlock(id = 0, type = FlexBlockType.WORKOUT_PLAN, limit = 2),
            FlexBlock(id = 0, type = FlexBlockType.TEXT, text = "Body text")
        ).filter { content.has(it.type) }
        val blocks = wanted.mapIndexed { i, b -> b.copy(id = i + 1) }
        val style = (look ?: flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT))
            .copy(posterStyleId = posterStyleId, watermark = true, watermarkText = "aznd")
        return FlexSpec(style, blocks)
    }
}

/**
 * A style's sample poster ([posterStyle] null = Plain) on a flat box until it is drawn. A style with its own theme shows it (on the
 * look given, else on the Midnight sample); one without shows [look], the poster's colours.
 */
@Composable
internal fun FlexStyleThumb(posterStyle: FlexPosterStyle?, short: Int, modifier: Modifier, look: FlexStyle? = null) {
    val context = LocalContext.current
    val id = posterStyle?.id
    val stamp = posterStyle?.updatedAt ?: 0L
    // Keyed by the look the sample shows, not the whole style, so a slider that does not change it draws nothing.
    val theme = posterStyle?.theme
    val shown = (if (theme != null) (look ?: flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT)).withThemeOf(theme) else look)
        ?.let { FlexStyleThumbs.lookOf(it) }
    val bitmap by produceState<Bitmap?>(null, id, stamp, short, shown) {
        value = FlexStyleThumbs.get(context, id, stamp, short, shown)
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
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
        }
    }
}

/** One choice of the Look page's Style row: the style's picture with its name, ringed when [selected]. [posterStyle] null = Plain. */
@Composable
internal fun FlexStyleChip(label: String, posterStyle: FlexPosterStyle?, selected: Boolean, look: FlexStyle?, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlexStyleThumb(
            posterStyle,
            FlexStyleThumbs.CHIP_SHORT,
            Modifier
                .size(width = 52.dp, height = 64.dp)
                .border(if (selected) 2.dp else 1.dp, ring, MaterialTheme.shapes.small),
            look
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(60.dp)
        )
    }
}

private const val UI_PREFS = "flex_styles_ui"
private const val KEY_NOTE_DISMISSED = "note_dismissed"

/**
 * The Styles page (poster styles, FlexPosterStyle): the built-in styles and the person's own, each with a picture of a sample poster in it, its name, a
 * "Built in" tag and a one-line summary. Plain (no style) is not listed. Tapping a row opens the editor ([onEdit]); the row's
 * menu has Edit, Duplicate, Rename, Reset (built-in only) and Delete (own only). A note at the top says styles are for
 * advanced users; it can be dismissed for good. [refreshKey] changes when a style was saved, [onChanged] says the stored
 * styles changed here (duplicate, rename, reset, delete).
 */
@Composable
internal fun FlexStylesPage(bottom: Dp, refreshKey: Int, onEdit: (FlexPosterStyle) -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { FlexPosterStyleStore(context) }
    val prefs = remember { context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE) }
    var posterStyles by remember { mutableStateOf<List<FlexPosterStyle>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var noteShown by remember { mutableStateOf(!prefs.getBoolean(KEY_NOTE_DISMISSED, false)) }
    var renaming by remember { mutableStateOf<FlexPosterStyle?>(null) }
    var deleting by remember { mutableStateOf<FlexPosterStyle?>(null) }
    var resetting by remember { mutableStateOf<FlexPosterStyle?>(null) }

    LaunchedEffect(refreshKey, retry) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                store.ensureShipped()
                store.all()
            }.getOrNull()
        }
        if (loaded == null) {
            failed = true
        } else {
            failed = false
            posterStyles = loaded
        }
    }

    val list = posterStyles
    if (list == null || list.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.Center) {
            if (failed || list != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text("Couldn't load styles", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { retry++ }) { Text("Try again") }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (noteShown) {
                item(key = "note") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = Space.md, top = Space.xs, bottom = Space.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(Space.md))
                            Text(
                                "Styles are for advanced users. A style changes text, font, decorations and, if you give it a theme, " +
                                    "colours; it never moves tiles. Duplicate a built-in to start your own.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                noteShown = false
                                prefs.edit().putBoolean(KEY_NOTE_DISMISSED, true).apply()
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss note")
                            }
                        }
                    }
                }
            }
            items(list, key = { it.id }) { posterStyle ->
                StyleRow(
                    posterStyle = posterStyle,
                    onOpen = { onEdit(posterStyle) },
                    onDuplicate = {
                        scope.launch {
                            val copy = withContext(Dispatchers.IO) { runCatching { store.duplicate(posterStyle.id) }.getOrNull() }
                            onChanged()
                            Toast.makeText(
                                context,
                                if (copy != null) "Copied as ${copy.name}" else "Couldn't copy the style",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onRename = { renaming = posterStyle },
                    onReset = { resetting = posterStyle },
                    onDelete = { deleting = posterStyle }
                )
            }
        }
    }

    renaming?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        val blank = text.isBlank()
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename style") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (blank) {
                        Text("A style needs a name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !blank,
                    onClick = {
                        val name = text.trim()
                        renaming = null
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { store.save(target.copy(name = name)) } }
                            onChanged()
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } }
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("The style and its pictures are removed. Posters that use it go back to Plain.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { store.delete(target.id) } }
                        onChanged()
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } }
        )
    }
    resetting?.let { target ->
        AlertDialog(
            onDismissRequest = { resetting = null },
            title = { Text("Reset \"${target.name}\"?") },
            text = { Text("The style goes back to the design it came with. Your changes to it are lost.") },
            confirmButton = {
                TextButton(onClick = {
                    resetting = null
                    scope.launch {
                        val done = withContext(Dispatchers.IO) { runCatching { store.reset(target.id) }.getOrNull() }
                        onChanged()
                        Toast.makeText(
                            context,
                            if (done != null) "Style reset" else "Couldn't reset the style",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { resetting = null }) { Text("Keep") } }
        )
    }
}

/** "Space Mono · Own theme · 10 text styles · 4 decorations". */
private fun posterStyleSummary(posterStyle: FlexPosterStyle): String {
    val styles = posterStyle.roles.size
    val decorations = posterStyle.elements.size
    return listOf(
        posterStyle.font?.label ?: "Plain's font",
        if (posterStyle.theme != null) "Own theme" else "Poster's colours",
        if (styles == 1) "1 text style" else "$styles text styles",
        if (decorations == 1) "1 decoration" else "$decorations decorations"
    ).joinToString(" · ")
}

@Composable
private fun StyleRow(
    posterStyle: FlexPosterStyle,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Space.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlexStyleThumb(
                posterStyle,
                FlexStyleThumbs.LIST_SHORT,
                Modifier.size(width = 84.dp, height = 96.dp)
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(posterStyle.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (posterStyle.isShipped) {
                    Spacer(modifier = Modifier.height(Space.xs))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            "Built in",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(Space.xs))
                Text(
                    posterStyleSummary(posterStyle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = {
                        menu = false
                        onOpen()
                    })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                        menu = false
                        onDuplicate()
                    })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = {
                        menu = false
                        onRename()
                    })
                    if (posterStyle.isShipped) {
                        val original = posterStyle.shippedKey?.let { FlexPosterStyles.shippedByKey(it) }
                        val changed = original == null || !original.sameDesign(posterStyle)
                        DropdownMenuItem(
                            text = { Text(if (changed) "Reset to original" else "Reset (already original)") },
                            enabled = changed,
                            onClick = {
                                menu = false
                                onReset()
                            }
                        )
                    } else {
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
