package com.ashrdev.aznd.ui.decor

import androidx.compose.runtime.Composable

/**
 * The platform's picker for the picture of an image decoration: the returned function opens it, and the chosen picture's
 * uri string goes to [onPicked] (Android keeps read access to it across restarts).
 */
@Composable
expect fun rememberDecorImagePicker(onPicked: (uri: String) -> Unit): () -> Unit
