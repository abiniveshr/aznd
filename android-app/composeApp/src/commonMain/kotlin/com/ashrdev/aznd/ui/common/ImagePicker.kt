package com.ashrdev.aznd.ui.common

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ashrdev.aznd.ui.components.AlertDialog

class ImagePicker internal constructor(private val request: () -> Unit) {
    fun launch() = request()
}

// NOTE: UCrop needs androidx.exifinterface:exifinterface declared explicitly in build.gradle,
// otherwise cropping fails with NoClassDefFoundError (this was the original "photo vanishes" bug).
/** [onImagePicked] gets the uri string of the cropped image. */
@Composable
fun rememberImagePicker(
    aspect: Pair<Float, Float>? = null,
    outputWidth: Int = 1600,
    outputHeight: Int = 1600,
    onImagePicked: (String) -> Unit
): ImagePicker {
    var showChooser by remember { mutableStateOf(false) }
    val sources = rememberImageSources(aspect, outputWidth, outputHeight, onImagePicked)

    if (showChooser) {
        AlertDialog(
            onDismissRequest = { showChooser = false },
            title = { Text("Add image") },
            text = { Text("Choose a source") },
            confirmButton = {
                TextButton(onClick = {
                    showChooser = false
                    sources.camera()
                }) { Text("Camera") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showChooser = false
                    sources.files()
                }) { Text("Files") }
            }
        )
    }

    return remember { ImagePicker(request = { showChooser = true }) }
}
