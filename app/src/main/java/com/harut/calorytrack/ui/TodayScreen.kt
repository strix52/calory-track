package com.harut.calorytrack.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AddMode
import com.harut.calorytrack.AppState
import com.harut.calorytrack.Tab
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealType
import com.harut.calorytrack.model.PersonalNutritionReference

@Composable
fun TodayScreen(state: AppState) {
    val c = LocalFjColors.current
    val day = state.day
    var showSyncConfirmation by remember(day.date) { mutableStateOf(false) }
    val dayOfWeekFormatted = day.date.dayOfWeek.name.lowercase().replaceFirstChar { it.titlecase() }
    val monthFormatted = day.date.month.name.lowercase().replaceFirstChar { it.titlecase() }

    if (showSyncConfirmation) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showSyncConfirmation = false }) {
            Column(
                Modifier
                    .background(c.bg)
                    .border(BorderStroke(1.5.dp, c.line))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Mono("SYNC TO HEALTH CONNECT", color = c.fg, size = 11, weight = FontWeight.Bold)
                androidx.compose.material3.Text(
                    "Sync ${day.date} now? This writes the current daily nutrition summary without opening Review.",
                    color = c.fgDim,
                    fontFamily = FjType.sans,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
                    HairlineButton("CANCEL", Modifier.weight(1f)) {
                        showSyncConfirmation = false
                    }
                    HairlineButton("CONFIRM SYNC", Modifier.weight(1.4f), primary = true) {
                        showSyncConfirmation = false
                        state.syncDayDirectly()
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            eyebrow = "Entry No. ${day.entryNumber}",
            titleItalic = "$dayOfWeekFormatted,",
            title = "$monthFormatted ${day.date.dayOfMonth}",
            right = { StatusTag(day.status.displayName(), day.status) },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val compactNavigation = usesCompactDayNavigation(
                streak = state.streak,
                entryNumber = day.entryNumber,
                hasMeals = day.meals.isNotEmpty(),
            )
            Box(
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable { state.navigateDays(-1) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Mono(
                    if (compactNavigation) "←" else "← PREVIOUS DAY",
                    color = c.fgDim,
                    size = if (compactNavigation) 16 else 11,
                    weight = FontWeight.Bold,
                )
            }
            val streakLabel = streakProgressLabel(
                streak = state.streak,
                entryNumber = day.entryNumber,
                hasMeals = day.meals.isNotEmpty(),
            )
            Mono(
                streakLabel,
                color = if (state.streak > 0) c.accent else c.fgFaint,
                size = if (state.streak > 0) 10 else 9,
                weight = if (state.streak > 0) FontWeight.Bold else FontWeight.Normal,
            )
            Box(
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable { state.navigateDays(1) },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Mono(
                    if (compactNavigation) "→" else "NEXT DAY →",
                    color = c.fgDim,
                    size = if (compactNavigation) 16 else 11,
                    weight = FontWeight.Bold,
                )
            }
        }
        HeroTotals(state)
        NutrientReferenceStrip(state)
        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
            HairlineButton("+ LOG MEAL", Modifier.weight(1.4f), primary = true) {
                state.addMode = AddMode.PASTE
                state.selectedTab = Tab.ADD
            }
            HairlineButton("REVIEW", Modifier.weight(1f)) { state.showingReview = true }
            HairlineButton("SYNC", Modifier.weight(1f), enabled = day.meals.isNotEmpty()) {
                showSyncConfirmation = true
            }
        }
        MealSection("I.", "Breakfast", day.meal(MealType.BREAKFAST), state.showLlmConfidence, onDeleteMeal = state::deleteMeal, onDuplicateMeal = state::duplicateMeal, onEditFoodItem = { state.startEditFoodItem(it, day.date) })
        MealSection("II.", "Lunch", day.meal(MealType.LUNCH), state.showLlmConfidence, onDeleteMeal = state::deleteMeal, onDuplicateMeal = state::duplicateMeal, onEditFoodItem = { state.startEditFoodItem(it, day.date) })
        MealSection("III.", "Dinner", day.meal(MealType.DINNER), state.showLlmConfidence, onDeleteMeal = state::deleteMeal, onDuplicateMeal = state::duplicateMeal, onEditFoodItem = { state.startEditFoodItem(it, day.date) })
        MealSection("IV.", "Snacks", day.meal(MealType.SNACKS), state.showLlmConfidence, onDeleteMeal = state::deleteMeal, onDuplicateMeal = state::duplicateMeal, onEditFoodItem = { state.startEditFoodItem(it, day.date) })
        CenterMono("— END OF ENTRY · ${day.entryNumber} —", color = c.fgFaint, size = 9)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun HeroTotals(state: AppState) {
    val c = LocalFjColors.current
    val day = state.day
    val reference = state.reference
    val calories = day.calories
    val calorieRef = day.effectiveCalorieTarget(reference)
    val protein = day.proteinG
    val proteinGoal = day.effectiveProteinTarget(reference)

    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line)).padding(18.dp)) {
        // CALORIES — lead with what was eaten. The reference is a quiet glance,
        // shown neutrally (never red) and only when a reference is set.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Mono("CALORIES EATEN", color = c.fgDim, size = 10, weight = FontWeight.Bold)
                SerifNumber(calories.toInt().toString(), size = 76)
            }
            if (calorieRef > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    SerifNumber("/ $calorieRef", size = 24, italic = true, color = c.fgDim)
                    Mono("REFERENCE", color = c.fgFaint, size = 9)
                }
            }
        }
        if (calorieRef > 0) {
            val diff = calories.toInt() - calorieRef
            val refText = when {
                diff == 0 -> "right at your reference"
                diff < 0 -> "${-diff} kcal under reference"
                else -> "$diff kcal over reference"
            }
            Mono(refText, color = c.fgDim, size = 10)
            ProgressLine((calories / calorieRef).toFloat())
        } else {
            Mono("journaling intake — no reference set", color = c.fgFaint, size = 10)
        }
        Spacer(Modifier.height(14.dp))
        DividerLine()
        Spacer(Modifier.height(12.dp))
        // PROTEIN — a goal (floor) framed positively.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Mono("PROTEIN", color = c.fgDim, size = 10, weight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.Bottom) {
                    SerifNumber(protein.toInt().toString(), size = 44)
                    SerifNumber("g${if (day.hasIncompleteProtein) "+" else ""}${if (proteinGoal > 0) " / ${proteinGoal}g" else ""}", color = c.fgDim, size = 20, italic = true)
                }
            }
            if (proteinGoal > 0) {
                val toGo = proteinGoal - protein.toInt()
                if (toGo <= 0) {
                    Mono("✓ GOAL HIT", color = c.ok, size = 11, weight = FontWeight.Bold)
                } else {
                    Mono("${toGo}g TO GOAL", color = c.fgDim, size = 11, weight = FontWeight.Bold)
                }
            }
        }
        if (proteinGoal > 0) ProgressLine((protein / proteinGoal).toFloat(), c.accent)
    }
}

