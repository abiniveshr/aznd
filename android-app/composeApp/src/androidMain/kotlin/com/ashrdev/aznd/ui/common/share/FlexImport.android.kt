package com.ashrdev.aznd.ui.common.share

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.net.toUri

@Composable
actual fun rememberFlexImagePicker(onPicked: (String) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) latest(uri.toString())
    }
    return remember(launcher) { { launcher.launch("image/*") } }
}

actual fun importFlexPosterStylePng(posterStyleId: String, uri: String): String? {
    val context = FlexFonts.appContext ?: return null
    return FlexPosterStyleFiles.importPng(context, posterStyleId, uri.toUri())
}
