package com.ashrdev.aznd.ui.decor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyPickedInto
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.pathFromUri
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.pickedName
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.launch

/** The system photo chooser; the picture is copied into `<dataDir>/picked_images` (a picked file is only temporary) and named by its `file:///` uri. */
@Composable
actual fun rememberDecorImagePicker(onPicked: (uri: String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val services = currentAppServices()
    val latest by rememberUpdatedState(onPicked)
    return remember(scope, services) {
        {
            scope.launch {
                val file = pickFile(FileKitType.Image) ?: return@launch
                val path = copyPickedInto(file, joinPath(services.files.dataDir, "picked_images"), "decor", cleanExtension(file.pickedName()))
                if (path != null) latest(fileUri(path)) else services.toaster.show("Couldn't read that image")
            }
            Unit
        }
    }
}

/** Image decorations read pictures from `file:` uris and plain paths (and bundled `asset:` files); there are no bundled drawables on iOS. */
fun DecorImages.useFiles() {
    loader = { ref ->
        when {
            ref.startsWith("asset:") -> decodeImage(AppAssets.readBytes(ref.removePrefix("asset:")))
            else -> pathFromUri(ref)?.takeIf { Fs.isFile(it) }?.let { path -> Fs.readBytes(path)?.let { decodeImage(it) } }
        }
    }
}
