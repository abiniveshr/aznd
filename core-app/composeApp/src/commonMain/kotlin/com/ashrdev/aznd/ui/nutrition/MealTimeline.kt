package com.ashrdev.aznd.ui.nutrition

import com.ashrdev.aznd.ui.common.hoverHighlight
import com.ashrdev.aznd.ui.common.onSecondaryClick
import com.ashrdev.aznd.platform.formatDate
import com.ashrdev.aznd.ui.common.ThemedMenu
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.nutrition.FoodEntry
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.delay

/** "Wed 3 Dec 2026". */
internal fun dayLabel(day: Long): String = formatDate(day, "EEE d MMM yyyy")

/** "08:30". */
internal fun timeLabel(ms: Long): String = formatDate(ms, "HH:mm")

/** A meal row is at least this tall (the list-row minimum). */
private val MealRowMin = 56.dp

/**
 * The day's meals as ONE card made of normal items of the page's list (the page is the only scroller):
 * the header (title, [title] as the day line, a total-kcal pill, a "+" that splits into "Meal" / "Supplement"),
 * the optional [shelf] (quick-add chips), then one item per entry in time order, or an inviting empty
 * state. The items are filled surfaces that touch, with only the first item's top and the last item's
 * bottom corners rounded, so they read as one card. A row is the time, the name with "P 30 · C 45 · F 12 g"
 * under it, and the kcal on the right; supplement doses ([doses]: entry id -> "5 g") show a "supplement"
 * pill and the dose instead. Tap opens the entry, long-press offers Log again / Delete.
 */
