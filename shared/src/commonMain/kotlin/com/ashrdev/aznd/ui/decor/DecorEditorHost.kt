package com.ashrdev.aznd.ui.decor

import androidx.compose.runtime.Composable

/** The decor editor screen. */
@Composable
fun DecorEditorHost(onClose: () -> Unit, onHome: () -> Unit, onOpenSettings: () -> Unit, type: String? = null) =
    DecorEditorScreen(onClose = onClose, onHome = onHome, onOpenSettings = onOpenSettings, type = type)
