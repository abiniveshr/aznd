package com.ashrdev.aznd.ui.common

import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.components.AlertDialog
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---------------------------------------------------------------- picker

class MediaPicker internal constructor(private val request: () -> Unit) {
    fun launch() = request()
}

/**
 * Take a photo, record a video, or pick either from the gallery. Whatever is chosen ends up as our
 * own file (see MediaFiles) and is handed to [onPicked] with whether it is a video. No cropping:
 * this is for quick captures during a workout. [prefix] starts the stored file name.
 */
@Composable
fun rememberMediaPicker(prefix: String = "media", onPicked: (uri: String, isVideo: Boolean) -> Unit): MediaPicker {
    var chooser by remember { mutableStateOf(false) }
    val sources = rememberMediaSources(prefix, onPicked)

    if (chooser) {
        AlertDialog(
            onDismissRequest = { chooser = false },
            title = { Text("Add photo or video") },
            text = {
                Column {
                    ChooserRow(Icons.Default.PhotoCamera, "Take photo") {
                        chooser = false
                        sources.takePhoto()
                    }
                    ChooserRow(Icons.Default.Videocam, "Record video") {
                        chooser = false
                        sources.recordVideo()
                    }
                    ChooserRow(Icons.Default.PhotoLibrary, "Choose from gallery") {
                        chooser = false
                        sources.gallery()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooser = false }) { Text("Cancel") } }
        )
    }
    return remember { MediaPicker { chooser = true } }
}

@Composable
private fun ChooserRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = Space.md, horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Icon(icon, contentDescription = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

// ---------------------------------------------------------------- video player

/**
 * A video that starts PAUSED: its first frame shows with a play button, and nothing plays until
 * the button is pressed. Tapping a playing video pauses it (the play button comes back); it also
 * stops at the end. Uses the platform VideoView, so no player library is needed.
 */
@Composable
fun VideoPlayer(uri: String, modifier: Modifier = Modifier) {
    val poster = rememberPhotoLoad(uri, maxDimension = 1600).bitmap
    var playing by remember(uri) { mutableStateOf(false) }
    var started by remember(uri) { mutableStateOf(false) }
    val ratio = poster?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
    Box(
        modifier = modifier.then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val view = VideoSurface(uri, onCompleted = { playing = false }, modifier = Modifier.fillMaxSize())
        // Until it is first played the surface is black, so the first frame is drawn over it.
        if (!started && poster != null) {
            Image(poster, contentDescription = "Video", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        // Taps on the platform view itself are unreliable, so a see-through layer takes them.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (playing) {
                        view.pause()
                        playing = false
                    }
                }
        )
        if (!playing) {
            IconButton(
                onClick = {
                    view.start()
                    playing = true
                    started = true
                },
                modifier = Modifier
                    .size(64.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(40.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- thumbnails and viewers

/** A square thumbnail of a photo or video (videos get a small play badge). [shape] defaults to 8 dp rounding. */
@Composable
fun MediaThumb(
    uri: String,
    size: Dp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    onClick: () -> Unit
) {
    val bitmap = rememberPhotoLoad(uri, maxDimension = 320).bitmap
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (selected) Modifier.border(4.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (isVideoUri(uri)) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Video",
                tint = Color.White,
                // About 40 % of the thumbnail, snapped to the 4 dp grid.
                modifier = Modifier
                    .size((((size.value * 0.4f) / 4f).roundToInt().coerceAtLeast(3) * 4).dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            )
        }
    }
}

/** A photo or a video (paused until played) at its own aspect ratio, clipped to rounded corners. */
@Composable
fun MediaView(uri: String, modifier: Modifier = Modifier, maxDimension: Int = 2000) {
    if (isVideoUri(uri)) {
        VideoPlayer(uri, modifier.clip(RoundedCornerShape(16.dp)))
    } else {
        val load = rememberPhotoLoad(uri, maxDimension)
        val bitmap = load.bitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Photo",
                contentScale = ContentScale.Fit,
                modifier = modifier.clip(RoundedCornerShape(16.dp))
            )
        } else if (!load.loading) {
            Text("Couldn't load it.", color = Color.White)
        }
    }
}

/**
 * Full-screen photo or video with Save to device, an optional Delete, and Close. A video starts
 * paused. Tapping outside the media closes it.
 */
@Composable
fun MediaViewerDialog(uri: String, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null) {
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PhotoBackdrop()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(horizontal = Space.xl, vertical = Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MediaView(uri, Modifier.weight(1f, fill = false))
                Spacer(modifier = Modifier.height(Space.xl))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    FilledTonalButton(onClick = { scope.launch { actions.saveToDevice(uri) } }) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Save to device")
                    }
                    if (onDelete != null) {
                        FilledTonalButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(Space.sm))
                            Text("Delete")
                        }
                    }
                    FilledTonalButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
        }
    }
}

