package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyPickedInto
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.encodePng
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.pathFromUri
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.pickedName
import com.ashrdev.aznd.platform.scaledTo
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.coroutines.launch
import kotlin.random.Random

/** The photo chooser; the picture is copied into the cache folder first (a picked file is only temporary) and its `file:///` uri handed back. */
@Composable
actual fun rememberFlexImagePicker(onPicked: (String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onPicked)
    return remember(scope) {
        {
            scope.launch {
                val file = pickFile(FileKitType.Image) ?: return@launch
                val dir = FlexEnv.services?.files?.cacheDir ?: return@launch
                val path = copyPickedInto(file, joinPath(dir, "flex_picked"), "flex", cleanExtension(file.pickedName()))
                if (path != null) latest(fileUri(path))
            }
            Unit
        }
    }
}

actual fun importFlexPosterStylePng(posterStyleId: String, uri: String): String? = runCatching {
    val dataDir = FlexEnv.services?.files?.dataDir ?: return@runCatching null
    val source = pathFromUri(uri)?.takeIf { Fs.isFile(it) } ?: return@runCatching null
    val decoded = decodeImage(Fs.readBytes(source) ?: return@runCatching null) ?: return@runCatching null
    val longer = maxOf(decoded.width, decoded.height)
    val bmp: ImageBitmap = if (longer > FlexPosterStyleFiles.MAX_SIDE) {
        val k = FlexPosterStyleFiles.MAX_SIDE.toFloat() / longer
        decoded.scaledTo((decoded.width * k).toInt().coerceAtLeast(1), (decoded.height * k).toInt().coerceAtLeast(1), true)
    } else decoded
    val folder = FlexPosterStyleFiles.dir(dataDir, posterStyleId)
    Fs.mkdirs(folder) // false when it already exists
    if (Fs.list(folder) == null) return@runCatching null
    val name = "img_${nowMillis().toString(36)}_${Random.nextInt(1296).toString(36)}.png"
    if (!Fs.writeBytes(joinPath(folder, name), encodePng(bmp) ?: return@runCatching null)) return@runCatching null
    name
}.getOrNull()
