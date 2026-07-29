package com.harut.calorytrack.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AddMode
import com.harut.calorytrack.AppState
import com.harut.calorytrack.Tab
import com.harut.calorytrack.model.MealType
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.FoodItem

@Composable
fun AddScreen(state: AppState) {
    val c = LocalFjColors.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenHeader(
                eyebrow = "New Entry · Import",
                titleItalic = "Add ",
                title = "meal",
                right = { StatusTag(state.addMode.name, kind = "accent") },
                meta = "strict JSON only"
            )
            Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
                HairlineButton("PASTE JSON", Modifier.weight(1f), primary = state.addMode == AddMode.PASTE) { state.addMode = AddMode.PASTE }
                HairlineButton("MANUAL", Modifier.weight(1f), primary = state.addMode == AddMode.MANUAL) { state.addMode = AddMode.MANUAL }
            }
            when (state.addMode) {
                AddMode.PASTE -> PasteImportPanel(state, context)
                AddMode.MANUAL -> ManualPanel(state)
            }
        }
        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
            HairlineButton("CANCEL", Modifier.weight(0.8f)) { state.selectedTab = Tab.TODAY }
            when (state.addMode) {
                AddMode.PASTE -> {
                    HairlineButton("↳ SAVE TO TODAY", Modifier.weight(2.0f), primary = true, enabled = state.importPreview != null) { state.saveImport() }
                }
                AddMode.MANUAL -> {
                    HairlineButton(
                        if (state.editingFoodItem != null) "↳ UPDATE ITEM" else "↳ SAVE MANUAL",
                        Modifier.weight(2.0f),
                        primary = true
                    ) { state.addManualMeal() }
                }
            }
        }
    }
}

@Composable
private fun PasteImportPanel(state: AppState, context: Context) {
    val c = LocalFjColors.current
    Column(Modifier.padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Mono("JSON · INPUT", color = c.fgDim, size = 10, weight = FontWeight.Bold)
            val validationLabel = when {
                state.importPreview != null -> "✓ VALIDATED"
                state.importError != null -> "INVALID JSON"
                else -> "AWAITING JSON"
            }
            val validationColor = when {
                state.importPreview != null -> c.ok
                state.importError != null -> c.warn
                else -> c.fgDim
            }
            Mono(validationLabel, color = validationColor, size = 10, weight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = state.importText,
            onValueChange = {
                state.importText = it
                if (state.autoValidateOnPaste) {
                    state.validateImport(isAuto = true)
                }
            },
            textStyle = TextStyle(fontFamily = FjType.mono, fontSize = 10.sp, color = c.fg, lineHeight = 15.sp),
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(c.panel)
                .border(BorderStroke(1.dp, c.line))
                .padding(12.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HairlineButton("COPY PROMPT", Modifier.weight(1f), onClick = {
                context.copyText(state.llmPrompt)
                state.toast = "Prompt copied."
            })
            HairlineButton("PASTE CLIPBOARD", Modifier.weight(1f), onClick = {
                val pasted = context.readClipboard()
                if (pasted.isNotBlank()) {
                    state.importText = pasted
                    if (state.autoValidateOnPaste) {
                        state.validateImport(isAuto = true)
                    }
                }
                state.toast = "Clipboard pasted."
            })
        }
        Spacer(Modifier.height(8.dp))
        Row {
            HairlineButton("CLEAR", Modifier.fillMaxWidth(), onClick = {
                state.importText = ""
                state.importPreview = null
                state.importError = null
            })
        }
    }
    state.importError?.let { WarningBlock("IMPORT ERROR", it) }
    state.importPreview?.let { preview ->
        val mealCountLabel = if (preview.meals.size == 1) "1 MEAL" else "${preview.meals.size} MEALS"
        SectionRule("IMPORT REVIEW", "$mealCountLabel · ${preview.date}")
        if (preview.date != state.day.date) {
            WarningBlock("DATE DIFFERS", "Imported ${preview.date}; saving to ${state.day.date}.")
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                HairlineButton("↳ USE ACTIVE DATE (${state.day.date})", Modifier.fillMaxWidth()) {
                    state.useActiveDayDateInImport()
                }
            }
        }
        // One section per meal, so a full-day paste is split into its meal types.
        preview.meals.forEach { meal ->
            SectionRule(meal.mealType.name, "${meal.mealName} · ${meal.calories.toInt()} kcal")
            meal.items.forEach { MealItemRow(it, showConfidence = state.showLlmConfidence) }
        }
        Row(Modifier.fillMaxWidth().background(c.panelStrong).border(BorderStroke(1.dp, c.line))) {
            MacroCell("DAY CALORIES", preview.totalCalories.toInt().toString(), "kcal", Modifier.weight(1f))
            MacroCell("DAY PROTEIN", preview.totalProteinG.toInt().toString(), "g", Modifier.weight(1f))
            MacroCell("MATCH", preview.matchPercent.toString(), "%", Modifier.weight(1f))
        }
        preview.warnings.forEach { WarningBlock("TOTAL WARNING", it) }
        if (preview.allAssumptions.isNotEmpty()) {
            SectionRule("ASSUMPTIONS FROM LLM", "from LLM")
            preview.allAssumptions.forEach { AssumptionRow(it) }
        }
        if (preview.allReviewQuestions.isNotEmpty()) {
            SectionRule("REVIEW QUESTIONS")
            preview.allReviewQuestions.forEach { AssumptionRow(it, question = true) }
        }
        preview.lowConfidenceItem?.let {
            WarningBlock("LOW CONFIDENCE", "${it.name}: ${(it.confidence!! * 100).toInt()}%. Confirm before saving.")
        }
    }
}

