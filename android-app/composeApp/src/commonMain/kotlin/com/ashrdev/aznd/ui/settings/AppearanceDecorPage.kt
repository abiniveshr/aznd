package com.ashrdev.aznd.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.common.SupportingText
import com.ashrdev.aznd.ui.common.share.FlexPosterSampleHost
import com.ashrdev.aznd.ui.decor.DecorChooser
import com.ashrdev.aznd.ui.decor.DecorElementSample
import com.ashrdev.aznd.ui.decor.DecorStore
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.decor.WithDecor
import com.ashrdev.aznd.ui.theme.AzndTheme
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeMode
import com.ashrdev.aznd.ui.theme.ThemeSettings
import com.ashrdev.aznd.ui.theme.ThemeStore

/**
 * Plain surfaces in the app's default look (no theme fills, patterns or gradients), at the same light or dark, font and size as
 * the real theme, so a decoration is judged on its own. UI scale is already in the surrounding density, so it is not applied twice.
 */
@Composable
private fun NeutralSurface(content: @Composable () -> Unit) {
    val real by ThemeStore.draft.collectAsState()
    val dark = appShowsDark()
    val neutral = remember(real.appFont, dark) { ThemeSettings(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, appFont = real.appFont) }
    AzndTheme(neutral) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background).padding(Space.md)) { content() }
    }
}

/**
 * Appearance, right page: the decor chooser, then every element a decoration can sit on with the active decor drawn on it. The
 * surfaces are neutral unless [showTheme]. [onEdit] opens the decor editor on the Decor side; with a type it opens at that element.
 */
@Composable
fun AppearanceDecorPage(bottomPadding: Dp, showTheme: Boolean, onEdit: (String?) -> Unit) {
    val decor by DecorStore.active.collectAsState()
    val dark = appShowsDark()
    // The editor works on a copy of a built-in decor (presets are read-only) and on a new decor when none is on.
    fun openFor(type: String) {
        if (decor.id == com.ashrdev.aznd.ui.decor.Decor.None.id) DecorStore.select(DecorStore.create().id) else DecorStore.edit(decor.id)
        onEdit(type)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        DecorChooser(onEdit = { onEdit(null) })
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
            for (t in DecorTypes.app + DecorTypes.byKey(DecorTypes.POSTER)) {
                val count = decor.decorations.count { it.enabled && it.type == t.key }
                ElementCard(t.label, { openFor(t.key) }) {
                    SupportingText(if (count == 0) "No decorations" else if (count == 1) "1 decoration" else "$count decorations")
                    val sample: @Composable () -> Unit = {
                        when (t.key) {
                            DecorTypes.POSTER -> FlexPosterSampleHost(decor, dark, Modifier.widthIn(max = 240.dp))
                            DecorTypes.SCREEN -> WithDecor(decor, PREVIEW_SCREEN) { DecorElementSample(t.key, Modifier.widthIn(max = 220.dp)) }
                            else -> WithDecor(decor, PREVIEW_SCREEN) { DecorElementSample(t.key) }
                        }
                    }
                    if (showTheme) sample() else NeutralSurface(sample)
                }
            }
        }
    }
}
