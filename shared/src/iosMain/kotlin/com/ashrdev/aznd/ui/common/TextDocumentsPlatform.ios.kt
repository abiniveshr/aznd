package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.IosFiles
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.presentShareSheet
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL

/**
 * Open: the Files picker for a JSON file. Save: iOS has no "save as" dialog, so the text is written to a temporary file in
 * the cache folder and handed to the share sheet (its "Save to Files" action puts it where the person chooses). The
 * write function returns once the sheet is up.
 */
@Composable
actual fun rememberTextDocuments(
    onSaveTarget: (write: suspend (String) -> Unit) -> Unit,
    onOpenSource: (read: suspend () -> String) -> Unit
): TextDocuments {
    val scope = rememberCoroutineScope()
    val saveTarget by rememberUpdatedState(onSaveTarget)
    val openSource by rememberUpdatedState(onOpenSource)
    return remember(scope) {
        TextDocuments(
            saveAs = { suggestedName ->
                val name = suggestedName.substringAfterLast('/').ifBlank { "aznd.json" }.let { if (it.endsWith(".json")) it else "$it.json" }
                saveTarget { text ->
                    val path = withContext(Dispatchers.IO) {
                        val dir = joinPath(IosFiles().cacheDir, "exports")
                        Fs.mkdirs(dir)
                        joinPath(dir, name).also {
                            if (!Fs.writeBytes(it, text.encodeToByteArray())) throw DocumentOpenException("Could not write the file.")
                        }
                    }
                    presentShareSheet(listOf(NSURL.fileURLWithPath(path)))
                }
            },
            open = {
                scope.launch {
                    val source = pickFile(FileKitType.File("json")) ?: return@launch
                    openSource {
                        withContext(Dispatchers.IO) {
                            try {
                                source.readBytes().decodeToString()
                            } catch (e: Exception) {
                                throw DocumentOpenException("Could not open the file.")
                            }
                        }
                    }
                }
            }
        )
    }
}
