package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Card
import com.ashrdev.aznd.ui.settings.PatternMode
import com.ashrdev.aznd.ui.settings.PerformanceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val COLD_CARD_DELAY_MS = 300L
private const val FADE_OUT_MS = 200
private const val DIM_ALPHA = 0.35f

private class HostMemo {
    var lastSets: Set<BakeId>? = null
    var settledMode: PatternMode? = null
    var seenMode: PatternMode? = null
}

private fun darkOf(settings: ThemeSettings, system: Boolean): Boolean = when (settings.mode) {
    ThemeMode.SYSTEM -> system
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ThemeHost(content: @Composable () -> Unit) {
    val committed by ThemeStore.settings.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val dark = darkOf(committed, systemDark)
    val bakes = ThemeStore.bakes
    val backdropCapture = rememberBackdropCapture()
    val pixelDensity = LocalDensity.current.density
    val patternMode = PerformanceStore.patternMode

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = BakeSize(constraints.maxWidth, constraints.maxHeight, pixelDensity)
        SideEffect { if (bakes.size != size) bakes.size = size }

        var shown by remember { mutableStateOf(committed) }
        var shownDark by remember { mutableStateOf(dark) }
        val startMissing = remember { patternMode == PatternMode.BAKED && bakes.missing(bakes.themeSets(committed, dark), size).isNotEmpty() }
        var covering by remember { mutableStateOf(startMissing) }
        var cold by remember { mutableStateOf(startMissing) }
        var backdrop by remember { mutableStateOf<ImageBitmap?>(null) }
        var done by remember { mutableIntStateOf(0) }
        var total by remember { mutableIntStateOf(0) }
        val memo = remember { HostMemo() }

        val shownSets = remember(shown, shownDark) { bakes.themeSets(shown, shownDark) }
        val extraRequired = bakes.required - shownSets

        LaunchedEffect(committed, dark, size, extraRequired, patternMode) {
            val baked = patternMode == PatternMode.BAKED
            val previousMode = memo.seenMode
            memo.seenMode = patternMode
            val needed = if (baked) bakes.themeSets(committed, dark) + extraRequired else emptySet()

            fun switchToCommitted() {
                bakes.setThemeRequired(bakes.themeSets(committed, dark))
                applyUiDensity(committed.density)
                shown = committed
                shownDark = dark
            }

            fun settle() {
                if (memo.lastSets == needed && memo.settledMode == patternMode) return
                memo.lastSets = needed
                memo.settledMode = patternMode
                bakes.retainOnly(needed + bakes.required, size)
                if (committed.mode == ThemeMode.SYSTEM) {
                    val other = bakes.themeSets(committed, !dark)
                    if (other.isNotEmpty()) bakes.prebake(other, size)
                }
                bakes.sweepAsync(committed)
            }

            if (!baked) {
                switchToCommitted()
                covering = false
                memo.lastSets = null
                memo.settledMode = patternMode
                if (previousMode == PatternMode.BAKED || previousMode == null) bakes.clearAll()
                return@LaunchedEffect
            }

            val missing = bakes.missing(needed, size)
            if (missing.isEmpty()) {
                switchToCommitted()
                covering = false
                settle()
                return@LaunchedEffect
            }

            if (!covering) {
                cold = false
                backdrop = null
                val shot = backdropCapture.capture()
                covering = true
                if (shot != null) {
                    backdrop = backdropCapture.blur(shot)
                }
            }
            done = 0
            total = missing.size
            try {
                bakes.ensure(needed, size) { d, t ->
                    done = d
                    total = t
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
            }
            switchToCommitted()
            memo.lastSets = null
            bakes.retainOnly(needed + bakes.required, size)
            covering = false
            settle()
        }

        val themed = remember(shown, shownDark) {
            if (shown.mode == ThemeMode.SYSTEM) shown.copy(mode = if (shownDark) ThemeMode.DARK else ThemeMode.LIGHT) else shown
        }

        CompositionLocalProvider(LocalFillField provides IntSize(constraints.maxWidth, constraints.maxHeight)) {
            AzndTheme(themed) {
                content()
                ApplyingScreen(
                    covering = covering,
                    cold = cold,
                    backdrop = backdrop,
                    progress = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
                )
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ApplyingScreen(covering: Boolean, cold: Boolean, backdrop: ImageBitmap?, progress: Float) {
    AnimatedVisibility(
        visible = covering,
        modifier = Modifier.fillMaxSize(),
        enter = EnterTransition.None,
        exit = fadeOut(tween(FADE_OUT_MS))
    ) {
        BackHandler(enabled = covering) {}
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(covering) {
                    if (covering) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (cold) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            } else {
                if (backdrop != null) {
                    Image(backdrop, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DIM_ALPHA)))
            }
            var cardVisible by remember { mutableStateOf(!cold) }
            LaunchedEffect(Unit) {
                if (cold) {
                    delay(COLD_CARD_DELAY_MS)
                    cardVisible = true
                }
            }
            AnimatedVisibility(visible = cardVisible, enter = fadeIn(), exit = fadeOut()) {
                Card(modifier = Modifier.width(260.dp)) {
                    Column(modifier = Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Text("Applying theme", style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
