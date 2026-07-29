package com.harut.calorytrack.ui

import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AppState
import com.harut.calorytrack.Tab
import com.harut.calorytrack.model.DailyTarget
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.WeekDaySummary
import java.time.DayOfWeek
import kotlinx.datetime.LocalDate

private fun LocalDate.formatMonthDay(): String {
    val monthName = month.name.lowercase().replaceFirstChar { it.titlecase() }
    return "$monthName $dayOfMonth"
}

@Composable
fun WeekScreen(state: AppState) {
    val c = LocalFjColors.current
    val week = state.week
    val reference = state.reference
    val avgKcal = if (week.isNotEmpty()) week.sumOf { it.calories }.div(week.size).toInt() else 0
    val avgProtein = if (week.isNotEmpty()) week.sumOf { it.proteinG }.div(week.size).toInt() else 0
    val avgAddedSugar = if (week.isNotEmpty()) week.sumOf { it.addedSugarG }.div(week.size).toInt() else 0
    val avgSodium = if (week.isNotEmpty()) week.sumOf { it.sodiumMg }.div(week.size).toInt() else 0
    val avgFiber = if (week.isNotEmpty()) week.sumOf { it.fiberG }.div(week.size).toInt() else 0
    val daysLogged = week.count { it.calories > 0 }
    val reviewedDays = week.count { it.status == DayStatus.REVIEWED || it.status == DayStatus.SYNCED }
    val proteinHits = week.count { val g = it.proteinGoal(reference); g > 0 && it.proteinG >= g }

    val rangeStr = if (week.isNotEmpty()) {
        "${week.first().date.formatMonthDay()} — ${week.last().date.formatMonthDay()}"
    } else {
        "No entry logged"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            "Weekly Journal · $rangeStr", "This", "week",
            right = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusTag("$daysLogged/${week.size} LOGGED", kind = "info")
                    Box(
                        Modifier
                            .border(BorderStroke(1.dp, c.line))
                            .clickable { state.showingShare = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Mono("SHARE", color = c.fg, size = 10, weight = FontWeight.Bold)
                    }
                }
            },
            meta = "avg $avgKcal kcal",
        )
        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
            MacroCell("AVG · KCAL", avgKcal.toString(), "kcal", Modifier.weight(1f))
            MacroCell("AVG · PROT", avgProtein.toString(), "g", Modifier.weight(1f))
            if (reference.proteinG > 0) {
                MacroCell("GOAL HITS", proteinHits.toString(), "/${week.size}", Modifier.weight(1f))
            } else {
                MacroCell("DAYS LOGGED", daysLogged.toString(), "/${week.size}", Modifier.weight(1f))
            }
        }

        val calorieScale = maxOf(
            reference.calories * 1.15,
            (week.maxOfOrNull { it.calories } ?: 0.0) * 1.1,
            2000.0,
        )
        SectionRule(
            "DAILY CALORIES",
            if (reference.calories > 0) "bar = eaten · ref ${reference.calories}" else "bar = eaten",
        )
        MetricBarChart(
            week = week,
            scale = calorieScale,
            referenceValue = reference.calories.takeIf { it > 0 }?.toDouble(),
            referenceLabel = reference.calories.takeIf { it > 0 }?.toString(),
            valueFor = { it.calories },
            valueLabel = { if (it <= 0.0) "—" else it.toInt().toString() },
            barColor = { day ->
                if (day.calories <= 0.0 && day.proteinG <= 0.0) Color.Transparent else c.fg
            },
            borderColor = c.fg,
            onDay = {
                state.changeDate(it.date)
                state.selectedTab = Tab.TODAY
            },
        )

        val proteinScale = maxOf(
            reference.proteinG * 1.2,
            (week.maxOfOrNull { it.proteinG } ?: 0.0) * 1.1,
            1.0,
        )
        SectionRule(
            "DAILY PROTEIN",
            if (reference.proteinG > 0) "bar = grams · goal ${reference.proteinG} · ✓ hit" else "bar = grams",
        )
        MetricBarChart(
            week = week,
            scale = proteinScale,
            referenceValue = reference.proteinG.takeIf { it > 0 }?.toDouble(),
            referenceLabel = reference.proteinG.takeIf { it > 0 }?.toString(),
            valueFor = { it.proteinG },
            valueLabel = { if (it <= 0.0) "—" else "${it.toInt()}g" },
            prefixFor = { day -> val g = day.proteinGoal(reference); if (g > 0 && day.proteinG >= g) "✓" else null },
            barColor = { day ->
                val g = day.proteinGoal(reference)
                when {
                    day.calories <= 0.0 && day.proteinG <= 0.0 -> Color.Transparent
                    g > 0 && day.proteinG >= g -> c.accent
                    else -> c.accent.copy(alpha = 0.45f)
                }
            },
            borderColor = c.accent,
            onDay = {
                state.changeDate(it.date)
                state.selectedTab = Tab.TODAY
            },
        )

        SectionRule("DAY · BY · DAY", "tap a day to open it")
        week.forEach { day ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        state.changeDate(day.date)
                        state.selectedTab = Tab.TODAY
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.width(38.dp)) {
                    SerifNumber(day.date.dayOfMonth.toString(), size = 22)
                    Mono(day.date.dayOfWeek.short(), color = c.fgFaint, size = 9)
                }
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SerifNumber(day.calories.toInt().toString(), size = 15)
                            Mono("kcal", color = c.fgFaint, size = 9)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Mono("${day.proteinG.toInt()}g P", color = c.fgDim, size = 10, weight = FontWeight.Bold)
                            val goal = day.proteinGoal(reference)
                            if (goal > 0 && day.proteinG >= goal) {
                                Mono("✓", color = c.ok, size = 10, weight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Mono(
                    when (day.status) {
                        DayStatus.SYNCED -> "✓"
                        DayStatus.REVIEWED -> "•"
                        else -> "◦"
                    },
                    color = if (day.status == DayStatus.DRAFT) c.fgFaint else c.fgDim,
                    size = 12, weight = FontWeight.Bold,
                )
            }
            DividerLine()
        }

        SectionRule("WEEK SUMMARY")
        SummaryRow("avg intake", "$avgKcal kcal/day · ${avgProtein}g protein", c.fgDim)
        SummaryRow("avg watchlines", "${avgAddedSugar}g added sugar · ${avgSodium}mg sodium · ${avgFiber}g fiber", c.fgDim)
        SummaryRow("days logged", "$daysLogged of ${week.size}", c.fgDim)
        SummaryRow("days reviewed", "$reviewedDays of ${week.size}", c.fgDim)
        if (reference.proteinG > 0 || proteinHits > 0) {
            SummaryRow("protein goal", "$proteinHits of ${week.size} days hit goal", c.ok)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun DayOfWeek.short() = name.take(3)

/** This day's protein goal: its frozen snapshot if committed, else the live reference. */
private fun WeekDaySummary.proteinGoal(ref: DailyTarget): Int = targetProteinG ?: ref.proteinG

@Composable
private fun MetricBarChart(
    week: List<WeekDaySummary>,
    scale: Double,
    referenceValue: Double?,
    referenceLabel: String?,
    valueFor: (WeekDaySummary) -> Double,
    valueLabel: (Double) -> String,
    prefixFor: (WeekDaySummary) -> String? = { null },
    barColor: (WeekDaySummary) -> Color,
    borderColor: Color,
    onDay: (WeekDaySummary) -> Unit,
) {
    val c = LocalFjColors.current
    val safeScale = scale.coerceAtLeast(1.0)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
        // Value labels live in their own row ABOVE the plot, so the plot box (and the
        // dashed reference line drawn across it) share the exact same coordinate space
        // as the bars. Keeping the labels inside the plot used to shrink the bar area
        // without shrinking the line's, which is what pushed the line out of alignment.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.forEach { day ->
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    prefixFor(day)?.let {
                        Mono(it, color = c.ok, size = 9, weight = FontWeight.Bold)
                        Spacer(Modifier.width(2.dp))
                    }
                    SerifNumber(valueLabel(valueFor(day)), color = c.fgDim, size = 10)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(150.dp)) {
            if (referenceValue != null && referenceValue > 0.0) {
                val fractionFromTop = (1f - (referenceValue / safeScale).toFloat()).coerceIn(0f, 1f)
                Canvas(Modifier.matchParentSize()) {
                    val y = size.height * fractionFromTop
                    drawLine(
                        color = c.fgFaint,
                        start = androidx.compose.ui.geometry.Offset(0f, y),
                        end = androidx.compose.ui.geometry.Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                    referenceLabel?.let { label ->
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            size.width - 24.dp.toPx(),
                            (y - 3.dp.toPx()).coerceAtLeast(9.dp.toPx()),
                            Paint().apply {
                                color = c.fgFaint.toArgb()
                                textSize = 8.sp.toPx()
                                isAntiAlias = true
                                typeface = android.graphics.Typeface.MONOSPACE
                            },
                        )
                    }
                }
            }
            Row(
                Modifier.matchParentSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                week.forEach { day ->
                    val value = valueFor(day)
                    val isEmpty = day.calories <= 0.0 && day.proteinG <= 0.0
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onDay(day) },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val fraction = (value / safeScale).toFloat().coerceIn(if (isEmpty) 0.02f else 0.04f, 1f)
                        Box(
                            Modifier
                                .width(20.dp)
                                .fillMaxHeight(fraction)
                                .background(if (isEmpty) Color.Transparent else barColor(day))
                                .border(BorderStroke(if (isEmpty) 1.dp else 0.dp, borderColor)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.forEach { day ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    SerifNumber(day.date.dayOfMonth.toString(), size = 14)
                    Mono(day.date.dayOfWeek.short(), color = c.fgFaint, size = 9)
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, color: Color) {
    val c = LocalFjColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp)) {
        Mono(label.uppercase(), color = c.fgFaint, size = 10)
        Spacer(Modifier.height(2.dp))
        androidx.compose.material3.Text(
            value,
            color = color,
            fontFamily = FjType.sans,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 17.sp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
