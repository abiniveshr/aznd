package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.decor.DecorTypes
import com.ashrdev.aznd.ui.decor.decorated
import com.ashrdev.aznd.ui.theme.LocalAzndStyle
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.azndFill
import com.ashrdev.aznd.ui.theme.drawTaperLine

/**
 * The app's one top bar: Material 3's small top app bar (64 dp, back arrow at the start, actions at the end) with the theme's
 * bar fill, border and decor. Every screen's bar is this, so the height, padding and icon sizes are the same everywhere.
 * [title] is drawn in [TopBarTextStyle] and does not grow with the system font; use [TopBarTitle] (or [SlidingPageTitle]) for it.
 * [onBack] null leaves the start empty (the Home pager).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val style = LocalAzndStyle.current
    val fill = style.fill(ThemeColor.TOP_BAR)
    val custom = !fill.isPlain
    Column(modifier.decorated(DecorTypes.TOP_BAR, reserve = true)) {
        androidx.compose.material3.TopAppBar(
            title = { CappedFont(1.0f) { ProvideTextStyle(TopBarTextStyle) { title() } } },
            // The fill covers the whole bar, including the strip under the status bar.
            modifier = if (custom) Modifier.azndFill(fill) else Modifier,
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = if (custom) Color.Transparent else style.topBar,
                titleContentColor = style.onTopBar,
                navigationIconContentColor = style.onTopBar,
                actionIconContentColor = style.onTopBar
            )
        )
        if (style.topBarBorder > 0.dp) {
            val edge = style.shapes[com.ashrdev.aznd.ui.theme.ShapeElement.TOP_BAR]?.borderColor?.let { androidx.compose.ui.graphics.Color(it) } ?: style.outline
            val line = Modifier.fillMaxWidth().height(style.topBarBorder)
            if (style.topBarBorderLine) {
                Box(line.drawBehind { drawTaperLine(style.borderTaper, edge, 0f, 0f, size.width, size.height) })
            } else {
                Box(line.background(edge))
            }
        }
    }
}

/** The top bar title: Material's titleLarge (22 sp at the default text size), the same on every screen. */
val TopBarTextStyle: TextStyle @Composable get() = MaterialTheme.typography.titleLarge

/**
 * A top bar title with its optional [subtitle] (bodySmall, onSurfaceVariant). Both stay on one line and end in an ellipsis,
 * never shrink or wrap, so every bar keeps its height. [onClick] makes the title a button (the preset editor renames with it).
 */
@Composable
fun TopBarTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, onClick: (() -> Unit)? = null) {
    Column(modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Text(title, modifier = Modifier.semantics { heading() }, style = TopBarTextStyle, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) SupportingText(subtitle)
    }
}