@Composable
fun NutrientReferenceStrip(state: AppState) {
    val c = LocalFjColors.current
    val day = state.day
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line)).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NutrientCard(
                label = "ADDED SUGAR",
                value = day.addedSugarG.toInt().withPlus(day.hasIncompleteSugar),
                unit = "g",
                reference = "watch ${PersonalNutritionReference.addedSugarWatchlineG}g",
                progress = day.addedSugarG / PersonalNutritionReference.addedSugarWatchlineG,
                color = c.warn,
                modifier = Modifier.weight(1f),
            )
            NutrientCard(
                label = "SODIUM",
                value = day.sodiumMg.toInt().withPlus(day.hasIncompleteSodium),
                unit = "mg",
                reference = "limit ${PersonalNutritionReference.sodiumLimitMg}",
                progress = day.sodiumMg / PersonalNutritionReference.sodiumLimitMg,
                color = c.warn,
                modifier = Modifier.weight(1f),
            )
            NutrientCard(
                label = "FIBER",
                value = day.fiberG.toInt().withPlus(day.hasIncompleteFiber),
                unit = "g",
                reference = "goal ${PersonalNutritionReference.fiberGoalG}g",
                progress = day.fiberG / PersonalNutritionReference.fiberGoalG,
                color = c.accent,
                modifier = Modifier.weight(1f),
            )
        }
        if (day.incompleteNutrients.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Mono("+ = missing ${day.incompleteNutrients.joinToString(", ")}.", color = c.fgFaint, size = 9)
        }
    }
}

@Composable
private fun NutrientCard(label: String, value: String, unit: String, reference: String, progress: Double, color: Color, modifier: Modifier) {
    val c = LocalFjColors.current
    Column(modifier.border(BorderStroke(1.dp, c.lineDim)).padding(8.dp)) {
        Mono(label, color = c.fgFaint, size = 8, weight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.Bottom) {
            SerifNumber(value, size = 22)
            Mono(unit, color = c.fgDim, size = 9)
        }
        Mono(reference, color = c.fgDim, size = 8)
        Spacer(Modifier.height(5.dp))
        ProgressLine(progress.toFloat(), color)
    }
}

