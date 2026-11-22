package com.ashrdev.aznd.ui.common.share

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/*
 * The Theme page of the style editor (the left one, see FlexStyleEditor.kt): a switch for the style's own theme and, when it is
 * on, the same look controls as the Look page of a poster. The controls are the Look page's own composables (LookStarterRows,
 * LookBackgroundSection, LookColoursSection, LookPanelsSection, LookPosterSection, LookLineShapeSection in FlexCardViews.kt),
 * fed the theme as a FlexStyle: only its look fields mean anything (see FlexPosterStyle.theme and withThemeOf).
 */

/** The look a style's theme starts from when it is switched on: the sample look the preview shows now. */
private fun startTheme(preview: StyleEdRulePreview): FlexStyle = if (preview.showDark) preview.dark else preview.light

@Composable
internal fun StyleEdThemePage(c: StyleEdCtx) {
    val theme = c.draft.theme
    StyleEdPage {
        SwitchRow("This style has its own theme", theme != null) { on ->
            val b = c.latest()
            c.edit(b.copy(theme = if (on) (b.theme ?: startTheme(c.preview)) else null), false, false)
        }
        Text(
            if (theme == null) {
                "Off: the style uses the poster's own colours, and the preview shows the dark and light sample looks."
            } else {
                "On: picking this style on a poster also applies this theme (background, colours, panels, corners and border). " +
                    "The poster's layout, size, font and watermark are not touched."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (theme != null) {
            /** The Look page's pieces hand over a transform of the style; here it changes the theme as it is right now. */
            val onStyle: ((FlexStyle) -> FlexStyle) -> Unit = { change ->
                val b = c.latest()
                val cur = b.theme
                if (cur != null) c.edit(b.copy(theme = change(cur)), true, false)
            }
            val sources = rememberLookThemeSources()
            FlexFoldSection("Starter looks", "Palettes and app themes", initiallyOpen = true) {
                LookStarterRows(onStyle)
            }
            LookBackgroundSection(theme, onStyle, sources, allowPhoto = false)
            LookColoursSection(theme, onStyle)
            LookPanelsSection(theme, onStyle, sources)
            LookPosterSection(theme, onStyle, withWatermark = false)
            if (theme.usesLineShape()) LookLineShapeSection(theme, onStyle)
        }
    }
}
