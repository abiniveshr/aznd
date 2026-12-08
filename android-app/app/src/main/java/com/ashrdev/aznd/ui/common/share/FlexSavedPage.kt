package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ashrdev.aznd.ui.common.saveImageToDevice
import com.ashrdev.aznd.ui.components.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.ashrdev.aznd.ui.theme.Space

/**
 * The Saved page: every card that was shared or saved from Flex, newest first, as a grid of small pictures.
 * Tap one to see it large (share, save to the gallery, delete, and Edit again when the picture has what it was made from beside it,
 * see [FlexSavedImages.sourceOf]; [onEditAgain] opens it in the editor, null shows no such button). [refreshKey] changes when a card was added.
 */
@Composable
internal fun FlexSavedPage(bottom: Dp, refreshKey: Int, onEditAgain: ((FlexSavedSource) -> Unit)? = null) {
    val context = LocalContext.current
    var localKey by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<File?>(null) }
    val files by produceState<List<File>?>(null, refreshKey, localKey) {
        value = withContext(Dispatchers.IO) { FlexSavedImages.list(context) }
    }
    val list = files

    if (list == null) {
        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (list.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = Space.xxl, end = Space.xxl, bottom = bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Space.md))
            Text(
                "Cards you share or save show up here",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.md, end = Space.md, top = Space.lg, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            items(list, key = { it.absolutePath }) { file ->
                SavedThumb(file, modifier = Modifier.clickable { open = file })
            }
        }
    }

    open?.let { file ->
        SavedViewer(
            file = file,
            onEditAgain = onEditAgain,
            onDismiss = { open = null },
            onDeleted = {
                open = null
                localKey++
            }
        )
    }
}

@Composable
private fun SavedThumb(file: File, modifier: Modifier) {
    val key = file.absolutePath
    val bitmap by produceState<Bitmap?>(thumbCache.get(key), file) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { decodeScaled(file, 320) }?.also { thumbCache.put(key, it) }
        }
    }
    Box(
        modifier = modifier
            .aspectRatio(0.8f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Saved card. Tap to open.",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Small pictures already decoded, so scrolling back does not decode them again. */
private val thumbCache = LruCache<String, Bitmap>(36)

/** One saved card, large, with Share, Save to gallery, Delete and (when it can be made again) Edit again. */
@Composable
private fun SavedViewer(file: File, onEditAgain: ((FlexSavedSource) -> Unit)?, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var askDelete by remember { mutableStateOf(false) }
    var loaded by remember(file) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { decodeScaled(file, 1600) }
        loaded = true
    }
    // What the picture was made from, when it was kept with that (a missing or damaged file means no Edit again).
    val source by produceState<FlexSavedSource?>(null, file) {
        value = withContext(Dispatchers.IO) { FlexSavedImages.sourceOf(file) }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Saved card",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = Space.md, end = Space.md, top = Space.xl, bottom = 96.dp)
                )
            } else if (loaded) {
                Text(
                    "Couldn't open this picture. The file may have been removed.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(Space.xl)
                )
            } else {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color.White)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(Space.xs)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(Space.lg),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val again = source
                if (again != null && onEditAgain != null) {
                    TextButton(onClick = { onEditAgain(again) }) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Edit again", color = Color.White)
                    }
                }
                IconButton(onClick = { FlexExport.share(context, FlexSavedImages.uriOf(context, file)) }) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                }
                IconButton(onClick = {
                    scope.launch { saveImageToDevice(context, FlexSavedImages.uriOf(context, file)) }
                }) {
                    Icon(Icons.Default.Download, contentDescription = "Save to gallery", tint = Color.White)
                }
                IconButton(onClick = { askDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.White)
                }
            }
        }
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete this picture?") },
            text = { Text("It is removed from the Saved page. Copies you shared or saved to your gallery stay where they are.") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    FlexSavedImages.delete(file)
                    onDeleted()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Keep") } }
        )
    }
}

/** Decodes [file] with its longer side at most about [maxSide] pixels (power-of-two subsampling, cheap on memory). */
private fun decodeScaled(file: File, maxSide: Int): Bitmap? = if (file.name.endsWith(".mp4")) {
    com.ashrdev.aznd.ui.common.MediaFiles.videoFrameOfFile(file, maxSide)
} else runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / (sample * 2) >= maxSide) sample *= 2
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()
