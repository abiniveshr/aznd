package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyPickedInto
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.pickCameraPhoto
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.pickedName
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.launch

/**
 * iOS: the camera button opens the system camera (FileKit) and the files button the photo library. There is no crop screen:
 * the picture is copied uncropped (aspect and output size are not applied) into `<dataDir>/picked_images` and handed back as a `file:///` uri.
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
        fun pick(camera: Boolean) {
            scope.launch {
                val source = (if (camera) pickCameraPhoto() else pickFile(FileKitType.Image)) ?: return@launch
                val copied = copyPickedInto(source, joinPath(services.files.dataDir, "picked_images"), "picked", cleanExtension(source.pickedName()))
                if (copied != null) latest(fileUri(copied)) else services.toaster.show("Couldn't read that image")
            }
        }
        ImageSources(camera = { pick(true) }, files = { pick(false) })
    }
}
