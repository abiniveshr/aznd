package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/**
 * The action Escape should run as "back", or null where Compose already turns Escape into back by itself (desktop:
 * its BackHandlers and the NavHost run on Escape, so handling it again would pop twice). Android runs the activity's
 * back dispatcher, i.e. exactly what the system back gesture runs.
 */
@Composable
expect fun rememberEscapeBack(): (() -> Unit)?
