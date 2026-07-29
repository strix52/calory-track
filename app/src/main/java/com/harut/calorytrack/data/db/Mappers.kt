package com.harut.calorytrack.data.db

import com.harut.calorytrack.model.DailyTarget
import com.harut.calorytrack.model.DayLog
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.DayType
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val DbJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

fun DailyTarget.toEntity() = DailyTargetEntity(
    dayType = SINGLE_TARGET_KEY,
    calories = calories,
    proteinG = proteinG,
)

fun DailyTargetEntity.toDomain() = DailyTarget(
    calories = calories,
    proteinG = proteinG,
)

/** There is one reference row now; this is its fixed primary key. */
const val SINGLE_TARGET_KEY = "DEFAULT"

fun DayLogEntity.toDomain(meals: List<MealEntry>) = DayLog(
    date = LocalDate.parse(date),
    entryNumber = entryNumber,
    dayType = DayType.valueOf(dayType),
    status = DayStatus.valueOf(status),
    meals = meals,
    healthConnectRecordId = healthConnectRecordId,
    targetCalories = targetCalories,
    targetProteinG = targetProteinG,
)

fun MealEntry.toEntity() = MealEntryEntity(
    id = if (id > 0) id else 0,
    date = date.toString(),
    mealType = mealType.name,
    mealName = mealName,
    source = source.name,
    confidence = confidence,
    assumptionsJson = DbJson.encodeToString(assumptions),
    reviewQuestionsJson = DbJson.encodeToString(reviewQuestions),
)

fun MealEntryEntity.toDomain(items: List<FoodItem>) = MealEntry(
    id = id,
    date = LocalDate.parse(date),
    mealType = MealType.valueOf(mealType),
    mealName = mealName,
    source = MealSource.valueOf(source),
    confidence = confidence,
    items = items,
    assumptions = DbJson.decodeFromString(assumptionsJson),
    reviewQuestions = DbJson.decodeFromString(reviewQuestionsJson),
)

fun FoodItem.toEntity(mealEntryId: Long = 0) = FoodItemEntryEntity(
    id = id,
    mealEntryId = mealEntryId,
    name = name,
    calories = calories,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    sugarG = sugarG,
    addedSugarG = addedSugarG,
    sodiumMg = sodiumMg,
    quantity = quantity,
    confidence = confidence,
    notes = notes,
)

fun FoodItemEntryEntity.toDomain() = FoodItem(
    name = name,
    calories = calories,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fiberG = fiberG,
    sugarG = sugarG,
    addedSugarG = addedSugarG,
    sodiumMg = sodiumMg,
    quantity = quantity,
    confidence = confidence,
    notes = notes,
    id = id,
)
