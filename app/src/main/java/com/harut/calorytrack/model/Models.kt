package com.harut.calorytrack.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

enum class DayType { GYM, REST, CUSTOM }
enum class DayStatus { DRAFT, REVIEWED, SYNCED, REVIEWED_NEEDS_RESYNC }
enum class MealType { BREAKFAST, LUNCH, DINNER, SNACKS, CUSTOM }
// BARCODE is retained so existing rows created by the removed scanner remain readable.
enum class MealSource { MANUAL, JSON_IMPORT, BARCODE }

/**
 * A soft, optional daily reference — not a limit. [calories] is a reference line the
 * user can glance at; [proteinG] is a goal (a floor) to aim for. A value of 0 means
 * "not set" and the app hides that line entirely.
 */
data class DailyTarget(
    val calories: Int,
    val proteinG: Int,
)

@Serializable
data class FoodItem(
    val name: String,
    val calories: Double,
    val proteinG: Double? = null,
    val carbsG: Double? = null,
    val fatG: Double? = null,
    val fiberG: Double? = null,
    val sugarG: Double? = null,
    val addedSugarG: Double? = null,
    val sodiumMg: Double? = null,
    val quantity: String? = null,
    val confidence: Double? = null,
    val notes: String? = null,
    val id: Long = 0,
)

data class MealEntry(
    val id: Long,
    val date: LocalDate,
    val mealType: MealType,
    val mealName: String,
    val source: MealSource,
    val confidence: String? = null,
    val items: List<FoodItem>,
    val assumptions: List<String> = emptyList(),
    val reviewQuestions: List<String> = emptyList(),
) {
    val calories: Double get() = items.sumOf { it.calories }
    val proteinG: Double get() = items.sumOf { it.proteinG ?: 0.0 }
    val carbsG: Double get() = items.sumOf { it.carbsG ?: 0.0 }
    val fatG: Double get() = items.sumOf { it.fatG ?: 0.0 }
    val fiberG: Double get() = items.sumOf { it.fiberG ?: 0.0 }
    val sugarG: Double get() = items.sumOf { it.sugarG ?: 0.0 }
    val addedSugarG: Double get() = items.sumOf { it.addedSugarG ?: 0.0 }
    val sodiumMg: Double get() = items.sumOf { it.sodiumMg ?: 0.0 }
    val hasIncompleteProtein: Boolean get() = items.any { it.proteinG == null }
    val hasIncompleteFiber: Boolean get() = items.any { it.fiberG == null }
    val hasIncompleteSugar: Boolean get() = items.any { it.addedSugarG == null }
    val hasIncompleteSodium: Boolean get() = items.any { it.sodiumMg == null }
}

data class DayLog(
    val date: LocalDate,
    val entryNumber: Int,
    val dayType: DayType,
    val status: DayStatus,
    val meals: List<MealEntry>,
    val healthConnectRecordId: String? = null,
    // Goal frozen at commit time; null means "use the current global reference".
    val targetCalories: Int? = null,
    val targetProteinG: Int? = null,
) {
    /** The goal to grade this day against: its frozen snapshot, else the live one. */
    fun effectiveCalorieTarget(current: DailyTarget): Int = targetCalories ?: current.calories
    fun effectiveProteinTarget(current: DailyTarget): Int = targetProteinG ?: current.proteinG

    val calories: Double get() = meals.sumOf { it.calories }
    val proteinG: Double get() = meals.sumOf { it.proteinG }
    val carbsG: Double get() = meals.sumOf { it.carbsG }
    val fatG: Double get() = meals.sumOf { it.fatG }
    val fiberG: Double get() = meals.sumOf { it.fiberG }
    val sugarG: Double get() = meals.sumOf { it.sugarG }
    val addedSugarG: Double get() = meals.sumOf { it.addedSugarG }
    val sodiumMg: Double get() = meals.sumOf { it.sodiumMg }
    val hasIncompleteProtein: Boolean get() = meals.any { it.hasIncompleteProtein }
    val hasIncompleteFiber: Boolean get() = meals.any { it.hasIncompleteFiber }
    val hasIncompleteSugar: Boolean get() = meals.any { it.hasIncompleteSugar }
    val hasIncompleteSodium: Boolean get() = meals.any { it.hasIncompleteSodium }
    val incompleteNutrients: List<String>
        get() = buildList {
            if (hasIncompleteProtein) add("protein")
            if (hasIncompleteSugar) add("added sugar")
            if (hasIncompleteSodium) add("sodium")
            if (hasIncompleteFiber) add("fiber")
        }

    fun meal(mealType: MealType): List<MealEntry> = meals.filter { it.mealType == mealType }
}

