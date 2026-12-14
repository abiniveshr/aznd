package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.ui.common.ChoiceDropdown
import com.ashrdev.aznd.ui.common.CollapsibleCard
import com.ashrdev.aznd.ui.common.FontPicker
import com.ashrdev.aznd.ui.common.ScreenScaffold
import com.ashrdev.aznd.ui.theme.MAX_UI_SCALE
import com.ashrdev.aznd.ui.theme.MIN_UI_SCALE
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeStore

/** Appearance, ⋮ Global settings: the options that belong to the app, not to a theme or a decor. */
@Composable
fun AppearanceGlobalScreen(onClose: () -> Unit, onHome: () -> Unit, onOpenSettings: () -> Unit) {
    ScreenScaffold(title = "Global settings", onBack = onClose, onHome = onHome, onOpenSettings = onOpenSettings, settingsEnabled = false) { padding ->
        AppearanceGlobalPage(padding.calculateBottomPadding())
    }
}

@Composable
internal fun AppearanceGlobalPage(bottomPadding: Dp) {
    val settings by ThemeStore.draft.collectAsState()
    val perf by PerformanceStore.settings.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        CollapsibleCard("Light and dark", settings.mode.name.lowercase().replaceFirstChar(Char::uppercase), key = "glob-mode") {
            ChoiceDropdown(
                "Mode", ThemeMode.entries.toList(), settings.mode,
                { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                { m -> ThemeStore.update { it.copy(mode = m) } },
                info = "System follows the phone's light / dark setting. Every theme has both looks."
            )
        }
        CollapsibleCard("Patterns", perf.patterns.name.lowercase().replaceFirstChar(Char::uppercase), key = "glob-patterns") {
            ChoiceDropdown(
                "Rendering", PatternMode.entries.toList(), perf.patterns,
                { when (it) { PatternMode.BAKED -> "Pre-rendered"; PatternMode.LIVE -> "Live"; PatternMode.OFF -> "Off" } },
                { PerformanceStore.setPatterns(it) },
                info = "Pre-rendered paints each pattern once (fast); Live redraws it every frame (exact, slower); Off shows plain colours."
            )
        }
        CollapsibleCard("Interface size", "${(settings.uiScale * 100).roundToInt()}%", key = "glob-scale") {
            UiScaleSlider(settings.uiScale) { v -> ThemeStore.update { it.copy(uiScale = v) } }
        }
        CollapsibleCard("Font", settings.appFont?.label ?: "System default", key = "glob-font") {
            FontPicker("Font", settings.appFont, { f -> ThemeStore.update { it.copy(appFont = f) } }, systemDefaultLabel = "System default")
        }
    }
}

/**
 * The app-wide UI scale: a continuous slider with a live percentage and a reset. The value is applied when the finger lifts
 * (the slider itself resizes with the scale, so applying it mid-drag would move it under the finger).
 */
@Composable
private fun UiScaleSlider(applied: Float, onApply: (Float) -> Unit) {
    var local by remember { mutableFloatStateOf(applied) }
    var dragging by remember { androidx.compose.runtime.mutableStateOf(false) }
    val shown = if (dragging) local else applied
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Size of everything", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${(shown * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    }
    Slider(
        value = shown,
        onValueChange = { dragging = true; local = it },
        onValueChangeFinished = { dragging = false; onApply(local.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)) },
        valueRange = MIN_UI_SCALE..MAX_UI_SCALE
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${(MIN_UI_SCALE * 100).roundToInt()}% to ${(MAX_UI_SCALE * 100).roundToInt()}%. Scales text, spacing and controls together; the phone's font size still applies on top.",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = { dragging = false; local = 1f; onApply(1f) }, enabled = applied != 1f || dragging) { Text("Reset") }
    }
}
