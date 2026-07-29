package com.harut.calorytrack.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AppState
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.MealType

@Composable
fun ReviewScreen(state: AppState) {
    val c = LocalFjColors.current
    val day = state.day
    val dayOfWeekFormatted = day.date.dayOfWeek.name.lowercase().replaceFirstChar { it.titlecase() }
    val monthFormatted = day.date.month.name.lowercase().replaceFirstChar { it.titlecase() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Review estimates · before sync", "$dayOfWeekFormatted,", "$monthFormatted ${day.date.dayOfMonth}", right = { StatusTag(if (state.reviewConfirmed) "ACCEPTED" else "CHECK", kind = if (state.reviewConfirmed) "ok" else "warn") }, meta = "entry No. ${day.entryNumber}")
        HeroTotals(state)
        NutrientReferenceStrip(state)
        SectionRule("MEALS · ${day.meals.size}", "accept estimates before sync")
        MealSection("I.", "Breakfast", day.meal(MealType.BREAKFAST))
        MealSection("II.", "Lunch", day.meal(MealType.LUNCH))
        MealSection("III.", "Dinner", day.meal(MealType.DINNER))
        MealSection("IV.", "Snacks", day.meal(MealType.SNACKS))

        SectionRule("ASSUMPTIONS FROM LLM", "review assumptions")
        val assumptions = day.meals.flatMap { it.assumptions }
        if (assumptions.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(18.dp)) {
                Mono("No assumptions logged.", color = c.fgFaint, size = 12)
            }
        } else {
            assumptions.forEach { AssumptionRow(it) }
        }

        SectionRule("QUESTIONS FROM LLM", "items that could change totals")
        val questions = day.meals.flatMap { it.reviewQuestions }
        if (questions.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(18.dp)) {
                Mono("No review questions logged.", color = c.fgFaint, size = 12)
            }
        } else {
            questions.forEach { AssumptionRow(it, question = true) }
        }

        val lowConfidenceItems = day.meals.flatMap { it.items }.filter { (it.confidence ?: 1.0) < 0.7 }
        if (lowConfidenceItems.isNotEmpty()) {
            SectionRule("LOW CONFIDENCE ITEMS", "${lowConfidenceItems.size} item(s)")
            lowConfidenceItems.forEach {
                WarningBlock("CHECK ${it.name.uppercase()}", "Confidence ${(it.confidence!! * 100).toInt()}%. Confirm the portion and ingredients before syncing.")
            }
        }

        val notes = day.meals.flatMap { meal -> meal.items.mapNotNull { item -> item.notes?.takeIf { it.isNotBlank() }?.let { "${item.name}: $it" } } }
        if (notes.isNotEmpty()) {
            SectionRule("ITEM NOTES", "derivation details")
            notes.forEach { AssumptionRow(it) }
        }

        if (day.incompleteNutrients.isNotEmpty()) {
            WarningBlock("INCOMPLETE NUTRIENTS", "Some items are missing ${day.incompleteNutrients.joinToString(", ")}. Totals with + are lower-bound estimates.")
        }

        Row(Modifier.fillMaxWidth().padding(18.dp).border(BorderStroke(1.5.dp, if (state.reviewConfirmed) c.ok else c.fg)).background(if (state.reviewConfirmed) c.okSoft else Color.Transparent).clickable {
            state.reviewConfirmed = !state.reviewConfirmed
            if (state.reviewConfirmed) state.markReviewed()
        }.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(22.dp).background(if (state.reviewConfirmed) c.ok else Color.Transparent).border(BorderStroke(1.5.dp, if (state.reviewConfirmed) c.ok else c.fg)), contentAlignment = Alignment.Center) {
                Mono(if (state.reviewConfirmed) "✓" else "", color = c.accentInk, size = 12)
            }
            Column(Modifier.weight(1f)) {
                SerifNumber("I accept these estimates.", size = 17)
                androidx.compose.material3.Text("Marking reviewed means the visible estimates are good enough for your journal and Health Connect daily summary. Edits can still be made locally and will require resync.", color = c.fgDim, fontFamily = FjType.sans, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        HairlineButton(
            text = "↳ SYNC DAILY SUMMARY",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            primary = true,
            enabled = state.reviewConfirmed,
        ) { state.syncReviewedDay() }
        Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.clickable { state.showingReview = false }) {
                Mono("← BACK TO EDIT", color = c.fg, size = 10, weight = FontWeight.Bold)
            }
            Box(Modifier.clickable { state.showingReview = false }) {
                Mono("SKIP SYNC ·", color = c.fgDim, size = 10, weight = FontWeight.Bold)
            }
        }
        CenterMono("— REVIEW · ${day.entryNumber} —", c.fgFaint, 9)
    }
}
