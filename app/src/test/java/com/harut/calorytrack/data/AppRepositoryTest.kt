package com.harut.calorytrack.data

import com.harut.calorytrack.data.db.AppDao
import com.harut.calorytrack.data.db.DailyTargetEntity
import com.harut.calorytrack.data.db.DayLogEntity
import com.harut.calorytrack.data.db.FoodItemEntryEntity
import com.harut.calorytrack.data.db.MealEntryEntity
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.DayType
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRepositoryTest {
    @Test
    fun seedsDefaultReferenceWhenEmpty() = runTest {
        val repo = AppRepository(FakeDao())

        val reference = repo.getReference()

        assertEquals(AppRepository.defaultReference.calories, reference.calories)
        assertEquals(AppRepository.defaultReference.proteinG, reference.proteinG)
    }

    @Test
    fun updateReferencePersists() = runTest {
        val repo = AppRepository(FakeDao())

        repo.updateReference(com.harut.calorytrack.model.DailyTarget(calories = 1700, proteinG = 130))

        val reference = repo.getReference()
        assertEquals(1700, reference.calories)
        assertEquals(130, reference.proteinG)
    }

    @Test
    fun saveMealThenLoadDayTotals() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 5, 19)

        repo.saveMeal(
            MealEntry(
                id = 0,
                date = date,
                mealType = MealType.LUNCH,
                mealName = "Lunch",
                source = MealSource.MANUAL,
                items = listOf(
                    FoodItem("Dal", 180.0, 12.0),
                    FoodItem("Rice", 220.0, 5.0),
                ),
            )
        )

        val day = repo.getDay(date)

        assertEquals(400.0, day.calories, 0.01)
        assertEquals(17.0, day.proteinG, 0.01)
        assertEquals(1, day.meals.size)
    }

    @Test
    fun viewingMissingDayDoesNotCreateStoredDay() = runTest {
        val dao = FakeDao()
        val repo = AppRepository(dao)
        val date = LocalDate(2026, 6, 11)

        val day = repo.getDay(date)

        assertEquals(date, day.date)
        assertEquals(DayStatus.DRAFT, day.status)
        assertTrue(day.meals.isEmpty())
        assertEquals(0, dao.dayCount())
        assertTrue(dao.days().isEmpty())
    }

    @Test
    fun entryNumberIsChronologicalRegardlessOfInsertionOrder() = runTest {
        val repo = AppRepository(FakeDao())
        val later = LocalDate(2026, 6, 14)
        val earlier = LocalDate(2026, 6, 12)

        repo.saveMeal(MealEntry(0, later, MealType.LUNCH, "Lunch", MealSource.MANUAL, items = listOf(FoodItem("Rice", 250.0, 5.0))))
        repo.saveMeal(MealEntry(0, earlier, MealType.BREAKFAST, "Breakfast", MealSource.MANUAL, items = listOf(FoodItem("Eggs", 143.0, 12.6))))

        assertEquals(1, repo.getDay(earlier).entryNumber)
        assertEquals(2, repo.getDay(later).entryNumber)
        assertEquals(2, repo.getDay(LocalDate(2026, 6, 13)).entryNumber)
    }

    @Test
    fun pruneEmptyDraftDaysDeletesOnlySafeGhostRows() = runTest {
        val dao = FakeDao()
        val repo = AppRepository(dao)
        val today = LocalDate(2026, 6, 17)
        val ghost = LocalDate(2026, 6, 11)
        val logged = LocalDate(2026, 6, 12)
        val reviewedEmpty = LocalDate(2026, 6, 13)

        dao.upsertDay(DayLogEntity(ghost.toString(), 1, DayType.GYM.name, DayStatus.DRAFT.name))
        dao.upsertDay(DayLogEntity(today.toString(), 2, DayType.GYM.name, DayStatus.DRAFT.name))
        dao.upsertDay(DayLogEntity(reviewedEmpty.toString(), 3, DayType.GYM.name, DayStatus.REVIEWED.name))
        repo.saveMeal(MealEntry(0, logged, MealType.LUNCH, "Lunch", MealSource.MANUAL, items = listOf(FoodItem("Dal", 180.0, 12.0))))

        val deleted = repo.pruneEmptyDraftDays(today)

        assertEquals(1, deleted)
        assertEquals(null, dao.day(ghost.toString()))
        assertTrue(dao.day(today.toString()) != null)
        assertTrue(dao.day(logged.toString()) != null)
        assertTrue(dao.day(reviewedEmpty.toString()) != null)
    }

    @Test
    fun getLoggedDaysExcludesEmptyDaysAndRespectsRange() = runTest {
        val dao = FakeDao()
        val repo = AppRepository(dao)
        val d12 = LocalDate(2026, 6, 12)
        val d14 = LocalDate(2026, 6, 14)
        val emptyDay = LocalDate(2026, 6, 13)

        repo.saveMeal(MealEntry(0, d12, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Dal", 180.0, 12.0))))
        repo.saveMeal(MealEntry(0, d14, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Rice", 250.0, 5.0))))
        dao.upsertDay(DayLogEntity(emptyDay.toString(), 9, DayType.GYM.name, DayStatus.DRAFT.name))

        val all = repo.getLoggedDays(ShareRange.ALL, LocalDate(2026, 6, 17))
        assertEquals(listOf(d12, d14), all.map { it.date })

        val last7 = repo.getLoggedDays(ShareRange.LAST_7, LocalDate(2026, 6, 17))
        assertEquals(listOf(d12, d14), last7.map { it.date })

        val today = repo.getLoggedDays(ShareRange.TODAY, d14)
        assertEquals(listOf(d14), today.map { it.date })
    }

    @Test
    fun savingTwoMealsSameDayKeepsBoth() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 6, 12)

        repo.saveMeal(MealEntry(0, date, MealType.BREAKFAST, "Breakfast", MealSource.JSON_IMPORT, items = listOf(FoodItem("Eggs", 143.0, 12.6))))
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Milk", 116.0, 5.2))))

        val day = repo.getDay(date)
        assertEquals(2, day.meals.size)
        assertEquals(setOf(MealType.BREAKFAST, MealType.LUNCH), day.meals.map { it.mealType }.toSet())
    }

    @Test
    fun repeatedDayCreationDoesNotCascadeDeleteMeals() = runTest {
        val dao = FakeDao()
        val repo = AppRepository(dao)
        val date = LocalDate(2026, 6, 12)

        repo.saveMeal(MealEntry(0, date, MealType.BREAKFAST, "Breakfast", MealSource.JSON_IMPORT, items = listOf(FoodItem("Eggs", 143.0, 12.6))))
        dao.ensureDay(date.toString(), DayType.GYM.name)
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Milk", 116.0, 5.2))))

        assertEquals(2, repo.getDay(date).meals.size)
    }

    @Test
    fun deletingOneOfTwoMealsKeepsTheOther() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 6, 12)
        repo.saveMeal(MealEntry(0, date, MealType.BREAKFAST, "Breakfast", MealSource.MANUAL, items = listOf(FoodItem("Eggs", 143.0, 12.6))))
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.MANUAL, items = listOf(FoodItem("Milk", 116.0, 5.2))))
        val breakfastId = repo.getDay(date).meals.first { it.mealType == MealType.BREAKFAST }.id

        repo.deleteMeal(breakfastId, date)

        val day = repo.getDay(date)
        assertEquals(1, day.meals.size)
        assertEquals(MealType.LUNCH, day.meals.first().mealType)
    }

    @Test
    fun deleteMealRemovesItAndRevertsReviewedToDraft() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 5, 19)
        repo.saveMeal(
            MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.MANUAL, items = listOf(FoodItem("Dal", 180.0, 12.0)))
        )
        repo.markDayStatus(date, DayStatus.REVIEWED, null)
        val mealId = repo.getDay(date).meals.first().id

        repo.deleteMeal(mealId, date)

        val day = repo.getDay(date)
        assertTrue(day.meals.isEmpty())
        assertEquals(DayStatus.DRAFT, day.status)
    }

    @Test
    fun updateFoodItemPersistsAndRevertsReviewedDay() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 6, 12)
        repo.saveMeal(MealEntry(0, date, MealType.BREAKFAST, "Breakfast", MealSource.MANUAL, items = listOf(FoodItem("Eggs", 143.0, 12.6))))
        repo.markDayStatus(date, DayStatus.REVIEWED, null)
        val item = repo.getDay(date).meals.first().items.first()

        repo.updateFoodItem(item.copy(calories = 200.0, addedSugarG = 0.0, sodiumMg = 150.0), date)

        val day = repo.getDay(date)
        assertEquals(200.0, day.calories, 0.01)
        assertEquals(150.0, day.sodiumMg, 0.01)
        assertEquals(DayStatus.DRAFT, day.status)
    }

    @Test
    fun backupValidationRejectsOrphanItemsBeforeRestore() = runTest {
        val backup = BackupPayload(
            targets = listOf(DailyTargetEntity("DEFAULT", 2000, 120)),
            dayLogs = listOf(DayLogEntity("2026-06-12", 1, DayType.GYM.name, DayStatus.DRAFT.name)),
            mealEntries = emptyList(),
            foodItems = listOf(FoodItemEntryEntity(id = 99, mealEntryId = 42, name = "Orphan", calories = 10.0, proteinG = null, carbsG = null, fatG = null, fiberG = null, confidence = null, notes = null)),
        )

        assertTrue(backup.validationError()?.contains("no parent meal") == true)
    }

    @Test
    fun committingADayFreezesTheGoalAgainstLaterChanges() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 6, 12)
        repo.updateReference(com.harut.calorytrack.model.DailyTarget(calories = 1700, proteinG = 140))
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Dal", 180.0, 12.0))))

        repo.markDayStatus(date, DayStatus.REVIEWED, null)
        // Change the global goal afterwards.
        repo.updateReference(com.harut.calorytrack.model.DailyTarget(calories = 2200, proteinG = 180))

        val day = repo.getDay(date)
        assertEquals(1700, day.targetCalories)
        assertEquals(140, day.targetProteinG)
        // Effective goal stays the frozen one even though the live reference changed.
        assertEquals(140, day.effectiveProteinTarget(com.harut.calorytrack.model.DailyTarget(2200, 180)))
    }

    @Test
    fun draftDayHasNoFrozenGoal() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 6, 12)
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.JSON_IMPORT, items = listOf(FoodItem("Dal", 180.0, 12.0))))

        val day = repo.getDay(date)
        assertEquals(null, day.targetCalories)
        assertEquals(null, day.targetProteinG)
    }

    @Test
    fun markDayStatusPersists() = runTest {
        val repo = AppRepository(FakeDao())
        val date = LocalDate(2026, 5, 19)

        repo.markDayStatus(date, DayStatus.REVIEWED, null)

        assertEquals(DayStatus.REVIEWED, repo.getDay(date).status)
    }

    @Test
    fun streakCalculationWorks() = runTest {
        val dao = FakeDao()
        val repo = AppRepository(dao)
        val today = LocalDate(2026, 5, 19)
        val yesterday = LocalDate(2026, 5, 18)
        val dayBefore = LocalDate(2026, 5, 17)

        dao.upsertDay(DayLogEntity(yesterday.toString(), 1, DayType.GYM.name, DayStatus.REVIEWED.name))
        dao.upsertDay(DayLogEntity(dayBefore.toString(), 2, DayType.GYM.name, DayStatus.SYNCED.name))

        val streakVal = repo.getStreak(today)
        assertEquals(2, streakVal)
    }
}