/**
 * The workout's own photo or video, with everything to change it: Add (take a photo, record a
 * video, or pick from the gallery), Remove, Save to device, and the [pool] of photos / videos
 * taken on this workout's sets — tapping one makes it the workout's. Used by the running workout
 * and the summary screen.
 */
@Composable
fun WorkoutMediaDialog(
    current: String?,
    pool: List<String>,
    onAssign: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PhotoBackdrop()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(horizontal = Space.xl, vertical = Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (current != null) {
                    MediaView(current, Modifier.weight(1f, fill = false))
                } else {
                    Text("No photo or video for this workout yet", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(modifier = Modifier.height(Space.lg))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    FilledTonalButton(onClick = onAdd) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text(if (current == null) "Add" else "Change")
                    }
                    if (current != null) {
                        FilledTonalButton(onClick = { scope.launch { actions.saveToDevice(current) } }) {
                            Icon(Icons.Default.Download, contentDescription = "Save to device")
                        }
                        FilledTonalButton(
                            onClick = onRemove,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove")
                        }
                    }
                    FilledTonalButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                if (pool.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(Space.lg))
                    Text(
                        "From this workout's sets — tap to use for the whole workout",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Spacer(modifier = Modifier.height(Space.sm))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm)
                    ) {
                        pool.forEach { uri ->
                            MediaThumb(uri, size = 72.dp, selected = uri == current, onClick = { onAssign(uri) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * A set's photos and videos, full screen and swipeable (a video starts paused), opening on [start]. Save to device,
 * Delete (the one showing), Add (another photo or video, through the picker) and Close. "2 / 3" shows when there are
 * several. Tapping outside the media closes it.
 */
@Composable
fun MediaGalleryDialog(
    uris: List<String>,
    start: Int,
    onDismiss: () -> Unit,
    onDelete: (index: Int) -> Unit,
    onAdd: () -> Unit
) {
    if (uris.isEmpty()) return
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = start.coerceIn(0, uris.lastIndex)) { uris.size }
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PhotoBackdrop()
        androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .arrowKeyPaging(pager, scope)
                .focusRequester(keyFocus)
                .focusable()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.padding(vertical = Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.xl),
                    pageSpacing = Space.lg
                ) { page ->
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                        MediaView(uris[page])
                    }
                }
                if (uris.size > 1) {
                    Spacer(modifier = Modifier.height(Space.md))
                    Text(
                        "${pager.currentPage + 1} / ${uris.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
                Spacer(modifier = Modifier.height(Space.xl))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    FilledTonalButton(onClick = onAdd) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = "Add photo or video")
                    }
                    FilledTonalButton(onClick = {
                        uris.getOrNull(pager.currentPage)?.let { u -> scope.launch { actions.saveToDevice(u) } }
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Save to device")
                    }
                    FilledTonalButton(
                        onClick = { onDelete(pager.currentPage) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                    }
                    FilledTonalButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }
        }
    }
}
