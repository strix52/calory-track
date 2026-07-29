package com.harut.calorytrack.data

import com.harut.calorytrack.model.DailyTarget
import com.harut.calorytrack.model.DayLog
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.DayType
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareExportBuilderTest {

    private val ref = DailyTarget(calories = 1700, proteinG = 140)

    private fun day(date: LocalDate, kcal: Double, protein: Double, mealName: String = "Lunch") = DayLog(
        date = date,
        entryNumber = 1,
        dayType = DayType.GYM,
        status = DayStatus.SYNCED,
        meals = listOf(
            MealEntry(
                id = 1,
                date = date,
                mealType = MealType.LUNCH,
                mealName = mealName,
                source = MealSource.JSON_IMPORT,
                items = listOf(FoodItem(name = "Item", calories = kcal, proteinG = protein)),
            ),
        ),
    )

    @Test
    fun minimalTableHasSignedDiffAndGoalMarks() {
        val days = listOf(
            day(LocalDate(2026, 6, 12), 1711.0, 127.0),
            day(LocalDate(2026, 6, 13), 1898.0, 146.0),
        )
        val md = ShareExportBuilder.build(days, ref, ShareDepth.MINIMAL, "Jun 12–13, 2026")

        assertTrue(md.contains("# Calorie journal — Jun 12–13, 2026"))
        assertTrue(md.contains("Targets: 1700 kcal · 140g protein"))
        // 1711 - 1700 = +11, protein 127 < 140 -> miss
        assertTrue(md.contains("| Jun 12 | 1711 | 127g | +11 | ✗ (-13g) |"))
        // 1898 - 1700 = +198, protein 146 >= 140 -> hit
        assertTrue(md.contains("| Jun 13 | 1898 | 146g | +198 | ✓ |"))
        assertTrue(md.contains("Avg (2 days): 1805 kcal · 137g protein · protein goal hit 1/2"))
    }

    @Test
    fun zeroReferenceHidesColumnsAndTargets() {
        val days = listOf(day(LocalDate(2026, 6, 12), 1711.0, 127.0))
        val md = ShareExportBuilder.build(days, DailyTarget(0, 0), ShareDepth.MINIMAL, "Jun 12, 2026")

        assertFalse(md.contains("Targets:"))
        assertFalse(md.contains("vs ref"))
        assertFalse(md.contains("protein goal"))
        assertTrue(md.contains("| Jun 12 | 1711 | 127g |"))
    }

    @Test
    fun fullIncludesItemsAndNotesButNotConfidence() {
        val date = LocalDate(2026, 6, 14)
        val days = listOf(
            DayLog(
                date = date, entryNumber = 1, dayType = DayType.GYM, status = DayStatus.SYNCED,
                meals = listOf(
                    MealEntry(
                        id = 1, date = date, mealType = MealType.BREAKFAST, mealName = "Eggs",
                        source = MealSource.JSON_IMPORT,
                        items = listOf(
                            FoodItem(name = "Sunny-side eggs", calories = 144.0, proteinG = 12.6, quantity = "2 eggs", confidence = 0.85),
                        ),
                        assumptions = listOf("oil ~0.5 tsp"),
                        reviewQuestions = listOf("confirm egg count?"),
                    ),
                ),
            ),
        )
        val md = ShareExportBuilder.build(days, ref, ShareDepth.FULL, "Jun 14, 2026")

        assertTrue(md.contains("## Detail"))
        assertTrue(md.contains("**Breakfast — Eggs**"))
        assertTrue(md.contains("- Sunny-side eggs — 2 eggs — 144 kcal · 13g P"))
        assertTrue(md.contains("_assumptions: oil ~0.5 tsp_"))
        assertTrue(md.contains("_questions: confirm egg count?_"))
        // confidence must never leak into the share
        assertFalse(md.contains("0.85"))
        assertFalse(md.contains("85%"))
    }

    @Test
    fun emptyDaysProducesNoDataNotice() {
        val md = ShareExportBuilder.build(emptyList(), ref, ShareDepth.FULL, "Jun 2026")
        assertTrue(md.contains("_No logged days in this range._"))
    }
}