@Composable
fun MealSection(
    n: String,
    title: String,
    entries: List<com.harut.calorytrack.model.MealEntry>,
    showLlmConfidence: Boolean = true,
    onDeleteMeal: ((com.harut.calorytrack.model.MealEntry) -> Unit)? = null,
    onDuplicateMeal: ((com.harut.calorytrack.model.MealEntry) -> Unit)? = null,
    onEditFoodItem: ((FoodItem) -> Unit)? = null,
) {
    val c = LocalFjColors.current
    val items = entries.flatMap { it.items }
    val kcal = items.sumOf { it.calories }.toInt()
    val prot = items.sumOf { it.proteinG ?: 0.0 }.toInt()
    Column(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
        Row(Modifier.fillMaxWidth().background(c.panel).padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                Mono(n, color = c.fgFaint, size = 11, weight = FontWeight.Bold)
                SerifNumber(title, size = 22)
            }
            if (items.isEmpty()) Mono("— EMPTY —", color = c.fgFaint, size = 10) else Row {
                SerifNumber(kcal.toString(), size = 18)
                Spacer(Modifier.width(8.dp))
                Mono("${prot}g·P", color = c.fgDim, size = 10)
            }
        }
        if (items.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Mono("Nothing logged yet.", color = c.fgFaint, size = 12)
                Mono("+ ADD", color = c.fg, size = 10, weight = FontWeight.Bold)
            }
        } else {
            entries.forEach { entry ->
                entry.items.forEach { MealItemRow(it, showConfidence = showLlmConfidence, onEdit = onEditFoodItem) }
                if (onDeleteMeal != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mono(
                            entry.mealName,
                            color = c.fgFaint,
                            size = 9,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            onDuplicateMeal?.let {
                                Box(Modifier.clickable { it(entry) }) {
                                    Mono("DUPLICATE", color = c.fgDim, size = 9, weight = FontWeight.Bold)
                                }
                            }
                            Box(Modifier.clickable { onDeleteMeal(entry) }) {
                                Mono("DELETE", color = c.warn, size = 9, weight = FontWeight.Bold)
                            }
                        }
                    }
                    DividerLine()
                }
            }
        }
    }
}

@Composable
fun MealItemRow(item: FoodItem, showConfidence: Boolean = true, onEdit: ((FoodItem) -> Unit)? = null) {
    val c = LocalFjColors.current
    val modifier = if (onEdit != null) Modifier.clickable { onEdit(item) } else Modifier
    Column(modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Mono("·", color = c.fgFaint, size = 9)
            androidx.compose.material3.Text(
                item.name,
                modifier = Modifier.weight(1f),
                color = c.fg,
                fontFamily = FjType.sans,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            SerifNumber(item.calories.toInt().toString(), size = 18)
        }
        val parts = buildList {
            item.proteinG?.let { add("${it.toInt()}g P") }
            item.carbsG?.let { add("${it.toInt()}g C") }
            item.fatG?.let { add("${it.toInt()}g F") }
            item.fiberG?.let { add("${it.toInt()}g Fiber") }
            item.addedSugarG?.let { add("${it.toInt()}g Added sugar") }
            item.sodiumMg?.let { add("${it.toInt()}mg Na") }
        }
        if (item.quantity != null || parts.isNotEmpty() || (showConfidence && item.confidence != null)) {
            Spacer(Modifier.height(4.dp))
            Column(Modifier.padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item.quantity?.let { Mono(it, color = c.fgFaint, size = 9) }
                if (parts.isNotEmpty()) {
                    Mono(parts.joinToString(" · "), color = c.fgDim, size = 9)
                }
                if (showConfidence) {
                    item.confidence?.let {
                        Mono("${if (it < 0.7) "◐" else "●"} ${(it * 100).toInt()}%", color = if (it < 0.7) c.warn else c.fgFaint, size = 9, weight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    DividerLine()
}

private fun Int.withPlus(incomplete: Boolean) = "$this${if (incomplete) "+" else ""}"

fun com.harut.calorytrack.model.DayStatus.displayName(): String = when (this) {
    com.harut.calorytrack.model.DayStatus.DRAFT -> "OPEN"
    com.harut.calorytrack.model.DayStatus.REVIEWED -> "REVIEWED"
    com.harut.calorytrack.model.DayStatus.SYNCED -> "SYNCED"
    com.harut.calorytrack.model.DayStatus.REVIEWED_NEEDS_RESYNC -> "RESYNC"
}
