package com.ashrdev.aznd.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore
import com.ashrdev.aznd.domain.GraphWindow
import com.ashrdev.aznd.domain.nutrition.DayAmount
import com.ashrdev.aznd.domain.nutrition.Nutrient
import com.ashrdev.aznd.domain.nutrition.NutrientTotals
import com.ashrdev.aznd.domain.nutrition.TargetKind
import com.ashrdev.aznd.ui.theme.Space

/** 1,240 / 82 / 12.5 / 0.35 : amounts with a unit, small ones keep two decimals. */
internal fun formatAmount(v: Double): String =
    if (kotlin.math.abs(v) < 1.0 && v != 0.0 && kotlin.math.abs(v - Math.rint(v)) >= 0.005) {
        String.format(java.util.Locale.getDefault(), "%.2f", v).trimEnd('0').trimEnd('.', ',')
    } else {
        GraphWindow.formatValue(v)
    }

/** Tabular figures, so amounts line up down a column. */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Where a progress bar fills to and where its upper-limit tick sits, both 0..1 (tick null = none).
 * The scale is the target, widened to the limit when that is not far above it (so the tick fits).
 * With [ulSupplementOnly] the bar (food + supplements) can't be compared with the limit: no tick.
 */
internal fun nutrientBar(amount: Double, target: Double?, ul: Double?, ulSupplementOnly: Boolean): Pair<Float, Float?> {
    val base = target ?: 0.0
    var scale = maxOf(base, amount)
    if (ul != null && !ulSupplementOnly && (base <= 0.0 || ul <= base * 2.5)) scale = maxOf(scale, ul)
    val fill = if (scale > 0.0) (amount / scale).toFloat().coerceIn(0f, 1f) else 0f
    val tick = if (ul != null && !ulSupplementOnly && scale > 0.0 && ul <= scale) (ul / scale).toFloat().coerceIn(0f, 1f) else null
    return fill to tick
}

/** The 6 dp rounded progress bar used all over the Log page: faint track, [color] fill, optional 2 dp tick. */
@Composable
internal fun ProgressBar(fill: Float, color: Color, modifier: Modifier = Modifier, tick: Float? = null) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth().height(6.dp)) {
        val shape = RoundedCornerShape(3.dp)
        Box(Modifier.fillMaxSize().clip(shape).background(cs.onSurface.copy(alpha = 0.08f)))
        if (fill > 0f) {
            Box(Modifier.fillMaxHeight().width(maxWidth * fill.coerceIn(0f, 1f)).clip(shape).background(color))
        }
        if (tick != null) {
            Box(Modifier.offset(x = maxWidth * tick - 1.dp).fillMaxHeight().width(2.dp).background(cs.onSurface))
        }
    }
}

/** "12 / 15" in [color] followed by a muted " mg". */
@Composable
internal fun amountWithUnit(amount: String, unit: String, color: Color): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(color = color)) { append(amount) }
    if (unit.isNotEmpty()) withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" $unit") }
}

/**
 * One nutrient on the Log page: name, amount / target right-aligned, a slim progress bar with a tick
 * at the upper limit, and a caption (partial data, over the limit). [total] null = unknown (shows
 * [missingText]). [ulAmount] is what counts toward [ul] (supplements only for some nutrients). Over
 * the limit, or over a STAY_UNDER target, is drawn in the error colour. [onClick] null = not tappable.
 * When [ulSupplementOnly], the bar (food + supplements) can't be compared with the limit, so no tick is
 * drawn and the caption names the supplement amount instead.
 */
@Composable
internal fun NutrientProgressRow(
    name: String,
    unit: String,
    total: Double?,
    target: Double?,
    ul: Double?,
    ulAmount: Double,
    stayUnder: Boolean,
    knownMeals: Int,
    totalMeals: Int,
    missingText: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    ulSupplementOnly: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val overUl = total != null && ul != null && ulAmount > ul
    val overTarget = total != null && stayUnder && target != null && total > target
    val over = overUl || overTarget
    val partial = total != null && knownMeals in 1 until totalMeals
    val (fill, tick) = nutrientBar(total ?: 0.0, target, ul, ulSupplementOnly)

    val amountColor = when {
        over -> cs.error
        total == null -> cs.onSurfaceVariant
        else -> cs.onSurface
    }
    val amountText = when {
        total == null -> AnnotatedString(missingText)
        target != null && target > 0.0 -> amountWithUnit("${formatAmount(total)} / ${formatAmount(target)}", unit, amountColor)
        else -> amountWithUnit(formatAmount(total), unit, amountColor)
    }
    val caption = buildList {
        if (overUl && ul != null && ulSupplementOnly) add("Supplements over the upper limit of ${formatAmount(ul)} $unit")
        else if (overUl && ul != null) add("Over the upper limit of ${formatAmount(ul)} $unit")
        else if (overTarget) add("Over the limit")
        if (partial) add("Known for $knownMeals of $totalMeals meals")
    }.joinToString("  \u2022  ")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = Space.xs + 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                amountText,
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = amountColor,
                maxLines = 1,
                textAlign = TextAlign.End
            )
        }
        ProgressBar(fill, if (over) cs.error else cs.primary, tick = tick)
        if (caption.isNotEmpty()) {
            Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = if (over) cs.error else cs.onSurfaceVariant
            )
        }
    }
}

/** A catalog nutrient's row for one day, with the target and limit of the current profile. */
@Composable
internal fun NutrientRowFor(
    nutrient: Nutrient,
    amount: DayAmount?,
    targets: NutritionTargetsStore,
    missingText: String = "No data",
    onClick: (() -> Unit)? = null
) {
    val known = amount != null && !amount.isUnknown
    NutrientProgressRow(
        name = nutrient.name,
        unit = nutrient.unit,
        total = if (known) amount?.total else null,
        target = targets.effectiveTarget(nutrient.id),
        ul = targets.effectiveUpperLimit(nutrient.id),
        ulAmount = if (amount != null) NutrientTotals.amountForUl(nutrient, amount) else 0.0,
        stayUnder = nutrient.kind == TargetKind.STAY_UNDER,
        knownMeals = amount?.knownMeals ?: 0,
        totalMeals = amount?.totalMeals ?: 0,
        missingText = missingText,
        onClick = onClick,
        ulSupplementOnly = nutrient.ulSupplementOnly
    )
}
