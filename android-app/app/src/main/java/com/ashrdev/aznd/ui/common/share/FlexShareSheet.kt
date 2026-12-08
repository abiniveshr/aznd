@file:OptIn(ExperimentalMaterial3Api::class)

package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.ashrdev.aznd.ui.common.saveImageToDevice
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.OutlinedButton
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** The preview is drawn once at this short side, whatever size is picked for the export. */
private const val PREVIEW_SHORT = 720

/** A playing preview skips a frame that is more than this late (ms), so slow phones keep the video's timing. */
private const val LATE_MS = 40L

/** How tall the small preview in the sheet is. */
private val PREVIEW_HEIGHT = 200.dp

/** The file made for one size and format, so Share, Save and Copy one after the other draw the poster only once. */
private class MadeFile(val short: Int, val format: FlexImageFormat, val video: Boolean, val file: File)

/**
 * True when the poster shows a picture of the person's: a photo background, or a photo card (on) that has one. Such a poster
 * exports as a JPG by default.
 */
internal fun flexShowsPhoto(spec: FlexSpec, content: FlexContent): Boolean {
    val style = spec.style
    if (style.bgMode == FlexBgMode.PHOTO && (style.photoUri ?: content.photoUri) != null) return true
    return spec.blocks.any { b ->
        b.enabled && b.type == FlexBlockType.PHOTO && !b.isEmptyPhoto() &&
            (b.keys?.firstOrNull() ?: content.forBlock(b.id).photoUri) != null
    }
}

/** Why a poster with an empty card (a card that needs data and has none) is not shared. */
internal const val FLEX_EMPTY_CARDS_MESSAGE = "Fill in or remove the empty cards before sharing."

/**
 * The share sheet, opened by Share in the Use screen's top bar: a small preview of the poster as it will be exported, the
 * image size (the length of its shorter side) and format, and what to do with it: Share, Save to gallery or Copy to
 * clipboard. The format starts as JPG for a poster with a photo, else PNG; the size (shorter side) is under Advanced. Every
 * file made is also kept on the Saved page ([FlexSavedImages.keepFile], [onKept] says it was added; with [baseSpec] the preset's
 * spec and the [bindings] go beside it, so the Saved page can open the poster again) and the choices behind the poster
 * ([bindings]) are remembered as the next defaults of preset [presetId].
 *
 * [spec] is the poster as laid out on the Use screen (already fitted to [content]); it is drawn as it is. A poster with an
 * empty card is not shared: the editor asks what to do about empty cards before it opens this sheet, and the sheet closes
 * itself with a note if one is still there.
 */
