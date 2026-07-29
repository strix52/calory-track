package com.harut.calorytrack.data

import com.harut.calorytrack.model.DailyTarget
import com.harut.calorytrack.model.DayLog
import com.harut.calorytrack.model.MealEntry
import kotlin.math.roundToInt

/** How many days of journal to export. */
enum class ShareRange { TODAY, LAST_7, ALL }

/** How much detail to include. */
enum class ShareDepth { MINIMAL, FULL }

/**
 * Pure, dependency-free builder that turns logged days into a Markdown document
 * optimised for pasting into an LLM (Claude, ChatGPT, …). No Android/Room here so
 * it is trivially unit-testable.
 */
object ShareExportBuilder {

    /**
     * @param days logged days (each carrying its meals+items). Should already be the
     *             days the user picked; this builder sorts them ascending and ignores
     *             any day with no meals.
     * @param reference soft targets; a value of 0 means "not set" and that column/line
     *                  is omitted.
     */
    fun build(
        days: List<DayLog>,
        reference: DailyTarget,
        depth: ShareDepth,
        rangeLabel: String,
    ): String {
        val logged = days.filter { it.meals.isNotEmpty() }.sortedBy { it.date }
        val sb = StringBuilder()
        sb.appendLine("# Calorie journal — $rangeLabel")

        val targetParts = buildList {
            if (reference.calories > 0) add("${reference.calories} kcal")
            if (reference.proteinG > 0) add("${reference.proteinG}g protein")
        }
        if (targetParts.isNotEmpty()) sb.appendLine("Targets: ${targetParts.joinToString(" · ")}")
        sb.appendLine()

        if (logged.isEmpty()) {
            sb.appendLine("_No logged days in this range._")
            return sb.toString().trimEnd() + "\n"
        }

        appendSummaryTable(sb, logged, reference)
        sb.appendLine()
        appendAverages(sb, logged, reference)

        if (depth == ShareDepth.FULL) {
            sb.appendLine()
            sb.appendLine("## Detail")
            logged.forEach { day ->
                sb.appendLine()
                appendDayDetail(sb, day)
            }
        }

        return sb.toString().trimEnd() + "\n"
    }

    private fun appendSummaryTable(sb: StringBuilder, days: List<DayLog>, ref: DailyTarget) {
        // Each committed day carries its own frozen goal; show the column if the live
        // reference is set or any day has a snapshot.
        val showCalRef = ref.calories > 0 || days.any { it.targetCalories != null }
        val showProtGoal = ref.proteinG > 0 || days.any { it.targetProteinG != null }

        val headers = buildList {
            add("Date"); add("kcal"); add("Protein")
            if (showCalRef) add("vs goal")
            if (showProtGoal) add("protein goal")
        }
        sb.appendLine(headers.joinToString(" | ", "| ", " |"))
        sb.appendLine(headers.joinToString(" | ", "| ", " |") { "---" })

        days.forEach { day ->
            val kcal = day.calories.roundToInt()
            val prot = day.proteinG.roundToInt()
            val calTarget = day.effectiveCalorieTarget(ref)
            val protTarget = day.effectiveProteinTarget(ref)
            val cells = buildList {
                add(day.date.shortDate())
                add(kcal.toString())
                add("${prot}g")
                if (showCalRef) {
                    add(if (calTarget <= 0) "—" else (kcal - calTarget).let { if (it >= 0) "+$it" else "$it" })
                }
                if (showProtGoal) {
                    add(if (protTarget <= 0) "—" else if (prot >= protTarget) "✓" else "✗ (${prot - protTarget}g)")
                }
            }
            sb.appendLine(cells.joinToString(" | ", "| ", " |"))
        }
    }

    private fun appendAverages(sb: StringBuilder, days: List<DayLog>, ref: DailyTarget) {
        val n = days.size
        val avgKcal = days.sumOf { it.calories }.div(n).roundToInt()
        val avgProt = days.sumOf { it.proteinG }.div(n).roundToInt()
        val parts = mutableListOf("$avgKcal kcal", "${avgProt}g protein")
        if (ref.proteinG > 0 || days.any { it.targetProteinG != null }) {
            val hits = days.count { val g = it.effectiveProteinTarget(ref); g > 0 && it.proteinG.roundToInt() >= g }
            parts.add("protein goal hit $hits/$n")
        }
        sb.appendLine("Avg ($n ${if (n == 1) "day" else "days"}): ${parts.joinToString(" · ")}")
    }

    private fun appendDayDetail(sb: StringBuilder, day: DayLog) {
        sb.appendLine("### ${day.date.shortDate()} — ${day.calories.roundToInt()} kcal · ${day.proteinG.roundToInt()}g protein")
        val watch = buildList {
            if (day.addedSugarG > 0) add("${day.addedSugarG.roundToInt()}g added sugar")
            if (day.sodiumMg > 0) add("${day.sodiumMg.roundToInt()}mg sodium")
            if (day.fiberG > 0) add("${day.fiberG.roundToInt()}g fiber")
        }
        if (watch.isNotEmpty()) sb.appendLine("watchlines: ${watch.joinToString(" · ")}")

        day.meals.sortedBy { it.mealType.ordinal }.forEach { meal ->
            sb.appendLine()
            sb.appendLine("**${meal.mealType.label()} — ${meal.mealName}**")
            meal.items.forEach { item ->
                val macros = buildList {
                    item.proteinG?.let { add("${it.roundToInt()}g P") }
                    item.carbsG?.let { add("${it.roundToInt()}g C") }
                    item.fatG?.let { add("${it.roundToInt()}g F") }
                    item.fiberG?.let { add("${it.roundToInt()}g fiber") }
                    item.addedSugarG?.let { add("${it.roundToInt()}g added sugar") }
                    item.sodiumMg?.let { add("${it.roundToInt()}mg Na") }
                }
                val pieces = buildList {
                    add(item.name)
                    item.quantity?.takeIf { it.isNotBlank() }?.let { add(it) }
                    add("${item.calories.roundToInt()} kcal${if (macros.isNotEmpty()) " · ${macros.joinToString(" · ")}" else ""}")
                }
                sb.appendLine("- ${pieces.joinToString(" — ")}")
            }
            appendNotes(sb, meal)
        }
    }

    private fun appendNotes(sb: StringBuilder, meal: MealEntry) {
        if (meal.assumptions.isNotEmpty()) {
            sb.appendLine("_assumptions: ${meal.assumptions.joinToString("; ")}_")
        }
        if (meal.reviewQuestions.isNotEmpty()) {
            sb.appendLine("_questions: ${meal.reviewQuestions.joinToString("; ")}_")
        }
    }
}

private fun com.harut.calorytrack.model.MealType.label(): String =
    name.lowercase().replaceFirstChar { it.titlecase() }

private fun kotlinx.datetime.LocalDate.shortDate(): String {
    val month = month.name.take(3).lowercase().replaceFirstChar { it.titlecase() }
    return "$month $dayOfMonth"
}