internal fun LazyListScope.mealsCardItems(
    title: String,
    meals: List<FoodEntry>,
    doses: Map<Long, String>,
    onOpen: (FoodEntry) -> Unit,
    onLogAgain: (FoodEntry) -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onAddMeal: () -> Unit,
    onAddSupplement: () -> Unit,
    shelf: (@Composable () -> Unit)? = null
) {
    val sorted = meals.sortedWith(compareBy({ it.eatenAt }, { it.id }))
    item(key = "meals-header") {
        CardPiece(top = true, bottom = false) {
            MealsHeader(title, sorted.sumOf { it.calories }, sorted.isNotEmpty(), onAddMeal, onAddSupplement)
        }
    }
    if (shelf != null) {
        item(key = "meals-shelf") {
            CardPiece(top = false, bottom = false) {
                Column(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.lg, bottom = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Recent foods, tap to log again", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    shelf()
                }
            }
        }
    }
    if (sorted.isEmpty()) {
        item(key = "meals-empty") {
            CardPiece(top = false, bottom = true) {
                Column(
                    Modifier.fillMaxWidth().padding(Space.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.xs)
                ) {
                    Text("Nothing logged yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap + to add a meal or a supplement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        sorted.forEachIndexed { index, e ->
            item(key = "meal-${e.id}") {
                CardPiece(top = false, bottom = index == sorted.lastIndex) {
                    Column {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = Space.lg)
                        )
                        MealRow(e, doses[e.id], onOpen, onLogAgain, onDelete)
                    }
                }
            }
        }
    }
}

/** One slice of the meals card: a filled surface, with the card's corners on its outer edges only. */
@Composable
private fun CardPiece(top: Boolean, bottom: Boolean, content: @Composable () -> Unit) {
    val base: CornerBasedShape = MaterialTheme.shapes.medium
    val shape = base.copy(
        topStart = if (top) base.topStart else ZeroCornerSize,
        topEnd = if (top) base.topEnd else ZeroCornerSize,
        bottomStart = if (bottom) base.bottomStart else ZeroCornerSize,
        bottomEnd = if (bottom) base.bottomEnd else ZeroCornerSize
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        content = content
    )
}

/** Title and day line, the day's kcal pill and the "+" (the pill steps aside while the "+" is split open). */
@Composable
private fun MealsHeader(
    day: String,
    kcal: Double,
    hasMeals: Boolean,
    onAddMeal: () -> Unit,
    onAddSupplement: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val tight = com.ashrdev.aznd.ui.common.isTight()
    var splitOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Space.lg, end = Space.sm, top = Space.sm, bottom = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Column(Modifier.weight(1f)) {
            Text("Logged meals", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Tight (large text or a narrow window): the kcal total joins the day line instead of a pill that squeezes the title.
            if (tight && hasMeals) com.ashrdev.aznd.ui.common.MetaLine(day, "${n(kcal)} kcal")
            else com.ashrdev.aznd.ui.common.SupportingText(day)
        }
        if (hasMeals && !splitOpen && !tight) {
            Text(
                "${n(kcal)} kcal",
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = cs.onSecondaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(cs.secondaryContainer)
                    .padding(horizontal = Space.md, vertical = Space.xs)
            )
        }
        AddSplitButton(open = splitOpen, onOpenChange = { splitOpen = it }, onMeal = onAddMeal, onSupplement = onAddSupplement)
    }
}

/** One entry of the timeline: time, name + macros (or "supplement"), kcal / dose; at least 56 dp tall. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MealRow(
    e: FoodEntry,
    dose: String?,
    onOpen: (FoodEntry) -> Unit,
    onLogAgain: (FoodEntry) -> Unit,
    onDelete: (FoodEntry) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var menu by remember(e.id) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MealRowMin)
                .combinedClickable(onClick = { onOpen(e) }, onLongClick = { menu = true })
                .onSecondaryClick { menu = true }
                .hoverHighlight()
                .padding(horizontal = Space.lg, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Text(
                timeLabel(e.eatenAt),
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = cs.primary,
                modifier = Modifier.widthIn(min = 44.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (dose != null) {
                    Text(
                        "supplement",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSecondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.secondaryContainer)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                } else {
                    Text(
                        "P ${n(e.proteinG)}  ·  C ${n(e.carbsG)}  ·  F ${n(e.fatG)} g",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                dose ?: "${n(e.calories)} kcal",
                style = MaterialTheme.typography.labelLarge.tabular(),
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 64.dp)
            )
        }
        ThemedMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Log again") }, onClick = { menu = false; onLogAgain(e) })
            DropdownMenuItem(
                text = { Text("Delete", color = cs.error) },
                onClick = { menu = false; onDelete(e) }
            )
        }
    }
}

/** How long the split "Meal | Supplement" pills wait for a tap before folding back into "+". */
private const val SPLIT_OPEN_MS = 2_000L

/**
 * A "+" that, tapped, splits in place into two labelled pills, "Meal" and "Supplement" (the pills
 * grow out of the "+" and fade in). Untouched for 2 s it folds back into "+"; each expand restarts
 * that wait. [open] is owned by the header so it can hide the kcal pill while the pills show.
 */
@Composable
private fun AddSplitButton(open: Boolean, onOpenChange: (Boolean) -> Unit, onMeal: () -> Unit, onSupplement: () -> Unit) {
    // Keyed on [open]: every expand starts a fresh 2 s wait, collapsing cancels it.
    LaunchedEffect(open) {
        if (open) {
            delay(SPLIT_OPEN_MS)
            onOpenChange(false)
        }
    }
    AnimatedContent(
        targetState = open,
        transitionSpec = {
            (fadeIn(tween(180)) + expandHorizontally(tween(220), expandFrom = Alignment.End)) togetherWith
                (fadeOut(tween(120)) + shrinkHorizontally(tween(220), shrinkTowards = Alignment.End)) using
                SizeTransform(clip = false)
        },
        label = "add-split"
    ) { isOpen ->
        if (isOpen) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                AddPill("Meal") {
                    onOpenChange(false)
                    onMeal()
                }
                AddPill("Supplement") {
                    onOpenChange(false)
                    onSupplement()
                }
            }
        } else {
            // 48 dp touch target around a 40 dp filled circle.
            IconButton(onClick = { onOpenChange(true) }, modifier = Modifier.size(48.dp)) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Add a meal or supplement",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddPill(label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(cs.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.md),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = cs.onPrimary, maxLines = 1)
    }
}
