package com.harut.calorytrack.ui

internal fun streakProgressLabel(
    streak: Int,
    entryNumber: Int,
    hasMeals: Boolean,
): String {
    if (streak <= 0) return "— JOURNAL —"
    return if (!hasMeals && entryNumber == streak + 1) {
        "$streak-DAY STREAK · ENTRY $entryNumber OPEN"
    } else {
        "$streak-DAY STREAK"
    }
}

internal fun usesCompactDayNavigation(
    streak: Int,
    entryNumber: Int,
    hasMeals: Boolean,
): Boolean = streak > 0 && !hasMeals && entryNumber == streak + 1