private class FakeDao : AppDao {
    private val targets = linkedMapOf<String, DailyTargetEntity>()
    private val days = linkedMapOf<String, DayLogEntity>()
    private val meals = linkedMapOf<Long, MealEntryEntity>()
    private val items = linkedMapOf<Long, FoodItemEntryEntity>()
    private var mealId = 1L
    private var itemId = 1L

    override suspend fun targets(): List<DailyTargetEntity> = targets.values.toList()

    override suspend fun upsertTarget(target: DailyTargetEntity) {
        targets[target.dayType] = target
    }

    override suspend fun day(date: String): DayLogEntity? = days[date]

    override suspend fun days(): List<DayLogEntity> = days.values.toList()

    override suspend fun daysBetween(startDate: String, endDate: String): List<DayLogEntity> {
        return days.values.filter { it.date in startDate..endDate }.sortedBy { it.date }
    }

    override suspend fun dayCount(): Int = days.size

    override suspend fun loggedDayCountBefore(date: String): Int {
        return days.values.count { day ->
            day.date < date && meals.values.any { it.date == day.date }
        }
    }

    override suspend fun pruneEmptyDraftDays(today: String): Int {
        val deletable = days.values
            .filter { day ->
                day.status == DayStatus.DRAFT.name &&
                    day.date != today &&
                    meals.values.none { it.date == day.date }
            }
            .map { it.date }
        deletable.forEach { days.remove(it) }
        return deletable.size
    }

