package com.ashrdev.aznd.ui.common

import androidx.compose.ui.window.DialogProperties

/** A full-screen dialog drawn edge to edge: no platform width, and (Android) not fitted inside the system bars. */
expect fun edgeToEdgeDialogProperties(): DialogProperties
