package com.harut.calorytrack.data

import com.harut.calorytrack.data.db.DailyTargetEntity
import com.harut.calorytrack.data.db.DayLogEntity
import com.harut.calorytrack.data.db.MealEntryEntity
import com.harut.calorytrack.data.db.FoodItemEntryEntity
import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 1,
    val timestamp: Long = System.currentTimeMillis(),
    val targets: List<DailyTargetEntity>,
    val dayLogs: List<DayLogEntity>,
    val mealEntries: List<MealEntryEntity>,
    val foodItems: List<FoodItemEntryEntity>,
) {
    fun validationError(): String? {
        if (schemaVersion != 1) return "Unsupported backup schema version: $schemaVersion"
        if (targets.isEmpty()) return "Backup has no daily reference row."

        val duplicateDays = dayLogs.groupBy { it.date }.filterValues { it.size > 1 }.keys
        if (duplicateDays.isNotEmpty()) return "Backup contains duplicate day rows: ${duplicateDays.first()}"

        val positiveMealIds = mealEntries.map { it.id }.filter { it > 0 }
        if (positiveMealIds.size != positiveMealIds.toSet().size) return "Backup contains duplicate meal IDs."

        val positiveFoodIds = foodItems.map { it.id }.filter { it > 0 }
        if (positiveFoodIds.size != positiveFoodIds.toSet().size) return "Backup contains duplicate food item IDs."

        val dayDates = dayLogs.map { it.date }.toSet()
        val orphanMeal = mealEntries.firstOrNull { it.date !in dayDates }
        if (orphanMeal != null) return "Backup meal '${orphanMeal.mealName}' has no parent day ${orphanMeal.date}."

        val mealIds = mealEntries.map { it.id }.toSet()
        val orphanItem = foodItems.firstOrNull { it.mealEntryId !in mealIds }
        if (orphanItem != null) return "Backup item '${orphanItem.name}' has no parent meal."

        return null
    }
}