    override suspend fun upsertDay(day: DayLogEntity) {
        // Faithfully mirror SQLite INSERT-OR-REPLACE: replacing an existing day row
        // deletes it first, which cascade-deletes its meal_entries (and their items).
        if (days.containsKey(day.date)) {
            val orphanMeals = meals.filterValues { it.date == day.date }.keys.toList()
            orphanMeals.forEach { mealId ->
                meals.remove(mealId)
                items.filterValues { it.mealEntryId == mealId }.keys.toList().forEach { items.remove(it) }
            }
        }
        days[day.date] = day
    }

    override suspend fun insertDayIfAbsent(day: DayLogEntity): Long {
        if (days.containsKey(day.date)) return -1
        days[day.date] = day
        return 1
    }

    override suspend fun updateDaySync(date: String, status: String, recordId: String?) {
        days[date] = days.getValue(date).copy(status = status, healthConnectRecordId = recordId)
    }

    override suspend fun updateDayStatus(date: String, status: String) {
        days[date]?.let { days[date] = it.copy(status = status) }
    }

    override suspend fun snapshotTargetIfAbsent(date: String, cal: Int, prot: Int) {
        days[date]?.let {
            if (it.targetCalories == null) days[date] = it.copy(targetCalories = cal, targetProteinG = prot)
        }
    }

