package com.ashrdev.aznd.ui.body.shape

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.FatEstimate
import com.ashrdev.aznd.ui.body3d.FatReport
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.common.MenuChoice
import com.ashrdev.aznd.ui.common.readableWidth
import com.ashrdev.aznd.ui.common.sliders.AxisSlider
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

private enum class FatView(val label: String) { AMOUNT("Body fat"), PLACES("Where it sits"), FORMS("Outline"), BUST("Bust") }

/** The fat over the muscles: how much there is, what a scan would say of it, and where it sits. */
@Composable
internal fun FatPage(controls: BodyControls, balance: BodyBalance, bottom: Dp) {
    val store = BodyShapeStore
    val camera = rememberBodyCamera()
    val colors = rememberBodyColors()
    val style = remember(colors) { BodyStyles.groups(colors, showBones = true) }
    var viewName by rememberSaveable { mutableStateOf(FatView.AMOUNT.name) }
    val views = FatView.entries.filter { it != FatView.BUST || store.sex == Sex.FEMALE }
    val view = FatView.valueOf(viewName).takeIf { it in views } ?: FatView.AMOUNT
    LaunchedEffect(balance) {
        runCatching { balance.followFat() }.onFailure {
            if (it is CancellationException) throw it
            println("body: could not work out the fat: ${it.message}")
        }
    }
    ModelAndValues(
        bottom,
        model = { m ->
            Box(m) {
                BodyView(style = style, shape = store.shape, camera = camera, modifier = Modifier.fillMaxSize(), frontOnly = true, fat = BodyFatLayer(store.cover.fat, store.clearFat))
                ViewMenu(camera, layers = false, Modifier.align(Alignment.TopEnd), fat = true)
            }
        },
        values = { m ->
            Column(m) {
                ChoiceLine(view != FatView.AMOUNT, false, BodySide.BOTH, {}) {
                    MenuChoice(views, view, { it.label }, { viewName = it.name }, title = "What to set")
                }
                when (view) {
                    FatView.AMOUNT -> Amount(controls, balance.fat, bottom)
                    FatView.PLACES -> AxisPanel(controls.fatAxes(), bottom)
                    FatView.FORMS -> AxisPanel(controls.fatForms(), bottom)
                    FatView.BUST -> AxisPanel(controls.bust(), bottom)
                }
            }
        }
    )
}

@Composable
private fun Amount(controls: BodyControls, report: FatReport?, bottom: Dp) {
    val store = BodyShapeStore
    val choice = store.custom.fat
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = bottom + Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        AxisSlider(controls.percentAxis())
        val estimate = store.cover.estimate
        val low = (estimate.percent - estimate.error).roundToInt()
        val high = (estimate.percent + estimate.error).roundToInt()
        Note(
            when {
                choice.percent != null && estimate.from != FatEstimate.Source.AVERAGE -> "Set by hand. Your measurements say ${if (estimate.error > 0f) "$low to $high" else "${estimate.percent.roundToInt()}"} %."
                choice.percent != null -> "Set by hand."
                estimate.from == FatEstimate.Source.LOGGED -> "The body fat you logged last."
                estimate.from == FatEstimate.Source.WAIST -> "Estimated from height and waist: probably $low to $high %."
                else -> "The usual value. Log your waist or your body fat for your own."
            }
        )
        if (choice.percent != null || choice.amounts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Column(Modifier.weight(1f)) {
                    Text("Keep my sizes", style = MaterialTheme.typography.bodyLarge)
                    Note("For a body fat that was measured: the tapes stay and the muscles make up the rest.")
                }
                Switch(checked = choice.keepSizes, onCheckedChange = { store.edit(store.custom.copy(fat = choice.copy(keepSizes = it))); store.commit() })
            }
        }
        if (report != null) Scan(report)
    }
}

/** The numbers a DXA scan gives, for the figure on show. */
@Composable
private fun Scan(r: FatReport) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Line("As on a scan", "Fat", "Share", heading = true)
        listOf("Arms", "Legs", "Trunk", "Head").forEachIndexed { i, name -> Line(name, r.regions[i], r.regions[i] / (r.regions[i] + r.lean[i])) }
        HorizontalDivider()
        Line("Whole body", r.mass.total, r.mass.total / r.mass.body)
        Line("Of it between the organs", r.mass.organs, null)
        Line("Weight of this figure", r.mass.body, null)
        Note("A model, not a measurement.")
    }
}

@Composable
private fun Line(name: String, kg: Float, share: Float?) = Line(name, "${BodyControls.tenths(kg)} kg", share?.let { "${BodyControls.tenths(it * 100f)} %" }.orEmpty(), heading = false)

@Composable
private fun Line(name: String, kg: String, share: String, heading: Boolean) {
    val style = if (heading) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    val color = if (heading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth()) {
        Text(name, Modifier.weight(2f), color, style = style)
        Text(kg, Modifier.weight(1f), color, style = style, textAlign = TextAlign.End)
        Text(share, Modifier.weight(1f), color, style = style, textAlign = TextAlign.End)
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