object PersonalNutritionReference {
    const val addedSugarWatchlineG = 36
    const val addedSugarUpperContextG = 50
    const val sodiumLimitMg = 2000
    const val fiberGoalG = 30
}

data class WeekDaySummary(
    val date: LocalDate,
    val dayType: DayType,
    val status: DayStatus,
    val calories: Double,
    val proteinG: Double,
    val addedSugarG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val fiberG: Double = 0.0,
    // Frozen goal for this day, if committed; null falls back to the live reference.
    val targetCalories: Int? = null,
    val targetProteinG: Int? = null,
)

data class ImportPreview(
    val date: LocalDate,
    val meals: List<MealEntry>,
    val warnings: List<String>,
    val providedCalories: Double?,
    val providedProteinG: Double?,
) {
    /** Convenience for the common single-meal case. */
    val meal: MealEntry get() = meals.first()
    val totalCalories: Double get() = meals.sumOf { it.calories }
    val totalProteinG: Double get() = meals.sumOf { it.proteinG }
    val allAssumptions: List<String> get() = meals.flatMap { it.assumptions }
    val allReviewQuestions: List<String> get() = meals.flatMap { it.reviewQuestions }
    val lowConfidenceItem: FoodItem? get() = meals.flatMap { it.items }.firstOrNull { (it.confidence ?: 1.0) < 0.7 }

    val matchPercent: Int
        get() {
            val provided = providedCalories ?: return 100
            if (provided <= 0.0) return 100
            return ((totalCalories / provided) * 100.0).roundToInt()
        }
}

/**
 * Top-level import envelope. Supports two shapes:
 *  - Multi-meal day: a [meals] array, each with its own meal_type.
 *  - Single meal (legacy): meal_type + items at the top level.
 */
@Serializable
data class DayImportJson(
    @SerialName("schema_version") val schemaVersion: Int,
    val date: String,
    val meals: List<MealJson>? = null,
    // Single-meal fallback fields (legacy shape):
    @SerialName("meal_type") val mealType: String? = null,
    @SerialName("meal_name") val mealName: String? = null,
    val confidence: String? = null,
    val items: List<FoodItemJson> = emptyList(),
    val totals: TotalsJson? = null,
    @SerialName("day_totals") val dayTotals: TotalsJson? = null,
    val assumptions: List<String> = emptyList(),
    @SerialName("review_questions") val reviewQuestions: List<String> = emptyList(),
)

@Serializable
data class MealJson(
    @SerialName("meal_type") val mealType: String? = null,
    @SerialName("meal_name") val mealName: String? = null,
    val confidence: String? = null,
    val items: List<FoodItemJson> = emptyList(),
    val totals: TotalsJson? = null,
    val assumptions: List<String> = emptyList(),
    @SerialName("review_questions") val reviewQuestions: List<String> = emptyList(),
)

@Serializable
data class FoodItemJson(
    val name: String? = null,
    val calories: Double? = null,
    @SerialName("protein_g") val proteinG: Double? = null,
    @SerialName("carbs_g") val carbsG: Double? = null,
    @SerialName("fat_g") val fatG: Double? = null,
    @SerialName("fiber_g") val fiberG: Double? = null,
    @SerialName("sugar_g") val sugarG: Double? = null,
    @SerialName("added_sugar_g") val addedSugarG: Double? = null,
    @SerialName("sodium_mg") val sodiumMg: Double? = null,
    val quantity: String? = null,
    val confidence: Double? = null,
    val notes: String? = null,
)

@Serializable
data class TotalsJson(
    val calories: Double? = null,
    @SerialName("protein_g") val proteinG: Double? = null,
    @SerialName("carbs_g") val carbsG: Double? = null,
    @SerialName("fat_g") val fatG: Double? = null,
    @SerialName("fiber_g") val fiberG: Double? = null,
    @SerialName("sugar_g") val sugarG: Double? = null,
    @SerialName("added_sugar_g") val addedSugarG: Double? = null,
    @SerialName("sodium_mg") val sodiumMg: Double? = null,
)

fun Double.cleanInt(): String = roundToInt().toString()
fun Double.cleanKcal(): String = roundToInt().toString()