@Composable
internal fun FlexShareSheet(
    spec: FlexSpec,
    content: FlexContent,
    presetId: Long,
    bindings: FlexBindings,
    onKept: () -> Unit,
    onDismiss: () -> Unit,
    /** False when the poster was shared from a screen: nothing is remembered between such shares. */
    rememberChoices: Boolean = true,
    /** The name of the preset, stored with each picture so it can be made again (see [FlexSavedImages.keepFile]). */
    presetName: String = "",
    /** The preset's own spec the poster was drawn from (the layout and look without the data choices); null stores nothing to make it again from. */
    baseSpec: FlexSpec? = null
) {
    val context = LocalContext.current
    // Safety net: the editor does not open this sheet for a poster with an empty card.
    if (spec.blocks.any { it.enabled && it.isEmptyPhoto() }) {
        LaunchedEffect(Unit) {
            Toast.makeText(context, FLEX_EMPTY_CARDS_MESSAGE, Toast.LENGTH_LONG).show()
            onDismiss()
        }
        return
    }
    val scope = rememberCoroutineScope()
    var short by rememberSaveable { mutableStateOf(FLEX_EXPORT_SIZES.first()) }
    // A poster with a photo is a JPG by default (photos are smaller that way); one without stays a PNG (sharp text and edges).
    val showsPhoto = remember(spec, content) { flexShowsPhoto(spec, content) }
    var formatName by rememberSaveable { mutableStateOf((if (showsPhoto) FlexImageFormat.JPG else FlexImageFormat.PNG).name) }
    val format = FlexImageFormat.entries.firstOrNull { it.name == formatName } ?: FlexImageFormat.PNG
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var made by remember { mutableStateOf<MadeFile?>(null) }
    /** What is stored next to each picture so the Saved page can open it in the editor again; null when the caller gave no spec. */
    val source = remember(presetId, presetName, baseSpec, bindings) {
        baseSpec?.let { FlexSavedSource(presetId, presetName, it, bindings) }
    }

    // A poster with a video in it exports as an MP4 by default (PNG / JPG still give a still of its first frame),
    // and its preview can be played.
    val videoUri = remember(spec, content) { FlexVideo.videoOf(spec, content) }
    var asVideoSaved by rememberSaveable { mutableStateOf(true) }
    val asVideo = videoUri != null && asVideoSaved
    var playing by remember(spec, content) { mutableStateOf(false) }
    var liveFrame by remember(spec, content) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(playing, spec, content, videoUri) {
        if (!playing || videoUri == null) {
            liveFrame = null
            return@LaunchedEffect
        }
        withContext(Dispatchers.Default) {
            val assets = runCatching { loadFlexAssets(context, spec, content) }.getOrNull() ?: return@withContext
            val still = assets.images[videoUri] ?: return@withContext
            val plan = FlexPainter.plan(spec, content, assets)
            // Plays in a loop until paused; frames that come too late are skipped so the timing stays right.
            while (isActive) {
                val reader = runCatching { VideoFrameReader(context, videoUri.toUri(), still.width, still.height) }.getOrNull()
                    ?: break
                try {
                    val start = System.nanoTime()
                    while (isActive) {
                        val (frame, pts) = runCatching { reader.next() }.getOrNull() ?: break
                        val dueMs = pts / 1000 - (System.nanoTime() - start) / 1_000_000
                        if (dueMs < -LATE_MS) continue
                        if (dueMs > 0) delay(dueMs)
                        liveFrame = FlexExport.render(
                            spec, content, FlexVideo.withFrame(assets, videoUri, frame), short = PREVIEW_SHORT, plan = plan
                        )
                    }
                } finally {
                    reader.close()
                }
            }
        }
        playing = false
    }

    var previewFailed by remember(spec, content) { mutableStateOf(false) }
    val preview by produceState<Bitmap?>(null, spec, content) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val assets = loadFlexAssets(context, spec, content)
                FlexExport.render(spec, content, assets, short = PREVIEW_SHORT)
            }.getOrNull()
        }
        previewFailed = value == null
    }

    /** Makes (or reuses) the file for the picked size and format, then hands its uri to [then]. */
    fun export(then: suspend (Uri) -> Unit) {
        if (busy) return
        busy = true
        val wantShort = short
        val wantFormat = format
        val wantVideo = asVideo
        scope.launch {
            val reuse = made?.takeIf {
                it.short == wantShort && it.video == wantVideo && (wantVideo || it.format == wantFormat) && it.file.exists()
            }
            val file = try {
                reuse?.file ?: if (wantVideo && videoUri != null) withContext(Dispatchers.Default) {
                    progress = 0f
                    runCatching {
                        val assets = loadFlexAssets(context, spec, content, imageMax = maxOf(720, minOf(wantShort, FlexVideo.MAX_SHORT) / 2))
                        val written = FlexVideo.export(context, spec, content, assets, videoUri, wantShort) { p -> progress = p }
                        if (written != null) {
                            FlexSavedImages.keepFile(context, written, source)
                            if (rememberChoices) FlexBindingStore.save(context, presetId, bindings)
                        }
                        written
                    }.getOrNull()
                } else withContext(Dispatchers.Default) {
                    runCatching {
                        val assets = loadFlexAssets(
                            context, spec, content,
                            backgroundMax = maxOf(1400, wantShort),
                            imageMax = maxOf(720, wantShort / 2)
                        )
                        val bitmap = FlexExport.render(
                            spec, content, assets, short = wantShort, opaque = wantFormat == FlexImageFormat.JPG
                        )
                        try {
                            val written = FlexExport.write(context, bitmap, wantFormat)
                            if (written != null) {
                                FlexSavedImages.keepFile(context, written, source)
                                if (rememberChoices) FlexBindingStore.save(context, presetId, bindings)
                            }
                            written
                        } finally {
                            bitmap.recycle()
                        }
                    }.getOrNull()
                }
            } finally {
                busy = false
                progress = null
            }
            if (file == null) {
                Toast.makeText(context, if (wantVideo) "Couldn't make the video" else "Couldn't make the image", Toast.LENGTH_SHORT).show()
            } else {
                if (reuse == null) {
                    made = MadeFile(wantShort, wantFormat, wantVideo, file)
                    onKept()
                }
                then(FlexExport.uriOf(context, file))
            }
        }
    }

    // The format choices: the MP4 first when the poster has a video (the others are then stills of its first frame).
    val formats = remember(videoUri != null) {
        buildList<Pair<String, FlexImageFormat?>> {
            if (videoUri != null) add("MP4" to null)
            FlexImageFormat.entries.forEach { f -> add((if (videoUri != null) "${f.label} still" else f.label) to f) }
        }
    }
    val chosenFormat = formats.firstOrNull { it.second == if (asVideo) null else format } ?: formats.first()

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = Space.lg, end = Space.lg, bottom = Space.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PREVIEW_HEIGHT),
                contentAlignment = Alignment.Center
            ) {
                val bmp = liveFrame ?: preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Poster preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PREVIEW_HEIGHT)
                    )
                    if (videoUri != null) {
                        IconButton(
                            onClick = { playing = !playing },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(56.dp)
                                .background(Color.Black.copy(alpha = if (playing) 0.25f else 0.55f), CircleShape)
                        ) {
                            Icon(
                                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                } else if (previewFailed) {
                    Text(
                        "Couldn't draw the preview. Sharing may still work; try it, or go back and change the poster.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }

            FlexFieldLabel("Format")
            FlexSegmented(formats, chosenFormat, { it.first }) { picked ->
                val f = picked.second
                if (f == null) {
                    asVideoSaved = true
                } else {
                    formatName = f.name
                    asVideoSaved = false
                }
            }

            FlexFoldSection(title = "Advanced", summary = "Size: $short px") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FlexFieldLabel("Size (shorter side, px)")
                    com.ashrdev.aznd.ui.common.InfoButton(
                        "The biggest size takes longer to make and needs more memory. If it fails, pick a smaller one.\n\n" +
                            "Videos are made at up to ${FlexVideo.MAX_SHORT} px (most phones can't encode more).",
                        title = "Size"
                    )
                }
                FlexSegmented(FLEX_EXPORT_SIZES, short, { it.toString() }) { picked -> short = picked }
                val bmp = preview
                if (bmp != null) {
                    val ratio = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                    // Remembered: the video size asks the phone's encoders, which is too slow for every recomposition.
                    val (w, h) = remember(ratio, short, asVideo) {
                        if (asVideo) {
                            FlexVideo.videoSize(1f, ratio, short)
                        } else if (ratio >= 1f) short to (short * ratio).roundToInt() else (short / ratio).roundToInt() to short
                    }
                    Text(
                        "$w × $h px",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (busy) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    val p = progress
                    Text(
                        if (p != null) "Making the video… ${(p * 100).roundToInt()}%" else "Making the image…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Button(
                onClick = { export { uri -> FlexExport.share(context, uri) } },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Share") }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { export { uri -> saveImageToDevice(context, uri) } },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Save to gallery", maxLines = 1) }
                OutlinedButton(
                    onClick = {
                        export { uri ->
                            FlexExport.copyToClipboard(context, uri)
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Copy to clipboard", maxLines = 1) }
            }
        }
    }
}