    override suspend fun mealsForDay(date: String): List<MealEntryEntity> {
        return meals.values.filter { it.date == date }.sortedBy { it.id }
    }

    override suspend fun itemsForMeal(mealEntryId: Long): List<FoodItemEntryEntity> {
        return items.values.filter { it.mealEntryId == mealEntryId }.sortedBy { it.id }
    }

    override suspend fun insertMeal(meal: MealEntryEntity): Long {
        val id = mealId++
        meals[id] = meal.copy(id = id)
        return id
    }

    override suspend fun insertItems(items: List<FoodItemEntryEntity>) {
        items.forEach {
            val id = itemId++
            this.items[id] = it.copy(id = id)
        }
    }

    override suspend fun deleteMeal(id: Long) {
        meals.remove(id)
        val orphans = items.filterValues { it.mealEntryId == id }.keys.toList()
        orphans.forEach { items.remove(it) }
    }

    override suspend fun updateFoodItem(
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
        notes: String?
    ) {
        val existing = items.getValue(id)
        items[id] = existing.copy(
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
    }

    override suspend fun allMeals(): List<MealEntryEntity> = meals.values.toList()

    override suspend fun allFoodItems(): List<FoodItemEntryEntity> = items.values.toList()

    override suspend fun clearTargets() { targets.clear() }
    override suspend fun clearDays() { days.clear() }
    override suspend fun clearMeals() { meals.clear(); mealId = 1L }
    override suspend fun clearFoodItems() { items.clear(); itemId = 1L }

    override suspend fun insertTargets(targets: List<DailyTargetEntity>) {
        targets.forEach { this.targets[it.dayType] = it }
    }

    override suspend fun insertDays(days: List<DayLogEntity>) {
        days.forEach { this.days[it.date] = it }
    }

    override suspend fun insertMeals(meals: List<MealEntryEntity>) {
        meals.forEach { this.meals[it.id] = it }
    }

    override suspend fun insertFoodItems(items: List<FoodItemEntryEntity>) {
        items.forEach { this.items[it.id] = it }
    }

    override suspend fun restoreBackup(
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
}
