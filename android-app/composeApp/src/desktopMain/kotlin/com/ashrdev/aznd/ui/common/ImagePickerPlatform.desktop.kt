package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyIntoFolder
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.pickFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Desktop has no camera and no crop screen: both buttons open the native image chooser, and the chosen file is copied
 * (uncropped, aspect and output size are not applied) into `<dataDir>/picked_images` and handed back as a `file:///` uri.
 */
@Composable
actual fun rememberImageSources(
    aspect: Pair<Float, Float>?,
    outputWidth: Int,
    outputHeight: Int,
    onImagePicked: (String) -> Unit
): ImageSources {
    val scope = rememberCoroutineScope()
    val services = currentAppServices()
    val latest by rememberUpdatedState(onImagePicked)
    return remember(scope, services) {
        val pick = {
            scope.launch {
                val source = pickFile(FileKitType.Image) ?: return@launch
                val copied = withContext(Dispatchers.IO) {
                    copyIntoFolder(source, File(services.files.dataDir, "picked_images"), "picked", cleanExtension(source.name))
                }
                if (copied != null) latest(fileUri(copied)) else services.toaster.show("Couldn't read that image")
                Unit
            }
            Unit
        }
        ImageSources(camera = pick, files = pick)
    }
}
