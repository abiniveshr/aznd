package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.ashrdev.aznd.platform.pickFile
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Native save/open dialogs (FileKit: the desktop portal, zenity/kdialog or GTK, whichever the system has) for JSON text files. */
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
                scope.launch {
                    val target = try {
                        FileKit.openFileSaver(suggestedName = suggestedName.removeSuffix(".json"), extension = "json")?.file
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        System.err.println("aznd: save dialog failed: $e")
                        null
                    } ?: return@launch
                    saveTarget { text ->
                        withContext(Dispatchers.IO) { target.writeText(text, Charsets.UTF_8) }
                    }
                }
            },
            open = {
                scope.launch {
                    val source = pickFile(FileKitType.File("json")) ?: return@launch
                    openSource {
                        withContext(Dispatchers.IO) {
                            try {
                                String(source.readBytes(), Charsets.UTF_8)
                            } catch (e: java.io.IOException) {
                                throw DocumentOpenException("Could not open the file.")
                            }
                        }
                    }
                }
            }
        )
    }
}
