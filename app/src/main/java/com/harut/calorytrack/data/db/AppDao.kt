package com.harut.calorytrack.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.harut.calorytrack.data.BackupPayload
import com.harut.calorytrack.model.DayStatus

@Dao
interface AppDao {
    @Query("SELECT * FROM daily_targets")
    suspend fun targets(): List<DailyTargetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTarget(target: DailyTargetEntity)

    @Query("SELECT * FROM day_logs WHERE date = :date")
    suspend fun day(date: String): DayLogEntity?

    @Query("SELECT * FROM day_logs ORDER BY date DESC")
    suspend fun days(): List<DayLogEntity>

    @Query("SELECT * FROM day_logs WHERE date >= :startDate AND date <= :endDate ORDER BY date")
    suspend fun daysBetween(startDate: String, endDate: String): List<DayLogEntity>

    @Query("SELECT COUNT(*) FROM day_logs")
    suspend fun dayCount(): Int

    @Query(
        """
        SELECT COUNT(*) FROM day_logs d
        WHERE d.date < :date
          AND EXISTS (SELECT 1 FROM meal_entries m WHERE m.date = d.date)
        """
    )
    suspend fun loggedDayCountBefore(date: String): Int

    @Query(
        """
        DELETE FROM day_logs
        WHERE status = 'DRAFT'
          AND date != :today
          AND NOT EXISTS (SELECT 1 FROM meal_entries m WHERE m.date = day_logs.date)
        """
    )
    suspend fun pruneEmptyDraftDays(today: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: DayLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDayIfAbsent(day: DayLogEntity): Long

    @Query("UPDATE day_logs SET status = :status, healthConnectRecordId = :recordId WHERE date = :date")
    suspend fun updateDaySync(date: String, status: String, recordId: String?)

    /**
     * Update ONLY the status, in place. Use this instead of re-inserting the day via
     * upsertDay(REPLACE): REPLACE deletes the row first, which cascade-deletes every
     * meal_entries row for that day (FK onDelete = CASCADE).
     */
    @Query("UPDATE day_logs SET status = :status WHERE date = :date")
    suspend fun updateDayStatus(date: String, status: String)

    @Query("SELECT * FROM meal_entries WHERE date = :date ORDER BY id")
    suspend fun mealsForDay(date: String): List<MealEntryEntity>

    @Query("SELECT * FROM food_item_entries WHERE mealEntryId = :mealEntryId ORDER BY id")
    suspend fun itemsForMeal(mealEntryId: Long): List<FoodItemEntryEntity>

    @Insert
    suspend fun insertMeal(meal: MealEntryEntity): Long

    @Insert
    suspend fun insertItems(items: List<FoodItemEntryEntity>)

    @Transaction
    suspend fun insertMealWithItems(meal: MealEntryEntity, items: List<FoodItemEntryEntity>) {
        val mealId = insertMeal(meal)
        insertItems(items.map { it.copy(mealEntryId = mealId) })
    }

    @Query("DELETE FROM meal_entries WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    @Query(
        """
        UPDATE food_item_entries SET
            name = :name,
            calories = :calories,
            proteinG = :proteinG,
            carbsG = :carbsG,
            fatG = :fatG,
            fiberG = :fiberG,
            sugarG = :sugarG,
            addedSugarG = :addedSugarG,
            sodiumMg = :sodiumMg,
            quantity = :quantity,
            confidence = :confidence,
            notes = :notes
        WHERE id = :id
        """
    )
    suspend fun updateFoodItem(
        id: Long,
        name: String,
        calories: Double,
        proteinG: Double?,
        carbsG: Double?,
        fatG: Double?,
        fiberG: Double?,
        sugarG: Double?,
        addedSugarG: Double?,
        sodiumMg: Double?,
        quantity: String?,
        confidence: Double?,
        notes: String?,
    )

    @Query("SELECT * FROM meal_entries")
    suspend fun allMeals(): List<MealEntryEntity>

    @Query("SELECT * FROM food_item_entries")
    suspend fun allFoodItems(): List<FoodItemEntryEntity>

    @Query("DELETE FROM daily_targets")
    suspend fun clearTargets()

    @Query("DELETE FROM day_logs")
    suspend fun clearDays()

    @Query("DELETE FROM meal_entries")
    suspend fun clearMeals()

    @Query("DELETE FROM food_item_entries")
    suspend fun clearFoodItems()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTargets(targets: List<DailyTargetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<DayLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeals(meals: List<MealEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFoodItems(items: List<FoodItemEntryEntity>)

    @Transaction
    suspend fun backupPayload(): BackupPayload {
        return BackupPayload(
            targets = targets(),
            dayLogs = days(),
            mealEntries = allMeals(),
            foodItems = allFoodItems(),
        )
    }

    @Transaction
    suspend fun ensureDay(date: String, dayType: String): DayLogEntity {
        day(date)?.let { return it }
        val candidate = DayLogEntity(
            date = date,
            entryNumber = dayCount() + 1,
            dayType = dayType,
            status = DayStatus.DRAFT.name,
        )
        insertDayIfAbsent(candidate)
        return day(date) ?: candidate
    }

    @Transaction
    suspend fun saveMealForDay(meal: MealEntryEntity, items: List<FoodItemEntryEntity>, dayType: String) {
        val existing = ensureDay(meal.date, dayType)
        val nextStatus = when (DayStatus.valueOf(existing.status)) {
            DayStatus.SYNCED -> DayStatus.REVIEWED_NEEDS_RESYNC
            else -> DayStatus.DRAFT
        }
        updateDayStatus(meal.date, nextStatus.name)
        insertMealWithItems(meal.copy(id = 0), items)
    }

    @Transaction
    suspend fun deleteMealForDay(id: Long, date: String) {
        deleteMeal(id)
        day(date)?.let { existing ->
            val nextStatus = when (DayStatus.valueOf(existing.status)) {
                DayStatus.SYNCED -> DayStatus.REVIEWED_NEEDS_RESYNC
                DayStatus.REVIEWED -> DayStatus.DRAFT
                else -> DayStatus.valueOf(existing.status)
            }
            if (nextStatus.name != existing.status) updateDayStatus(date, nextStatus.name)
        }
    }

    @Transaction
    suspend fun updateFoodItemForDay(item: FoodItemEntryEntity, date: String) {
        updateFoodItem(
            id = item.id,
            name = item.name,
            calories = item.calories,
            proteinG = item.proteinG,
            carbsG = item.carbsG,
            fatG = item.fatG,
            fiberG = item.fiberG,
            sugarG = item.sugarG,
            addedSugarG = item.addedSugarG,
            sodiumMg = item.sodiumMg,
            quantity = item.quantity,
            confidence = item.confidence,
            notes = item.notes,
        )
        day(date)?.let { existing ->
            val nextStatus = when (DayStatus.valueOf(existing.status)) {
                DayStatus.SYNCED -> DayStatus.REVIEWED_NEEDS_RESYNC
                DayStatus.REVIEWED -> DayStatus.DRAFT
                else -> DayStatus.valueOf(existing.status)
            }
            if (nextStatus.name != existing.status) updateDayStatus(date, nextStatus.name)
        }
    }

    /** Freeze the day's goal the first time it is committed; never overwrites. */
    @Query("UPDATE day_logs SET targetCalories = :cal, targetProteinG = :prot WHERE date = :date AND targetCalories IS NULL")
    suspend fun snapshotTargetIfAbsent(date: String, cal: Int, prot: Int)

    @Transaction
    suspend fun markDayStatusInTransaction(
        date: String,
        status: String,
        recordId: String?,
        dayType: String,
        snapshotCalories: Int?,
        snapshotProteinG: Int?,
    ) {
        ensureDay(date, dayType)
        updateDaySync(date, status, recordId)
        if (snapshotCalories != null && snapshotProteinG != null) {
            snapshotTargetIfAbsent(date, snapshotCalories, snapshotProteinG)
        }
    }

    @Transaction
    suspend fun restoreBackup(
        targets: List<DailyTargetEntity>,
        days: List<DayLogEntity>,
        meals: List<MealEntryEntity>,
        items: List<FoodItemEntryEntity>
    ) {
        clearTargets()
        clearDays()
        clearMeals()
        clearFoodItems()

        insertTargets(targets)
        insertDays(days)
        insertMeals(meals)
        insertFoodItems(items)
    }

    @Transaction
    suspend fun wipeAll() {
        clearFoodItems()
        clearMeals()
        clearDays()
        clearTargets()
    }
}