@Composable
private fun ManualPanel(state: AppState) {
    val c = LocalFjColors.current
    val panelTitle = when {
        state.editingFoodItem != null -> "EDIT ITEM"
        else -> "MANUAL ENTRY"
    }
    val panelSub = when {
        state.editingFoodItem != null -> "tap update when done"
        else -> "quick add"
    }
    SectionRule(panelTitle, panelSub)

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
        Mono("MEAL TYPE", color = c.fgDim, size = 10, weight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.lineDim))) {
            MealType.entries.filter { it != MealType.CUSTOM }.forEach { type ->
                val isSelected = state.manualMealType == type
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (isSelected) c.accent else Color.Transparent)
                        .border(BorderStroke(0.5.dp, c.lineDim))
                        .clickable { state.manualMealType = type }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Mono(type.name, color = if (isSelected) c.accentInk else c.fgDim, size = 10, weight = FontWeight.Bold)
                }
            }
        }
    }

    FieldJournalInput("Food name", state.manualName) { state.manualName = it }
    FieldJournalInput("Calories (kcal)", state.manualCalories) { state.manualCalories = it }
    FieldJournalInput("Protein grams (optional)", state.manualProtein) { state.manualProtein = it }
    FieldJournalInput("Carbs grams (optional)", state.manualCarbs) { state.manualCarbs = it }
    FieldJournalInput("Fat grams (optional)", state.manualFat) { state.manualFat = it }
    FieldJournalInput("Fiber grams (optional)", state.manualFiber) { state.manualFiber = it }
    FieldJournalInput("Total sugar grams (optional)", state.manualSugar) { state.manualSugar = it }
    FieldJournalInput("Added/free sugar grams (optional)", state.manualAddedSugar) { state.manualAddedSugar = it }
    FieldJournalInput("Sodium mg (optional)", state.manualSodium) { state.manualSodium = it }

    if (state.editingFoodItem != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
            HairlineButton("CANCEL EDIT", Modifier.fillMaxWidth(), danger = true) {
                state.cancelManualEdit()
            }
        }
    }

    Spacer(Modifier.height(16.dp))
}
