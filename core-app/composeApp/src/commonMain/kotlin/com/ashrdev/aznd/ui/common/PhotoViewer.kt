package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import com.ashrdev.aznd.ui.theme.Space

@Composable
fun PhotoViewerDialog(uriString: String, onDismiss: () -> Unit) {
    val actions = rememberMediaActions()
    val scope = rememberCoroutineScope()
    val load = rememberPhotoLoad(uriString, maxDimension = 2000)
    val bitmap = load.bitmap
    if (bitmap == null && !load.loading) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        PhotoBackdrop()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) Column(
                modifier = Modifier.padding(horizontal = Space.xl, vertical = Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { actions.openInGallery(uriString) }
                )
                Spacer(modifier = Modifier.height(Space.md))
                Text(
                    "Tap the photo to open it in your gallery",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
                Spacer(modifier = Modifier.height(Space.lg))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Button(onClick = {
                        scope.launch { actions.saveToDevice(uriString) }
                    }) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Save to device")
                    }
                    FilledTonalButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(modifier = Modifier.width(Space.sm))
                        Text("Close")
                    }
                }
            }
        }
    }
}

/**
 * What sits behind a full-screen photo: the page, blurred and dimmed enough that none of its text
 * shows through next to the photo's hint and buttons. Without blur support it is dimmed harder.
 */
@Composable
fun PhotoBackdrop() {
    BlurBehindDialog(radius = 28.dp, dim = 0.65f, dimWithoutBlur = 0.88f)
}
