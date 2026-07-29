package com.harut.calorytrack.data

import com.harut.calorytrack.model.DayImportJson
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.FoodItemJson
import com.harut.calorytrack.model.ImportPreview
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealJson
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import com.harut.calorytrack.model.TotalsJson
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.math.abs

sealed interface ImportResult {
    data class Success(val preview: ImportPreview) : ImportResult
    data class Error(val message: String) : ImportResult
}

class ImportParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        explicitNulls = false
    }

    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) return trimmed

        val jsonBlockRegex = """```(?:json)?\s*(\{[\s\S]*?\})\s*```""".toRegex()
        val match = jsonBlockRegex.find(trimmed)
        if (match != null) {
            return match.groupValues[1].trim()
        }

        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start != -1 && end != -1 && end > start) {
            return trimmed.substring(start, end + 1).trim()
        }

        return raw
    }

    /** Thrown internally during parsing to short-circuit with a user-facing message. */
    private class ImportException(message: String) : Exception(message)

    fun parse(raw: String, id: Long = System.currentTimeMillis()): ImportResult {
        val jsonString = extractJson(raw)
        val parsed = try {
            json.decodeFromString<DayImportJson>(jsonString)
        } catch (_: SerializationException) {
            return ImportResult.Error("Invalid JSON. Paste strict JSON only, then ask the external LLM to fix the format.")
        } catch (_: IllegalArgumentException) {
            return ImportResult.Error("Invalid JSON. Paste strict JSON only, then ask the external LLM to fix the format.")
        }

        if (parsed.schemaVersion != 1) {
            return ImportResult.Error("Unsupported schema_version ${parsed.schemaVersion}. This app currently supports schema_version 1.")
        }
        val date = try {
            LocalDate.parse(parsed.date)
        } catch (_: IllegalArgumentException) {
            return ImportResult.Error("Invalid date. Use ISO format like 2026-05-19.")
        }

        // Normalize both shapes into a list of MealJson.
        val mealJsons: List<MealJson> = when {
            !parsed.meals.isNullOrEmpty() -> parsed.meals
            parsed.items.isNotEmpty() -> listOf(
                MealJson(
                    mealType = parsed.mealType,
                    mealName = parsed.mealName,
                    confidence = parsed.confidence,
                    items = parsed.items,
                    totals = parsed.totals,
                    assumptions = parsed.assumptions,
                    reviewQuestions = parsed.reviewQuestions,
                )
            )
            else -> return ImportResult.Error("Missing meals. Add at least one meal with at least one food item.")
        }

        val warnings = mutableListOf<String>()
        val meals = try {
            mealJsons.mapIndexed { mealIndex, mealJson ->
                val mealLabel = if (mealJsons.size > 1) "Meal ${mealIndex + 1}" else "Meal"
                buildMeal(mealJson, date, id + mealIndex, mealLabel, warnings)
            }
        } catch (e: ImportException) {
            return ImportResult.Error(e.message ?: "Invalid import.")
        }

        // Day-level total reconciliation (top-level totals, when provided).
        val dayCalories = meals.sumOf { it.calories }
        val dayProtein = meals.sumOf { it.proteinG }
        val dayTotals = parsed.dayTotals ?: parsed.totals?.takeIf { mealJsons.size > 1 || parsed.meals != null }
        dayTotals?.calories?.let {
            if (abs(it - dayCalories) > 5.0) warnings += "Provided day calories do not match item total: ${it.toInt()} vs ${dayCalories.toInt()} kcal."
        }
        dayTotals?.proteinG?.let {
            if (abs(it - dayProtein) > 1.0) warnings += "Provided day protein does not match item total: ${it.toInt()} vs ${dayProtein.toInt()} g."
        }

        return ImportResult.Success(
            ImportPreview(
                date = date,
                meals = meals,
                warnings = warnings,
                providedCalories = dayTotals?.calories ?: dayCalories,
                providedProteinG = dayTotals?.proteinG ?: dayProtein,
            )
        )
    }

    private fun buildMeal(
        mealJson: MealJson,
        date: LocalDate,
        id: Long,
        mealLabel: String,
        warnings: MutableList<String>,
    ): MealEntry {
        if (mealJson.items.isEmpty()) throw ImportException("$mealLabel has no items.")
        val items = mealJson.items.mapIndexed { index, item ->
            buildItem(item, "$mealLabel · item ${index + 1}")
        }
        val mealType = parseMealType(mealJson.mealType)
        val mealName = mealJson.mealName?.trim().orEmpty().ifBlank {
            mealJson.mealType?.replaceFirstChar { it.titlecase() } ?: mealType.name.lowercase().replaceFirstChar { it.titlecase() }
        }
        val meal = MealEntry(
            id = id,
            date = date,
            mealType = mealType,
            mealName = mealName,
            source = MealSource.JSON_IMPORT,
            confidence = mealJson.confidence,
            items = items,
            assumptions = mealJson.assumptions,
            reviewQuestions = mealJson.reviewQuestions,
        )
        // Per-meal total reconciliation.
        mealJson.totals?.calories?.let {
            if (abs(it - meal.calories) > 5.0) warnings += "$mealName: provided calories ${it.toInt()} ≠ item total ${meal.calories.toInt()} kcal."
        }
        mealJson.totals?.proteinG?.let {
            if (abs(it - meal.proteinG) > 1.0) warnings += "$mealName: provided protein ${it.toInt()} ≠ item total ${meal.proteinG.toInt()} g."
        }
        return meal
    }

    private fun buildItem(item: FoodItemJson, label: String): FoodItem {
        val name = item.name?.trim().orEmpty()
        if (name.isBlank()) throw ImportException("$label is missing a name.")
        val calories = item.calories ?: throw ImportException("$label ($name) is missing calories.")
        val nums = listOfNotNull(
            calories, item.proteinG, item.carbsG, item.fatG, item.fiberG, item.sugarG, item.addedSugarG, item.sodiumMg, item.confidence,
        )
        if (nums.any { !it.isFinite() }) throw ImportException("$label ($name) contains a non-finite nutrition value.")
        if (nums.any { it < 0.0 }) throw ImportException("$label ($name) contains a negative nutrition value.")
        if (item.confidence != null && item.confidence > 1.0) {
            throw ImportException("$label ($name) confidence must be between 0 and 1.")
        }
        return FoodItem(
            name = name,
            calories = calories,
            proteinG = item.proteinG,
            carbsG = item.carbsG,
            fatG = item.fatG,
            fiberG = item.fiberG,
            sugarG = item.sugarG,
            addedSugarG = item.addedSugarG,
            sodiumMg = item.sodiumMg,
            quantity = item.quantity?.trim()?.ifBlank { null },
            confidence = item.confidence,
            notes = item.notes,
        )
    }

    private fun parseMealType(raw: String?): MealType = when (raw?.trim()?.lowercase()) {
        "breakfast" -> MealType.BREAKFAST
        "lunch" -> MealType.LUNCH
        "dinner" -> MealType.DINNER
        "snack", "snacks" -> MealType.SNACKS
        else -> MealType.CUSTOM
    }
}
