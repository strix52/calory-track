package com.harut.calorytrack.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TodayStreakLabelTest {
    @Test
    fun emptyNextEntryKeepsCompletedStreakAndMarksEntryOpen() {
        assertEquals(
            "45-DAY STREAK · ENTRY 46 OPEN",
            streakProgressLabel(streak = 45, entryNumber = 46, hasMeals = false),
        )
    }

    @Test
    fun loggingNextEntryShowsIncrementedStreak() {
        assertEquals(
            "46-DAY STREAK",
            streakProgressLabel(streak = 46, entryNumber = 46, hasMeals = true),
        )
    }

    @Test
    fun brokenStreakFallsBackToJournalLabel() {
        assertEquals(
            "— JOURNAL —",
            streakProgressLabel(streak = 0, entryNumber = 46, hasMeals = false),
        )
    }

    @Test
    fun openNextEntryUsesCompactNavigation() {
        assertEquals(
            true,
            usesCompactDayNavigation(streak = 45, entryNumber = 46, hasMeals = false),
        )
    }

    @Test
    fun completedEntryKeepsDescriptiveNavigation() {
        assertEquals(
            false,
            usesCompactDayNavigation(streak = 46, entryNumber = 46, hasMeals = true),
        )
    }
}
