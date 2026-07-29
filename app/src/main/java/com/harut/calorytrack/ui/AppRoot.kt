package com.harut.calorytrack.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AddMode
import com.harut.calorytrack.AppState
import com.harut.calorytrack.Tab
import com.harut.calorytrack.model.FoodItem

@Composable
fun CaloryTrackApp(state: AppState) {
    val context = LocalContext.current
    // In-app back navigation: close the review overlay first, then fall back to
    // the Today tab. Only when already on Today (no overlay) does Back exit the app.
    androidx.activity.compose.BackHandler(enabled = state.showingReview || state.showingShare || state.selectedTab != Tab.TODAY) {
        when {
            state.showingShare -> state.showingShare = false
            state.showingReview -> state.showingReview = false
            else -> state.selectedTab = Tab.TODAY
        }
    }
    LaunchedEffect(state.toast) {
        state.toast?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            state.toast = null
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(LocalFjColors.current.bg)
            .statusBarsPadding()
            .imePadding()
    ) {
        Box(Modifier.weight(1f)) {
            if (state.showingShare) {
                ShareScreen(state)
            } else if (state.showingReview) {
                ReviewScreen(state)
            } else {
                when (state.selectedTab) {
                    Tab.TODAY -> TodayScreen(state)
                    Tab.ADD -> AddScreen(state)
                    Tab.WEEK -> WeekScreen(state)
                    Tab.SETTINGS -> SettingsScreen(state)
                }
            }
        }
        BottomNav(state)
    }
}

@Composable
private fun BottomNav(state: AppState) {
    val c = LocalFjColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.bg)
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(62.dp),
        ) {
            listOf(
                Tab.TODAY to "TODAY",
                Tab.ADD to "ADD",
                Tab.WEEK to "WEEK",
                Tab.SETTINGS to "SETTINGS",
            ).forEach { (tab, label) ->
                val selected = state.selectedTab == tab && !state.showingReview && !state.showingShare
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (selected) c.fg else c.bg)
                        .border(BorderStroke(0.5.dp, c.lineDim.copy(alpha = 0.45f)))
                        .clickable {
                            state.showingReview = false
                            state.showingShare = false
                            if (tab == Tab.ADD) state.addMode = AddMode.PASTE
                            state.selectedTab = tab
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        NavIcon(tab, if (selected) c.bg else c.fgDim)
                        Mono(label, color = if (selected) c.bg else c.fgDim, size = 9, weight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIcon(tab: Tab, color: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(width = 24.dp, height = 20.dp)) {
        val stroke = Stroke(width = 1.4.dp.toPx())
        when (tab) {
            Tab.TODAY -> {
                drawRect(color, topLeft = Offset(5.dp.toPx(), 2.dp.toPx()), size = Size(14.dp.toPx(), 17.dp.toPx()), style = stroke)
                drawLine(color, Offset(8.dp.toPx(), 7.dp.toPx()), Offset(16.dp.toPx(), 7.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(8.dp.toPx(), 11.dp.toPx()), Offset(16.dp.toPx(), 11.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(8.dp.toPx(), 15.dp.toPx()), Offset(13.dp.toPx(), 15.dp.toPx()), strokeWidth = stroke.width)
                drawRect(color, topLeft = Offset(15.5.dp.toPx(), 13.5.dp.toPx()), size = Size(3.dp.toPx(), 3.dp.toPx()))
            }
            Tab.ADD -> {
                drawLine(color, Offset(12.dp.toPx(), 2.dp.toPx()), Offset(12.dp.toPx(), 18.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(4.dp.toPx(), 10.dp.toPx()), Offset(20.dp.toPx(), 10.dp.toPx()), strokeWidth = stroke.width)
            }
            Tab.WEEK -> {
                val xs = listOf(2.5f, 6.5f, 10.5f, 14.5f, 18.5f, 22.5f)
                val tops = listOf(13f, 9f, 5f, 11f, 7f, 14f)
                xs.zip(tops).forEach { (x, top) ->
                    drawLine(color, Offset(x.dp.toPx(), 19.dp.toPx()), Offset(x.dp.toPx(), top.dp.toPx()), strokeWidth = stroke.width)
                }
            }
            Tab.SETTINGS -> {
                drawLine(color, Offset(3.dp.toPx(), 5.dp.toPx()), Offset(21.dp.toPx(), 5.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(3.dp.toPx(), 10.dp.toPx()), Offset(21.dp.toPx(), 10.dp.toPx()), strokeWidth = stroke.width)
                drawLine(color, Offset(3.dp.toPx(), 15.dp.toPx()), Offset(21.dp.toPx(), 15.dp.toPx()), strokeWidth = stroke.width)
                drawCircle(color, radius = 2.dp.toPx(), center = Offset(15.dp.toPx(), 5.dp.toPx()))
                drawCircle(color, radius = 2.dp.toPx(), center = Offset(8.dp.toPx(), 10.dp.toPx()))
                drawCircle(color, radius = 2.dp.toPx(), center = Offset(17.dp.toPx(), 15.dp.toPx()))
            }
        }
    }
}

@Composable
fun FieldJournalInput(label: String, value: String, onValueChange: (String) -> Unit) {
    val c = LocalFjColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
        Mono(label.uppercase(), color = c.fgDim, size = 10, weight = FontWeight.Bold)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(fontFamily = FjType.sans, fontSize = 16.sp, color = c.fg),
            modifier = Modifier.fillMaxWidth().height(44.dp).background(c.panel).border(BorderStroke(1.dp, c.lineDim)).padding(10.dp),
        )
    }
}

fun Context.copyText(text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Calory Track prompt", text))
}

fun Context.readClipboard(): String {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
}

@Composable
fun WarningBlock(label: String, body: String) {
    val c = LocalFjColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).background(c.warnSoft).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Mono("!", color = c.warn, size = 12, weight = FontWeight.Bold)
        Column {
            Mono(label, color = c.warn, size = 10, weight = FontWeight.Bold)
            androidx.compose.material3.Text(body, color = c.fg, fontFamily = FjType.sans, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
fun AssumptionRow(text: String, question: Boolean = false) {
    val c = LocalFjColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Mono(if (question) "?" else "→", color = c.fgFaint, size = 10)
        androidx.compose.material3.Text(text, color = c.fgDim, fontFamily = FjType.sans, fontSize = 12.sp, fontStyle = FontStyle.Italic)
    }
}

@Composable
fun CenterMono(text: String, color: Color, size: Int) {
    Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
        Mono(text, color, size)
    }
}

@Composable
fun MacroCell(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val c = LocalFjColors.current
    Column(modifier.border(BorderStroke(0.5.dp, c.lineDim)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mono(label, color = c.fgFaint, size = 9)
        Row(verticalAlignment = Alignment.Bottom) {
            SerifNumber(value, size = 22)
            SerifNumber(unit, color = c.fgDim, size = 11, italic = true)
        }
    }
}
