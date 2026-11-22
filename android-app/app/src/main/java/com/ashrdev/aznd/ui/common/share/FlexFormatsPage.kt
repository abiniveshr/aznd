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
 * The pictures of a format: a sample poster (a title, workout stats, exercises, a note and the watermark, on the Midnight look, or on the look given)
 * drawn in the format, or without one ([formatId] null = Plain). Shared by the Formats page and the Style row of the Look page.
 * Drawn one at a time on Dispatchers.Default; a small cache by (format, when it was saved, what the format's runtime says, size)
 * keeps the last few, so a screenful scrolls without drawing again.
 */
internal object FlexFormatThumbs {
    /** The size of a Formats page picture (its shorter side, pixels). */
    const val LIST_SHORT = 320

    /** The size of a Style chip picture. */
    const val CHIP_SHORT = 160

    private data class Key(val formatId: String?, val updatedAt: Long, val stamp: Long, val short: Int, val look: FlexStyle?)

    private val cache = LruCache<Key, Bitmap>(24)
    private val gate = Mutex()

    /**
     * The picture, or null when it could not be drawn. [updatedAt] is the format's own, so a saved change draws again. A chip
     * reuses a bigger picture of the same format when there is one. Cancels while it waits for its turn.
     */
    suspend fun get(context: Context, formatId: String?, updatedAt: Long, short: Int, look: FlexStyle? = null): Bitmap? =
        withContext(Dispatchers.Default) {
            gate.withLock {
                val stamp = FlexFormats.stamp(formatId)
                val shown = look?.let { lookOf(it) }
                val key = Key(formatId, updatedAt, stamp, short, shown)
                cache.get(key)?.let { return@withLock it }
                if (short < LIST_SHORT) cache.get(Key(formatId, updatedAt, stamp, LIST_SHORT, shown))?.let { return@withLock it }
                val bitmap = runCatching { render(context.applicationContext, formatId, short, shown) }.getOrNull()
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
        formatId = null
    )

    private suspend fun render(context: Context, formatId: String?, short: Int, look: FlexStyle?): Bitmap {
        val content = FlexSampleContent.forSubject(FlexSampleContent.load(context), FlexPreset.WORKOUT)
        val spec = sampleSpec(content, formatId, look)
        val assets = loadFlexAssets(context, spec, content, backgroundMax = 240, imageMax = 200)
        return FlexExport.render(fittedTo(spec, content, assets), content, assets, short = short)
    }

    /** A poster that shows the text roles a format styles: title, stats, list items, body and the watermark. */
    private fun sampleSpec(content: FlexContent, formatId: String?, look: FlexStyle?): FlexSpec {
        val wanted = listOf(
            FlexBlock(id = 0, type = FlexBlockType.HEADER),
            FlexBlock(id = 0, type = FlexBlockType.WORKOUT_STATS, limit = 2),
            FlexBlock(id = 0, type = FlexBlockType.EXERCISES, limit = 2),
            FlexBlock(id = 0, type = FlexBlockType.TEXT, text = "Sample note")
        ).filter { content.has(it.type) }
        val blocks = wanted.mapIndexed { i, b -> b.copy(id = i + 1) }
        val style = (look ?: flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT))
            .copy(formatId = formatId, watermark = true, watermarkText = "aznd")
        return FlexSpec(style, blocks)
    }
}

/** A format's sample poster ([format] null = Plain) on a flat box until it is drawn. */
@Composable
internal fun FlexFormatThumb(format: FlexFormat?, short: Int, modifier: Modifier, look: FlexStyle? = null) {
    val context = LocalContext.current
    val id = format?.id
    val stamp = format?.updatedAt ?: 0L
    // Keyed by the look the sample shows, not the whole style, so a slider that does not change it draws nothing.
    val shown = look?.let { FlexFormatThumbs.lookOf(it) }
    val bitmap by produceState<Bitmap?>(null, id, stamp, short, shown) {
        value = FlexFormatThumbs.get(context, id, stamp, short, shown)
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

/** One choice of the Look page's Style row: the format's picture with its name, ringed when [selected]. [format] null = Plain. */
@Composable
internal fun FlexStyleChip(label: String, format: FlexFormat?, selected: Boolean, look: FlexStyle?, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlexFormatThumb(
            format,
            FlexFormatThumbs.CHIP_SHORT,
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

private const val UI_PREFS = "flex_formats_ui"
private const val KEY_NOTE_DISMISSED = "note_dismissed"

/**
 * The Formats page: the built-in formats and the person's own, each with a picture of a sample poster in it, its name, a
 * "Built in" tag and a one-line summary. Plain (no format) is not listed. Tapping a row opens the editor ([onEdit]); the row's
 * menu has Edit, Duplicate, Rename, Reset (built-in only) and Delete (own only). A note at the top says formats are for
 * advanced users; it can be dismissed for good. [refreshKey] changes when a format was saved, [onChanged] says the stored
 * formats changed here (duplicate, rename, reset, delete).
 */
@Composable
internal fun FlexFormatsPage(bottom: Dp, refreshKey: Int, onEdit: (FlexFormat) -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { FlexFormatStore(context) }
    val prefs = remember { context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE) }
    var formats by remember { mutableStateOf<List<FlexFormat>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var noteShown by remember { mutableStateOf(!prefs.getBoolean(KEY_NOTE_DISMISSED, false)) }
    var renaming by remember { mutableStateOf<FlexFormat?>(null) }
    var deleting by remember { mutableStateOf<FlexFormat?>(null) }
    var resetting by remember { mutableStateOf<FlexFormat?>(null) }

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
            formats = loaded
        }
    }

    val list = formats
    if (list == null || list.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.Center) {
            if (failed || list != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text("Couldn't load formats", style = MaterialTheme.typography.bodyMedium)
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
                                "Formats are for advanced users. A format changes text, font and decorations; it never moves " +
                                    "tiles. Duplicate a built-in to start your own.",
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
            items(list, key = { it.id }) { format ->
                FormatRow(
                    format = format,
                    onOpen = { onEdit(format) },
                    onDuplicate = {
                        scope.launch {
                            val copy = withContext(Dispatchers.IO) { runCatching { store.duplicate(format.id) }.getOrNull() }
                            onChanged()
                            Toast.makeText(
                                context,
                                if (copy != null) "Copied as ${copy.name}" else "Couldn't copy the format",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onRename = { renaming = format },
                    onReset = { resetting = format },
                    onDelete = { deleting = format }
                )
            }
        }
    }

    renaming?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        val blank = text.isBlank()
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename format") },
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
                        Text("A format needs a name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
            text = { Text("The format and its pictures are removed. Posters that use it go back to Plain.") },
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
            text = { Text("The format goes back to the design it came with. Your changes to it are lost.") },
            confirmButton = {
                TextButton(onClick = {
                    resetting = null
                    scope.launch {
                        val done = withContext(Dispatchers.IO) { runCatching { store.reset(target.id) }.getOrNull() }
                        onChanged()
                        Toast.makeText(
                            context,
                            if (done != null) "Format reset" else "Couldn't reset the format",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { resetting = null }) { Text("Keep") } }
        )
    }
}

/** "Space Mono · 10 text styles · 4 decorations". */
private fun formatSummary(format: FlexFormat): String {
    val styles = format.roles.size
    val decorations = format.elements.size
    return listOf(
        format.font?.label ?: "Plain's font",
        if (styles == 1) "1 text style" else "$styles text styles",
        if (decorations == 1) "1 decoration" else "$decorations decorations"
    ).joinToString(" · ")
}

@Composable
private fun FormatRow(
    format: FlexFormat,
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
            FlexFormatThumb(
                format,
                FlexFormatThumbs.LIST_SHORT,
                Modifier.size(width = 84.dp, height = 96.dp)
            )
            Spacer(modifier = Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(format.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (format.isShipped) {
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
                    formatSummary(format),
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
                    if (format.isShipped) {
                        val original = format.shippedKey?.let { FlexFormats.shippedByKey(it) }
                        val changed = original == null || !original.sameDesign(format)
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
