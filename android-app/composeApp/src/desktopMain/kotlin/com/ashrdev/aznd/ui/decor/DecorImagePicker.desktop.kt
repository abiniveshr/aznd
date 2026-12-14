package com.ashrdev.aznd.ui.decor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.fileFromUri
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.pickFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.launch

/** The native image chooser; the picture stays where it is and is named by its `file:///` uri. */
@Composable
actual fun rememberDecorImagePicker(onPicked: (uri: String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onPicked)
    return remember(scope) {
        {
            scope.launch {
                val file = pickFile(FileKitType.Image) ?: return@launch
                latest(fileUri(file))
            }
            Unit
        }
    }
}

/** Image decorations read pictures from `file:` uris and plain paths (and bundled `asset:` files); there are no bundled drawables on desktop. */
fun DecorImages.useFiles() {
    loader = { ref ->
        when {
            ref.startsWith("asset:") -> decodeImage(com.ashrdev.aznd.platform.AppAssets.readBytes(ref.removePrefix("asset:")))
            else -> fileFromUri(ref)?.takeIf { it.isFile }?.let { decodeImage(it.readBytes()) }
        }
    }
}
