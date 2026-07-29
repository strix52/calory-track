package com.harut.calorytrack.data

import com.harut.calorytrack.data.db.AppDao
import com.harut.calorytrack.data.db.toDomain
import com.harut.calorytrack.data.db.toEntity
import com.harut.calorytrack.model.DailyTarget
import com.harut.calorytrack.model.DayLog
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.DayType
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.WeekDaySummary
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

class AppRepository(private val dao: AppDao) {
    suspend fun initializeDefaultsIfNeeded() {
        if (dao.targets().isNotEmpty()) return
        dao.upsertTarget(defaultReference.toEntity())
    }

    suspend fun getReference(): DailyTarget {
        initializeDefaultsIfNeeded()
        return dao.targets().firstOrNull()?.toDomain() ?: defaultReference
    }

    suspend fun updateReference(target: DailyTarget) {
        dao.upsertTarget(target.toEntity())
    }

    suspend fun getDay(date: LocalDate): DayLog {
        val entryNumber = dao.loggedDayCountBefore(date.toString()) + 1
        val stored = dao.day(date.toString())
        val meals = if (stored == null) emptyList() else loadMeals(date)
        return stored?.toDomain(meals)?.copy(entryNumber = entryNumber) ?: DayLog(
            date = date,
            entryNumber = entryNumber,
            dayType = DayType.GYM,
            status = DayStatus.DRAFT,
            meals = emptyList(),
        )
    }

    suspend fun pruneEmptyDraftDays(today: LocalDate): Int {
        return dao.pruneEmptyDraftDays(today.toString())
    }

    /** Days that actually have meals, ascending by date, for the share/export range. */
    suspend fun getLoggedDays(range: ShareRange, today: LocalDate): List<DayLog> {
        val candidates = when (range) {
            ShareRange.TODAY -> listOfNotNull(dao.day(today.toString()))
            ShareRange.LAST_7 -> dao.daysBetween((today + DatePeriod(days = -6)).toString(), today.toString())
            ShareRange.ALL -> dao.days()
        }
        return candidates
            .sortedBy { it.date }
            .mapNotNull { entity ->
                val date = LocalDate.parse(entity.date)
                val meals = loadMeals(date)
                if (meals.isEmpty()) null else entity.toDomain(meals)
            }
    }

    suspend fun saveMeal(meal: MealEntry) {
        dao.saveMealForDay(
            meal = meal.toEntity().copy(id = 0),
            items = meal.items.map { it.toEntity() },
            dayType = DayType.GYM.name,
        )
    }

    suspend fun deleteMeal(id: Long, date: LocalDate) {
        dao.deleteMealForDay(id, date.toString())
    }

    suspend fun updateFoodItem(item: FoodItem, date: LocalDate) {
        require(item.id > 0) { "Food item must have a database id before editing." }
        dao.updateFoodItemForDay(item.toEntity().copy(id = item.id), date.toString())
    }

    suspend fun markDayStatus(date: LocalDate, status: DayStatus, healthConnectRecordId: String?) {
        // Freeze the current reference onto the day the first time it is committed, so
        // later goal changes never re-grade it.
        val committed = status == DayStatus.REVIEWED || status == DayStatus.SYNCED || status == DayStatus.REVIEWED_NEEDS_RESYNC
        val snapshot = if (committed) getReference() else null
        dao.markDayStatusInTransaction(
            date.toString(), status.name, healthConnectRecordId, DayType.GYM.name,
            snapshot?.calories, snapshot?.proteinG,
        )
    }

    suspend fun getWeek(start: LocalDate): List<WeekDaySummary> {
        val end = start + DatePeriod(days = 6)
        val stored = dao.daysBetween(start.toString(), end.toString()).associateBy { it.date }
        return (0..6).map { offset ->
            val date = start + DatePeriod(days = offset)
            val day = stored[date.toString()]
            val meals = if (day == null) emptyList() else loadMeals(date)
            WeekDaySummary(
                date = date,
                dayType = day?.dayType?.let(DayType::valueOf) ?: DayType.GYM,
                status = day?.status?.let(DayStatus::valueOf) ?: DayStatus.DRAFT,
                calories = meals.sumOf { it.calories },
                proteinG = meals.sumOf { it.proteinG },
                addedSugarG = meals.sumOf { it.addedSugarG },
                sodiumMg = meals.sumOf { it.sodiumMg },
                fiberG = meals.sumOf { it.fiberG },
                targetCalories = day?.targetCalories,
                targetProteinG = day?.targetProteinG,
            )
        }
    }

    suspend fun getStreak(today: LocalDate): Int {
        var current = today
        val todayLog = dao.day(today.toString())
        val todayMeals = loadMeals(today)
        val todayActive = todayLog != null && (todayLog.status == DayStatus.REVIEWED.name || todayLog.status == DayStatus.SYNCED.name || todayMeals.isNotEmpty())
        if (!todayActive) {
            current = today + DatePeriod(days = -1)
        }
        var count = 0
        while (true) {
            val log = dao.day(current.toString())
            val meals = if (log == null) emptyList() else loadMeals(current)
            val active = log != null && (log.status == DayStatus.REVIEWED.name || log.status == DayStatus.SYNCED.name || meals.isNotEmpty())
            if (active) {
                count++
                current = current + DatePeriod(days = -1)
            } else {
                break
            }
        }
        return count
    }

    suspend fun getBackupData(): BackupPayload {
        return dao.backupPayload()
    }

    suspend fun restoreBackup(backup: BackupPayload) {
        backup.validationError()?.let { error(it) }
        dao.restoreBackup(
            targets = backup.targets,
            days = backup.dayLogs,
            meals = backup.mealEntries,
            items = backup.foodItems,
        )
    }

    suspend fun wipeDatabase() {
        dao.wipeAll()
    }

    private suspend fun loadMeals(date: LocalDate): List<MealEntry> {
        return dao.mealsForDay(date.toString()).map { meal ->
            meal.toDomain(dao.itemsForMeal(meal.id).map { it.toDomain() })
        }
    }

    companion object {
        // A neutral starting reference; the user can change either value or set
        // it to 0 to hide that line entirely.
        val defaultReference = DailyTarget(calories = 2000, proteinG = 120)
    }
}
